"""乡音无界（XiangYin）—— 语音识别（ASR）服务。

调用阿里云百炼（DashScope）OpenAI 兼容接口，使用 qwen3-asr-flash 识别本地音频。
配置项来自项目根目录 .env：DASHSCOPE_API_KEY、DASHSCOPE_BASE_URL。
"""

import base64
import mimetypes
import os
import time
from pathlib import Path

from dotenv import load_dotenv
from openai import (
    APIConnectionError,
    APIStatusError,
    APITimeoutError,
    AuthenticationError,
    OpenAI,
    RateLimitError,
)

# 项目根目录的 .env（services/ 的上一级），不受启动目录影响
_ENV_PATH = Path(__file__).resolve().parents[1] / ".env"
load_dotenv(_ENV_PATH)

_DEFAULT_MODEL = "qwen3-asr-flash"
_DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"
_DEFAULT_LANGUAGE = "yue"  # 默认粤语
_TIMEOUT_SECONDS = 60.0
_MAX_AUDIO_BYTES = 10 * 1024 * 1024  # 百炼限制：音频不超过 10MB

# 常见音频扩展名 -> MIME 类型（Data URI 需要）
_AUDIO_MIME_TYPES = {
    ".wav": "audio/wav",
    ".mp3": "audio/mpeg",
    ".m4a": "audio/mp4",
    ".aac": "audio/aac",
    ".flac": "audio/flac",
    ".ogg": "audio/ogg",
    ".opus": "audio/opus",
    ".webm": "audio/webm",
    ".amr": "audio/amr",
}


def _mime_type(path: Path) -> str:
    """按扩展名推断音频 MIME 类型，无法识别时返回 audio/mpeg。"""
    mime = _AUDIO_MIME_TYPES.get(path.suffix.lower())
    if mime:
        return mime
    guessed, _ = mimetypes.guess_type(path.name)
    return guessed or "audio/mpeg"


def transcribe(audio_path: str, language: str = "yue") -> dict:
    """识别本地音频文件中的语音。

    参数:
        audio_path: 本地音频文件路径。
        language: 音频语种，默认 yue（粤语）；也可传 zh、en 等百炼支持的语种。

    返回:
        成功: {'ok': True, 'text': '识别文字'}
        失败: {'ok': False, 'error': '错误原因'}
    """
    if not isinstance(audio_path, str) or not audio_path.strip():
        return {"ok": False, "error": "音频文件路径不能为空"}

    if not isinstance(language, str):
        return {"ok": False, "error": "language 必须是字符串，例如 yue"}
    lang = language.strip() or _DEFAULT_LANGUAGE

    path = Path(audio_path).expanduser()
    read_started = time.perf_counter()
    try:
        if not path.exists():
            return {"ok": False, "error": f"音频文件不存在：{audio_path}"}
        if not path.is_file():
            return {"ok": False, "error": f"路径不是文件：{audio_path}"}
        size = path.stat().st_size
        if size == 0:
            return {"ok": False, "error": "音频文件为空"}
        if size > _MAX_AUDIO_BYTES:
            return {"ok": False, "error": "音频文件超过 10MB 限制，请压缩或截短后重试"}
        audio_bytes = path.read_bytes()
    except OSError as exc:
        return {"ok": False, "error": f"读取音频文件失败：{exc.strerror or type(exc).__name__}"}

    data_uri = f"data:{_mime_type(path)};base64,{base64.b64encode(audio_bytes).decode('ascii')}"
    if len(data_uri.encode("utf-8")) > _MAX_AUDIO_BYTES:
        return {"ok": False, "error": "音频编码后超过 10MB 限制，请压缩或截短后重试"}
    prepare_ms = round((time.perf_counter() - read_started) * 1000, 1)

    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        return {"ok": False, "error": "未配置 DASHSCOPE_API_KEY，请检查项目根目录的 .env"}

    base_url = os.getenv("DASHSCOPE_BASE_URL") or _DEFAULT_BASE_URL
    model = os.getenv("ASR_MODEL") or _DEFAULT_MODEL

    messages = [
        {
            "role": "user",
            "content": [
                {"type": "input_audio", "input_audio": {"data": data_uri}},
            ],
        }
    ]

    try:
        client_started = time.perf_counter()
        client = OpenAI(api_key=api_key, base_url=base_url, timeout=_TIMEOUT_SECONDS)
        client_create_ms = round((time.perf_counter() - client_started) * 1000, 1)
        request_started = time.perf_counter()
        response = client.chat.completions.create(
            model=model,
            messages=messages,
            stream=False,
            extra_body={"asr_options": {"language": lang}},
        )
        request_ms = round((time.perf_counter() - request_started) * 1000, 1)
        result = (response.choices[0].message.content or "").strip()
        if not result:
            return {"ok": False, "error": "模型返回内容为空，请确认音频中有清晰人声"}
        return {
            "ok": True,
            "text": result,
            "timing_ms": {
                "prepare_ms": prepare_ms,
                "client_create_ms": client_create_ms,
                "request_ms": request_ms,
            },
        }
    except APITimeoutError:
        return {"ok": False, "error": "请求超时，请检查网络后重试"}
    except APIConnectionError:
        return {"ok": False, "error": "网络连接失败，无法访问模型服务"}
    except AuthenticationError:
        return {"ok": False, "error": "API 鉴权失败，请检查 DASHSCOPE_API_KEY 是否正确"}
    except RateLimitError:
        return {"ok": False, "error": "请求过于频繁或额度不足，请稍后重试"}
    except APIStatusError as exc:
        return {"ok": False, "error": f"模型服务返回异常（HTTP {exc.status_code}）"}
    except Exception as exc:  # 兜底，避免异常泄漏到调用方
        return {"ok": False, "error": f"识别失败：{type(exc).__name__}"}
