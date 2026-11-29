"""乡音无界（XiangYin）—— 语音合成（TTS）服务。

使用阿里云百炼非实时 Qwen-TTS 接口（HTTP，非 WebSocket）：
    POST /api/v1/services/aigc/multimodal-generation/generation
配置项来自项目根目录 .env：DASHSCOPE_API_KEY、DASHSCOPE_BASE_URL、DASHSCOPE_REGION。
"""

import os
import time
import uuid
from pathlib import Path

import requests
from dotenv import load_dotenv

# 项目根目录的 .env（services/ 的上一级），不受启动目录影响
_ENV_PATH = Path(__file__).resolve().parents[1] / ".env"
load_dotenv(_ENV_PATH)

_MODEL = "qwen3-tts-flash"
_LANGUAGE_TYPE = "Chinese"  # 官方支持的取值；粤语也归入 Chinese，音色区分方言
_MAX_TEXT_LENGTH = 600
_TIMEOUT_SECONDS = 60

# 输出目录与接口路径
_TTS_DIR = Path(__file__).resolve().parents[1] / "data" / "tts"
_TTS_PATH = "/api/v1/services/aigc/multimodal-generation/generation"

# language 别名 -> (音色, 是否为粤语)
_VOICE_MAP = {
    "yue": "Kiki",
    "cantonese": "Kiki",
    "zh-yue": "Kiki",
    "zh_yue": "Kiki",
    "粤语": "Kiki",
    "广东话": "Kiki",
    "zh": "Serena",
    "zh-cn": "Serena",
    "zh_cn": "Serena",
    "cmn": "Serena",
    "mandarin": "Serena",
    "普通话": "Serena",
    "国语": "Serena",
}

# 下载音频时 Content-Type -> 扩展名
_CONTENT_TYPE_EXT = {
    "audio/wav": ".wav",
    "audio/x-wav": ".wav",
    "audio/wave": ".wav",
    "audio/mpeg": ".mp3",
    "audio/mp3": ".mp3",
    "audio/mp4": ".m4a",
    "audio/aac": ".aac",
    "audio/flac": ".flac",
    "audio/ogg": ".ogg",
    "audio/opus": ".opus",
    "audio/webm": ".webm",
}


def _tts_endpoint() -> str:
    """根据 DASHSCOPE_BASE_URL / DASHSCOPE_REGION 推导 TTS HTTP 接口地址。"""
    base_url = (os.getenv("DASHSCOPE_BASE_URL") or "").strip().rstrip("/")
    region = (os.getenv("DASHSCOPE_REGION") or "").strip().lower()

    if base_url:
        # OpenAI 兼容地址形如 https://dashscope.aliyuncs.com/compatible-mode/v1
        # 取 scheme://host 后拼接 TTS 路径
        if "://" in base_url:
            scheme, rest = base_url.split("://", 1)
            host = rest.split("/", 1)[0]
            origin = f"{scheme}://{host}"
        else:
            origin = "https://" + base_url.split("/", 1)[0]
    elif region in {"ap-southeast-1", "singapore", "intl", "international"}:
        origin = "https://dashscope-intl.aliyuncs.com"
    else:
        origin = "https://dashscope.aliyuncs.com"

    return origin + _TTS_PATH


def _pick_extension(url: str, content_type: str) -> str:
    """按响应 Content-Type 判断音频格式，取不到时退回 URL 后缀或 .wav。"""
    mime = (content_type or "").split(";", 1)[0].strip().lower()
    if mime in _CONTENT_TYPE_EXT:
        return _CONTENT_TYPE_EXT[mime]
    suffix = Path(url.split("?", 1)[0]).suffix.lower()
    if suffix and len(suffix) <= 6:
        return suffix
    return ".wav"


def _error_message(resp: requests.Response) -> str:
    """从百炼错误响应中提取 code/message，不输出请求头与密钥。"""
    try:
        body = resp.json()
    except ValueError:
        return f"TTS 请求失败（HTTP {resp.status_code}）"
    code = body.get("code") or body.get("error", {}).get("code")
    message = body.get("message") or body.get("error", {}).get("message")
    if code and message:
        return f"TTS 请求失败（HTTP {resp.status_code}，{code}）：{message}"
    if message:
        return f"TTS 请求失败（HTTP {resp.status_code}）：{message}"
    return f"TTS 请求失败（HTTP {resp.status_code}）"


def _fix_wav_header(data: bytes) -> bytes:
    """回填流式 WAV 的 RIFF/data 大小字段，避免播放器按 0x7FFFFFFF 解析。

    仅处理 RIFF/WAVE 容器；非 WAV 数据原样返回，音频采样数据不做任何改动。
    """
    if len(data) < 12 or data[:4] != b"RIFF" or data[8:12] != b"WAVE":
        return data

    pos = 12
    while pos + 8 <= len(data):
        chunk_id = data[pos : pos + 4]
        chunk_size = int.from_bytes(data[pos + 4 : pos + 8], "little")
        if chunk_id == b"data":
            real_size = len(data) - (pos + 8)
            fixed = bytearray(data)
            fixed[pos + 4 : pos + 8] = real_size.to_bytes(4, "little")
            fixed[4:8] = (len(data) - 8).to_bytes(4, "little")
            return bytes(fixed)
        if chunk_size == 0x7FFFFFFF or pos + 8 + chunk_size > len(data):
            break
        pos += 8 + chunk_size + (chunk_size & 1)
    return data


