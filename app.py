"""乡音无界（XiangYin）—— Flask 后端接口。

提供：
    GET  /health          健康检查
    POST /api/asr         上传音频并识别（multipart，字段名 audio）
    POST /api/translate   粤语 / 普通话文本互转（JSON）
    POST /api/notice-speak  通知文字 → 粤语口语稿 → 粤语音频（JSON）
    POST /api/cantonese-styles  文本 → 朋友 / 正式两种粤语、粤拼及音频（JSON）
    POST /api/pipeline    上传音频 → ASR → LLM → TTS 的完整链路（待团队评审）
    GET  /api/audio/<filename>  播放 data/tts/ 下由 TTS 生成的音频

ASR、翻译与语音合成能力分别复用 services/asr.py、services/llm.py、services/tts.py，
不在本文件重复实现。
"""

import json
import os
import tempfile
import time
import uuid
from pathlib import Path

from flask import Flask, Response, jsonify, render_template, request, send_from_directory, stream_with_context, url_for
from werkzeug.exceptions import NotFound, RequestEntityTooLarge

from services.asr import transcribe
from services.content import explain_notice, recognize_notice, social_translate
from services.llm import cantonese_notice_summary, cantonese_social_styles, chat, translate
from services.memo import extract_memo
from services.tts import synthesize

MAX_CONTENT_LENGTH = 10 * 1024 * 1024  # 10MB
DEFAULT_ASR_LANGUAGE = "yue"
MAX_TTS_TEXT_LENGTH = 600  # 与 services/tts.py 的限制保持一致
TTS_AUDIO_DIR = Path(__file__).resolve().parent / "data" / "tts"
ALLOWED_AUDIO_EXTENSIONS = {".wav", ".mp3", ".m4a", ".aac", ".flac", ".ogg"}

# pipeline 语言别名 -> 规范值（yue / zh）
_LANG_ALIASES = {
    "yue": "yue",
    "cantonese": "yue",
    "zh-yue": "yue",
    "zh_yue": "yue",
    "粤语": "yue",
    "广东话": "yue",
    "zh": "zh",
    "zh-cn": "zh",
    "zh_cn": "zh",
    "cmn": "zh",
    "mandarin": "zh",
    "普通话": "zh",
    "国语": "zh",
}

app = Flask(__name__)
app.config["MAX_CONTENT_LENGTH"] = MAX_CONTENT_LENGTH
# 避免中文以 \uXXXX 转义返回，方便前端与调试查看
app.json.ensure_ascii = False


def _safe_suffix(filename: str) -> str:
    """只保留合法的音频扩展名，用于临时文件复用 MIME 推断。"""
    suffix = Path(filename).suffix.lower()
    if len(suffix) > 10 or not suffix[1:].isalnum():
        return ""
    return suffix


def _canonical_lang(value: str) -> str | None:
    """把语言别名统一为 yue 或 zh，无法识别返回 None。"""
    if not isinstance(value, str):
        return None
    return _LANG_ALIASES.get(value.strip().lower())


def _failure(error: str, stage: str, status: int):
    """pipeline 统一失败响应：ok / error / stage。"""
    return jsonify({"ok": False, "error": error, "stage": stage}), status


def _tts_audio_file(audio_path) -> Path | None:
    """确认 TTS 产物位于 data/tts/、存在且非空，否则返回 None。"""
    if not isinstance(audio_path, str) or not audio_path:
        return None
    try:
        path = Path(audio_path).resolve()
        tts_dir = TTS_AUDIO_DIR.resolve()
        if path.is_file() and path.stat().st_size > 0 and tts_dir in path.parents:
            return path
    except OSError:
        return None
    return None


@app.get("/")
def index():
    return render_template("index.html")


@app.get("/health")
def health():
    """健康检查：服务进程可用即返回 ok。"""
    return jsonify({"ok": True, "status": "healthy"})


@app.get("/api/health")
def api_health():
    return jsonify(
        status="ok",
        llm_model=os.getenv("LLM_MODEL"),
        asr_model=os.getenv("ASR_MODEL"),
    )


