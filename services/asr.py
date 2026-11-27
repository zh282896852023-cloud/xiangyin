"""语音识别服务：将音频转写为文字。"""

import base64
import os

from .client import get_client

DEFAULT_MODEL = "qwen3-asr-flash"

# 兼容接口支持传入的音频格式
SUPPORTED_FORMATS = {"wav", "mp3", "m4a", "aac", "ogg", "webm", "flac", "amr"}


def _audio_format(filename: str) -> str:
    ext = os.path.splitext(filename)[1].lstrip(".").lower()
    if ext not in SUPPORTED_FORMATS:
        raise ValueError(
            f"不支持的音频格式：{ext or '未知'}，请使用 {'/'.join(sorted(SUPPORTED_FORMATS))}"
        )
    return ext


def transcribe(audio_bytes: bytes, filename: str) -> str:
    """将上传的音频内容转写为文本。"""
    audio_format = _audio_format(filename)
    data_url = "data:audio/{fmt};base64,{data}".format(
        fmt=audio_format,
        data=base64.b64encode(audio_bytes).decode("ascii"),
    )
    completion = get_client().chat.completions.create(
        model=os.getenv("ASR_MODEL", DEFAULT_MODEL),
        messages=[
            {
                "role": "user",
                "content": [
                    {
                        "type": "input_audio",
                        "input_audio": {"data": data_url, "format": audio_format},
                    }
                ],
            }
        ],
    )
    return (completion.choices[0].message.content or "").strip()