def synthesize(text: str, language: str) -> dict:
    """把文本合成为语音并保存到本地。

    参数:
        text: 待合成文本，最长 600 字符。
        language: yue / cantonese / 粤语（音色 Kiki）或 zh / zh-cn / mandarin / 普通话（音色 Serena）。

    返回:
        成功: {'ok': True, 'audio_path': '本地音频绝对路径'}
        失败: {'ok': False, 'error': '具体错误原因'}
    """
    if not isinstance(text, str):
        return {"ok": False, "error": "待合成文本必须是字符串"}
    content = text.strip()
    if not content:
        return {"ok": False, "error": "待合成文本为空"}
    if len(content) > _MAX_TEXT_LENGTH:
        return {"ok": False, "error": f"待合成文本超过 {_MAX_TEXT_LENGTH} 字符限制"}

    if not isinstance(language, str):
        return {"ok": False, "error": "language 必须是字符串，例如 yue 或 zh"}
    voice = _VOICE_MAP.get(language.strip().lower())
    if voice is None:
        return {"ok": False, "error": f"不支持的语言：{language}，可选 yue / cantonese / 粤语 或 zh / mandarin / 普通话"}

    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        return {"ok": False, "error": "未配置 DASHSCOPE_API_KEY，请检查项目根目录的 .env"}

    payload = {
        "model": _MODEL,
        "input": {
            "text": content,
            "voice": voice,
            "language_type": _LANGUAGE_TYPE,
        },
    }

    try:
        generation_started = time.perf_counter()
        resp = requests.post(
            _tts_endpoint(),
            headers={
                "Authorization": f"Bearer {api_key}",
                "Content-Type": "application/json",
            },
            json=payload,
            timeout=_TIMEOUT_SECONDS,
        )
        generation_ms = round((time.perf_counter() - generation_started) * 1000, 1)
    except requests.Timeout:
        return {"ok": False, "error": "TTS 请求超时，请稍后重试"}
    except requests.ConnectionError:
        return {"ok": False, "error": "网络连接失败，无法访问语音合成服务"}
    except requests.RequestException:
        return {"ok": False, "error": "TTS 请求发送失败，请检查网络"}

    if resp.status_code != 200:
        return {"ok": False, "error": _error_message(resp)}

    try:
        body = resp.json()
    except ValueError:
        return {"ok": False, "error": "TTS 返回内容不是合法 JSON"}

    if body.get("code") and not body.get("output"):
        message = body.get("message") or "未知错误"
        return {"ok": False, "error": f"语音合成失败（{body.get('code')}）：{message}"}

    audio_url = (body.get("output") or {}).get("audio", {}).get("url")
    if not audio_url:
        return {"ok": False, "error": "TTS 返回结果中缺少 output.audio.url"}

    try:
        download_started = time.perf_counter()
        audio_resp = requests.get(audio_url, timeout=_TIMEOUT_SECONDS)
        download_ms = round((time.perf_counter() - download_started) * 1000, 1)
    except requests.Timeout:
        return {"ok": False, "error": "音频下载超时，请稍后重试"}
    except requests.ConnectionError:
        return {"ok": False, "error": "音频下载失败，无法连接音频地址"}
    except requests.RequestException:
        return {"ok": False, "error": "音频下载失败"}

    if audio_resp.status_code != 200:
        return {"ok": False, "error": f"音频下载失败（HTTP {audio_resp.status_code}）"}
    audio_bytes = audio_resp.content
    if not audio_bytes:
        return {"ok": False, "error": "音频下载失败，返回内容为空"}
    audio_bytes = _fix_wav_header(audio_bytes)

    extension = _pick_extension(audio_url, audio_resp.headers.get("Content-Type", ""))
    filename = f"tts_{time.strftime('%Y%m%d_%H%M%S')}_{uuid.uuid4().hex[:8]}{extension}"

    try:
        save_started = time.perf_counter()
        _TTS_DIR.mkdir(parents=True, exist_ok=True)
        audio_path = _TTS_DIR / filename
        audio_path.write_bytes(audio_bytes)
        save_ms = round((time.perf_counter() - save_started) * 1000, 1)
    except OSError:
        return {"ok": False, "error": "音频保存到本地失败"}

    return {
        "ok": True,
        "audio_path": str(audio_path),
        "timing_ms": {
            "generation_request_ms": generation_ms,
            "audio_download_ms": download_ms,
            "save_ms": save_ms,
        },
    }