@app.post("/api/chat")
def api_chat():
    payload = request.get_json(silent=True) or {}
    messages = payload.get("messages")
    if not messages and payload.get("text"):
        messages = [{"role": "user", "content": payload["text"]}]
    if not isinstance(messages, list) or not messages:
        return jsonify(error="缺少 messages 或 text 字段"), 400
    return jsonify(reply=chat(messages))


@app.errorhandler(RequestEntityTooLarge)
def handle_too_large(_exc):
    return jsonify({"ok": False, "error": "上传内容超过 10MB 限制"}), 413


@app.post("/api/asr")
def api_asr():
    """接收 multipart/form-data 音频文件并识别。

    表单字段：
        audio     待识别音频文件（必填）
        language  语种，默认 yue（粤语）
    """
    audio = request.files.get("audio")
    if audio is None or not audio.filename:
        return jsonify({"ok": False, "error": "缺少音频文件，字段名应为 audio"}), 400

    language = (request.form.get("language") or DEFAULT_ASR_LANGUAGE).strip() or DEFAULT_ASR_LANGUAGE
    suffix = _safe_suffix(audio.filename)

    fd, tmp_path = tempfile.mkstemp(suffix=suffix)
    os.close(fd)
    try:
        audio.save(tmp_path)
        if os.path.getsize(tmp_path) == 0:
            return jsonify({"ok": False, "error": "上传的音频文件为空"}), 400

        result = transcribe(tmp_path, language=language)
    except OSError:
        return jsonify({"ok": False, "error": "音频文件保存或读取失败"}), 500
    finally:
        try:
            os.remove(tmp_path)
        except OSError:
            pass

    status = 200 if result.get("ok") else 502
    return jsonify(result), status


@app.post("/api/translate")
def api_translate():
    """接收 JSON 文本并转换语言。

    请求体：
        text         待转换文本（必填）
        source_lang  源语言，如 cantonese / yue / 粤语（必填）
        target_lang  目标语言，如 mandarin / zh / 普通话（必填）
    """
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return jsonify({"ok": False, "error": "请求体必须是 JSON 对象"}), 400

    missing = [key for key in ("text", "source_lang", "target_lang") if not data.get(key)]
    if missing:
        return jsonify({"ok": False, "error": f"缺少必要参数：{', '.join(missing)}"}), 400

    text = data["text"]
    if not isinstance(text, str):
        return jsonify({"ok": False, "error": "text 必须是字符串"}), 400
    if not text.strip():
        return jsonify({"ok": False, "error": "text 不能为空"}), 400

    result = translate(text, data["source_lang"], data["target_lang"])
    status = 200 if result.get("ok") else 502
    return jsonify(result), status


@app.post("/api/memo")
def api_memo():
    """接收原文并提取结构化的办事备忘信息。"""
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return _failure("请求体必须是 JSON 对象", "input", 400)
    if "text" not in data:
        return _failure("缺少必要参数：text", "input", 400)

    text = data["text"]
    if not isinstance(text, str):
        return _failure("text 必须是字符串", "input", 400)
    if not text.strip():
        return _failure("text 不能为空", "input", 400)
    if len(text) > 4000:
        return _failure("text 不能超过 4000 字符", "input", 400)

    result = extract_memo(text)
    status = 200 if result.get("ok") else 502
    return jsonify(result), status


