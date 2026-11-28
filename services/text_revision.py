"""乡音无界（XiangYin）—— 识别结果二次编辑服务。

用户改完识别原文或译文后重新生成结果，不需要重新录音：
    regenerate_from_source       修改原文 -> 重新翻译 -> 重新合成
    regenerate_from_translation  修改译文 -> 只重新合成
本模块不调用 ASR，也不读取任何音频文件；翻译和合成分别复用
services.llm.translate 与 services.tts.synthesize，不改变它们的行为。
"""

from pathlib import Path

from services import llm, tts

# 语言别名 -> 规范语言码，与项目其他服务保持一致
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

# tts 未暴露上限时的兜底值，与 tts.synthesize 的 600 字符保持一致
_DEFAULT_MAX_TEXT_LENGTH = 600


def _max_text_length() -> int:
    """取 tts 当前的文本上限，避免两处限制不一致。"""
    value = getattr(tts, "_MAX_TEXT_LENGTH", _DEFAULT_MAX_TEXT_LENGTH)
    if isinstance(value, int) and not isinstance(value, bool) and value > 0:
        return value
    return _DEFAULT_MAX_TEXT_LENGTH


def _normalize_language(language) -> str | None:
    """把语言标识统一成 yue 或 zh，无法识别时返回 None。"""
    if not isinstance(language, str):
        return None
    return _LANG_ALIASES.get(language.strip().lower())


def _fail(stage: str, code: str, message: str, **extra) -> dict:
    result = {"ok": False, "stage": stage, "code": code, "error": message}
    result.update(extra)
    return result


def _validate_text(text, label: str, max_length: int):
    """校验用户提交的文本，返回 (清理后的文本, 错误)，二者必有其一为 None。

    只去除首尾空白，不做截断；超长时直接报错，保留用户原始输入。
    """
    if not isinstance(text, str):
        return None, _fail("input", "invalid_text", f"{label}必须是字符串")
    content = text.strip()
    if not content:
        return None, _fail("input", "empty_text", f"{label}不能为空")
    if len(content) > max_length:
        return None, _fail(
            "input", "text_too_long",
            f"{label}长度 {len(content)} 超过上限 {max_length} 字符，请精简后重试",
        )
    return content, None


def _synthesize(translated_text: str, target_lang: str, **extra) -> dict:
    """调用 TTS 并确认新音频真实存在且非空。

    失败时把译文一并带回，前端可直接展示译文并让用户再次生成语音。
    tts.synthesize 负责生成唯一文件名，本函数不写入、不删除任何文件。
    """
    result = tts.synthesize(translated_text, target_lang)
    if not isinstance(result, dict) or not result.get("ok"):
        message = result.get("error") if isinstance(result, dict) else None
        return _fail(
            "tts", "tts_failed", message or "语音合成失败，请稍后重试",
            translated_text=translated_text, target_lang=target_lang, **extra,
        )

    path_value = result.get("audio_path")
    if not isinstance(path_value, str) or not path_value.strip():
        return _fail(
            "tts", "tts_failed", "语音合成未返回音频路径",
            translated_text=translated_text, target_lang=target_lang, **extra,
        )

    path = Path(path_value)
    try:
        usable = path.is_file() and path.stat().st_size > 0
    except OSError:
        usable = False
    if not usable:
        return _fail(
            "tts", "audio_missing", "语音合成结果文件不存在或为空，请重试",
            translated_text=translated_text, target_lang=target_lang, **extra,
        )
    return {"ok": True, "audio_path": str(path)}


def _check_translation(translated, max_length, source_text, source, target) -> dict | None:
    """校验 llm.translate 的返回，失败时返回统一错误，成功返回 None。"""
    extra = {"source_text": source_text, "source_lang": source, "target_lang": target}
    if not isinstance(translated, dict) or not translated.get("ok"):
        message = translated.get("error") if isinstance(translated, dict) else None
        return _fail("translate", "translate_failed", message or "翻译失败，请稍后重试", **extra)

    text = translated.get("text")
    if not isinstance(text, str) or not text.strip():
        return _fail("translate", "empty_translation", "翻译结果为空，请修改原文后重试", **extra)
    if len(text.strip()) > max_length:
        return _fail(
            "translate", "translation_too_long",
            f"译文长度 {len(text.strip())} 超过语音合成上限 {max_length} 字符，请精简原文后重试",
            translated_text=text.strip(), **extra,
        )
    return None


def regenerate_from_source(text, source_lang, target_lang) -> dict:
    """修改识别原文后重新翻译并合成语音，不调用 ASR，也不需要音频输入。

    参数:
        text: 用户修改后的原文。
        source_lang: 原文语言，yue / zh 或项目已有别名。
        target_lang: 目标语言，取值同上，不能与 source_lang 相同。

    返回:
        成功: {'ok': True, 'source_text', 'translated_text',
               'source_lang', 'target_lang', 'audio_path': '新音频绝对路径'}
        失败: {'ok': False, 'stage': 'input' | 'translate' | 'tts',
               'code', 'error'}，翻译或合成失败时会带上已得到的文本。

    每次成功调用都会生成新的音频文件，不覆盖也不删除已有音频。
    """
    max_length = _max_text_length()
    content, error = _validate_text(text, "原文", max_length)
    if error:
        return error

    source = _normalize_language(source_lang)
    if source is None:
        return _fail(
            "input", "unsupported_language",
            f"不支持的源语言：{source_lang}，可选 yue 或 zh",
            source_text=content,
        )
    target = _normalize_language(target_lang)
    if target is None:
        return _fail(
            "input", "unsupported_language",
            f"不支持的目标语言：{target_lang}，可选 yue 或 zh",
            source_text=content, source_lang=source,
        )
    if source == target:
        return _fail(
            "input", "same_language", "源语言与目标语言不能相同",
            source_text=content, source_lang=source, target_lang=target,
        )

    translated = llm.translate(content, source, target)
    failure = _check_translation(translated, max_length, content, source, target)
    if failure:
        return failure
    translated_text = translated["text"].strip()

    audio = _synthesize(translated_text, target, source_text=content, source_lang=source)
    if not audio.get("ok"):
        return audio
    return {
        "ok": True,
        "source_text": content,
        "translated_text": translated_text,
        "source_lang": source,
        "target_lang": target,
        "audio_path": audio["audio_path"],
    }


def regenerate_from_translation(translated_text, target_lang) -> dict:
    """修改译文后仅重新合成语音，不调用 ASR，也不调用 LLM。

    用户改过的译文会原样送去合成，不做重新翻译或改写。

    参数:
        translated_text: 用户修改后的译文。
        target_lang: 译文语言，yue / zh 或项目已有别名。

    返回:
        成功: {'ok': True, 'translated_text', 'target_lang', 'audio_path'}
        失败: {'ok': False, 'stage': 'input' | 'tts', 'code', 'error'}，
              合成失败时带 translated_text，便于直接重试。

    每次成功调用都会生成新的音频文件，不覆盖也不删除已有音频。
    """
    max_length = _max_text_length()
    content, error = _validate_text(translated_text, "译文", max_length)
    if error:
        return error

    target = _normalize_language(target_lang)
    if target is None:
        return _fail(
            "input", "unsupported_language",
            f"不支持的目标语言：{target_lang}，可选 yue 或 zh",
            translated_text=content,
        )

    audio = _synthesize(content, target)
    if not audio.get("ok"):
        return audio
    return {
        "ok": True,
        "translated_text": content,
        "target_lang": target,
        "audio_path": audio["audio_path"],
    }

