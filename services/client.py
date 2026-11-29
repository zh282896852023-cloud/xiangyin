"""共享的 DashScope OpenAI 兼容客户端。"""

import os
from functools import lru_cache

from openai import OpenAI

DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"


@lru_cache(maxsize=1)
def get_client() -> OpenAI:
    """按需创建客户端，缺少密钥时给出明确提示。"""
    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        raise RuntimeError(
            "未配置 DASHSCOPE_API_KEY，请将 .env.example 复制为 .env 并填入真实密钥"
        )
    return OpenAI(
        api_key=api_key,
        base_url=os.getenv("DASHSCOPE_BASE_URL", DEFAULT_BASE_URL),
    )