@app.post("/api/notice-speak")
def api_notice_speak():
    """把核对后的通知文字转成粤语口语稿，并合成粤语音频。

    请求体：
        text  通知原文（必填，最多 2000 字；不保存，仅用于本次生成）
    """
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return _failure("请求体必须是 JSON 对象", "input", 400)
    text = data.get("text")
    if not isinstance(text, str) or not text.strip():
        return _failure("缺少通知文字（text）", "input", 400)

    try:
        summary = cantonese_notice_summary(text)
        if not summary.get("ok"):
            return _failure(summary.get("error") or "生成粤语播报失败", "llm", 502)

        spoken = (summary.get("text") or "").strip()
        if not spoken:
            return _failure("粤语播报稿为空，请重试", "llm", 502)
        if len(spoken) > MAX_TTS_TEXT_LENGTH:
            return _failure(
                f"粤语播报稿超过 {MAX_TTS_TEXT_LENGTH} 字符，无法合成语音",
                "tts",
                400,
            )

        tts_result = synthesize(spoken, "yue")
        if not tts_result.get("ok"):
            return _failure(tts_result.get("error") or "粤语音频合成失败", "tts", 502)

        audio_file = _tts_audio_file(tts_result.get("audio_path"))
        if audio_file is None:
            return _failure("语音合成结果无效或音频文件不可用", "tts", 502)

        return jsonify(
            {
                "ok": True,
                "spoken_text": spoken,
                "audio_url": url_for("api_audio", filename=audio_file.name),
            }
        )
    except Exception:
        # 兜底：不把异常细节（可能含密钥、请求头等）返回客户端
        return _failure("服务内部错误，请稍后重试", "internal", 500)


@app.post("/api/cantonese-styles")
def api_cantonese_styles():
    """一次生成朋友聊天与礼貌正式两种粤语，并分别合成音频。"""
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return _failure("请求体必须是 JSON 对象", "input", 400)

    text = data.get("text")
    if not isinstance(text, str) or not text.strip():
        return _failure("text 必须是非空字符串", "input", 400)
    content = text.strip()
    if len(content) > MAX_TTS_TEXT_LENGTH:
        return _failure(f"text 不能超过 {MAX_TTS_TEXT_LENGTH} 字符", "input", 400)

    try:
        result = cantonese_social_styles(content)
        if not result.get("ok"):
            return _failure(result.get("error") or "生成粤语双风格文本失败", "llm", 502)

        styles = {}
        for style in ("friend", "formal"):
            item = result[style]
            spoken = item["text"]
            if len(spoken) > MAX_TTS_TEXT_LENGTH:
                return _failure(
                    f"{style} 粤语稿超过 {MAX_TTS_TEXT_LENGTH} 字符，无法合成语音",
                    "tts",
                    400,
                )

            tts_result = synthesize(spoken, "yue")
            if not tts_result.get("ok"):
                return _failure(tts_result.get("error") or "粤语音频合成失败", "tts", 502)

            audio_file = _tts_audio_file(tts_result.get("audio_path"))
            if audio_file is None:
                return _failure("语音合成结果无效或音频文件不可用", "tts", 502)

            styles[style] = {
                "text": spoken,
                "jyutping": item["jyutping"],
                "audio_url": url_for("api_audio", filename=audio_file.name),
            }

        return jsonify({"ok": True, **styles})
    except Exception:
        # 兜底：不把异常细节（可能含密钥、请求头等）返回客户端
        return _failure("服务内部错误，请稍后重试", "internal", 500)


@app.get("/api/audio/<filename>")
def api_audio(filename):
    """播放 data/tts/ 下的音频文件，拒绝路径穿越与不支持的扩展名。"""
    if filename != Path(filename).name or Path(filename).suffix.lower() not in ALLOWED_AUDIO_EXTENSIONS:
        return jsonify({"ok": False, "error": "非法音频文件名"}), 400
    try:
        return send_from_directory(TTS_AUDIO_DIR, filename)
    except NotFound:
        return jsonify({"ok": False, "error": "音频文件不存在"}), 404


@app.post("/api/tts")
def api_tts():
    """把任意普通话或粤语文本合成为语音。"""
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return _failure("请求体必须是 JSON 对象", "input", 400)
    text = data.get("text")
    language = _canonical_lang(data.get("language"))
    if not isinstance(text, str) or not text.strip():
        return _failure("text 必须是非空字符串", "input", 400)
    if len(text) > MAX_TTS_TEXT_LENGTH:
        return _failure(f"text 不能超过 {MAX_TTS_TEXT_LENGTH} 字符", "input", 400)
    if language is None:
        return _failure("language 仅支持 yue 或 zh", "input", 400)
    result = synthesize(text.strip(), language)
    if not result.get("ok"):
        return _failure(result.get("error") or "语音合成失败", "tts", 502)
    audio_file = _tts_audio_file(result.get("audio_path"))
    if audio_file is None:
        return _failure("语音合成结果无效或音频文件不可用", "tts", 502)
    return jsonify({"ok": True, "audio_url": url_for("api_audio", filename=audio_file.name)})


@app.post("/api/ocr")
def api_ocr():
    image = request.files.get("image")
    if image is None or not image.filename:
        return _failure("缺少图片文件，字段名应为 image", "input", 400)
    try:
        data = image.read()
        if not data:
            return _failure("上传的图片为空", "input", 400)
        return jsonify(recognize_notice(data, image.mimetype))
    except RuntimeError as exc:
        return _failure(str(exc), "ocr", 502)
    except Exception:
        return _failure("图片识别服务内部错误，请稍后重试", "internal", 500)


@app.post("/api/notice")
def api_notice():
    data = request.get_json(silent=True)
    text = data.get("text") if isinstance(data, dict) else None
    if not isinstance(text, str) or not text.strip():
        return _failure("text 必须是非空字符串", "input", 400)
    if len(text) > 4000:
        return _failure("text 不能超过 4000 字符", "input", 400)
    try:
        return jsonify(explain_notice(text.strip()))
    except RuntimeError as exc:
        return _failure(str(exc), "notice", 502)
    except Exception:
        return _failure("通知讲解服务内部错误，请稍后重试", "internal", 500)


@app.post("/api/social")
def api_social():
    data = request.get_json(silent=True)
    text = data.get("text") if isinstance(data, dict) else None
    if not isinstance(text, str) or not text.strip():
        return _failure("text 必须是非空字符串", "input", 400)
    if len(text) > 300:
        return _failure("text 不能超过 300 字符", "input", 400)
    try:
        return jsonify(social_translate(text.strip()))
    except RuntimeError as exc:
        return _failure(str(exc), "social", 502)
    except Exception:
        return _failure("社交翻译服务内部错误，请稍后重试", "internal", 500)


@app.get("/sw.js")
def service_worker():
    response = send_from_directory(Path(app.static_folder), "sw.js")
    response.headers["Service-Worker-Allowed"] = "/"
    return response


@app.post("/api/pipeline")
def api_pipeline():
    """上传音频 → 语音识别 → 文本转换 → 语音合成。

    默认保留完整 JSON 响应；请求 Accept: application/x-ndjson 时，ASR 和译文
    完成后各立即发送一行，最后发送音频结果，处理顺序与完整音频保持不变。
    """
    started = time.perf_counter()
    request_id = request.headers.get("X-Request-Id") or uuid.uuid4().hex[:12]
    timing = {}
    audio = request.files.get("audio")
    if audio is None or not audio.filename:
        return _failure("缺少音频文件，字段名应为 audio", "input", 400)

    source = _canonical_lang(request.form.get("source_lang") or "yue")
    target = _canonical_lang(request.form.get("target_lang") or "zh")
    if source is None or target is None:
        return _failure("仅支持粤语（yue）与普通话（zh）之间的转换", "input", 400)
    if source == target:
        return _failure("源语言与目标语言不能相同", "input", 400)

    suffix = _safe_suffix(audio.filename)
    fd, tmp_path = tempfile.mkstemp(suffix=suffix)
    os.close(fd)

    def remove_temp():
        try:
            os.remove(tmp_path)
        except OSError:
            pass

    stage_started = time.perf_counter()
    try:
        audio.save(tmp_path)
        audio_bytes = os.path.getsize(tmp_path)
        timing["audio_save_ms"] = round((time.perf_counter() - stage_started) * 1000, 1)
    except OSError:
        remove_temp()
        return _failure("音频文件保存或读取失败", "input", 500)
    if audio_bytes == 0:
        remove_temp()
        return _failure("上传的音频文件为空", "input", 400)

    def pipeline_events():
        try:
            stage_started = time.perf_counter()
            asr_result = transcribe(tmp_path, language=source)
            timing["asr_total_ms"] = round((time.perf_counter() - stage_started) * 1000, 1)
            if not asr_result.get("ok"):
                yield {
                    "type": "error", "ok": False, "stage": "asr", "_status": 502,
                    "error": asr_result.get("error") or "语音识别失败",
                }
                return
            asr_text = asr_result.get("text") or ""
            yield {
                "type": "asr", "ok": True, "request_id": request_id,
                "asr_text": asr_text, "timing_ms": dict(timing),
            }

            stage_started = time.perf_counter()
            llm_result = translate(asr_text, source, target)
            timing["translate_total_ms"] = round((time.perf_counter() - stage_started) * 1000, 1)
            if not llm_result.get("ok"):
                yield {
                    "type": "error", "ok": False, "stage": "translate", "_status": 502,
                    "error": llm_result.get("error") or "文本转换失败",
                }
                return
            translated_text = llm_result.get("text") or ""
            yield {
                "type": "translation", "ok": True, "request_id": request_id,
                "asr_text": asr_text, "translated_text": translated_text,
                "timing_ms": dict(timing),
            }

            if len(translated_text) > MAX_TTS_TEXT_LENGTH:
                yield {
                    "type": "error", "ok": False, "stage": "tts", "_status": 400,
                    "error": f"转换后的文本超过 {MAX_TTS_TEXT_LENGTH} 字符，无法合成语音",
                }
                return

            stage_started = time.perf_counter()
            tts_result = synthesize(translated_text, target)
            timing["tts_total_ms"] = round((time.perf_counter() - stage_started) * 1000, 1)
            if not tts_result.get("ok"):
                yield {
                    "type": "error", "ok": False, "stage": "tts", "_status": 502,
                    "error": tts_result.get("error") or "语音合成失败",
                }
                return

            audio_file = _tts_audio_file(tts_result.get("audio_path"))
            if audio_file is None:
                yield {
                    "type": "error", "ok": False, "stage": "tts", "_status": 502,
                    "error": "语音合成结果无效或音频文件不可用",
                }
                return

            timing["server_total_ms"] = round((time.perf_counter() - started) * 1000, 1)
            service_timing = {
                "asr": asr_result.get("timing_ms") or {},
                "translate": llm_result.get("timing_ms") or {},
                "tts": tts_result.get("timing_ms") or {},
            }
            print(
                "PipelinePerf "
                + json.dumps(
                    {
                        "request_id": request_id,
                        "source": source,
                        "target": target,
                        "audio_bytes": audio_bytes,
                        "timing_ms": timing,
                        "service_timing_ms": service_timing,
                    },
                    ensure_ascii=False,
                ),
                flush=True,
            )
            yield {
                "type": "result",
                "ok": True,
                "request_id": request_id,
                "asr_text": asr_text,
                "translated_text": translated_text,
                "audio_url": url_for("api_audio", filename=audio_file.name),
                "timing_ms": timing,
                "service_timing_ms": service_timing,
            }
        except Exception:
            # 兜底：不把异常细节（可能含密钥、请求头等）返回客户端
            yield {
                "type": "error", "ok": False, "stage": "internal", "_status": 500,
                "error": "服务内部错误，请稍后重试",
            }
        finally:
            remove_temp()

    if "application/x-ndjson" in request.headers.get("Accept", ""):
        def ndjson():
            for event in pipeline_events():
                event.pop("_status", None)
                yield json.dumps(event, ensure_ascii=False) + "\n"

        return Response(
            stream_with_context(ndjson()),
            content_type="application/x-ndjson; charset=utf-8",
            headers={
                "Cache-Control": "no-store",
                "X-Accel-Buffering": "no",
                "X-Request-Id": request_id,
            },
        )

    try:
        for event in pipeline_events():
            if event["type"] == "error":
                return _failure(event["error"], event["stage"], event["_status"])
            if event["type"] == "result":
                event.pop("type")
                return jsonify(event)
        return _failure("服务没有返回处理结果", "internal", 500)
    finally:
        remove_temp()


if __name__ == "__main__":
    app.run(host="0.0.0.0", port=5000, debug=False)
