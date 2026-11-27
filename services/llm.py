"""对话服务：调用通义千问生成回复。"""

import os
from typing import Any, Dict, List

from .client import get_client

DEFAULT_MODEL = "qwen3.8-flash"

SYSTEM_PROMPT = (
    "你是「乡音无界」的方言文化助手。"
    "请用简洁、友好的中文回答，帮助用户了解各地方言、解释方言表达或进行普通话与方言之间的转换。"
)


def chat(messages: List[Dict[str, Any]], temperature: float = 0.7) -> str:
    """传入对话消息列表，返回模型回复文本。"""
    completion = get_client().chat.completions.create(
        model=os.getenv("LLM_MODEL", DEFAULT_MODEL),
        messages=[{"role": "system", "content": SYSTEM_PROMPT}, *messages],
        temperature=temperature,
    )
    return (completion.choices[0].message.content or "").strip()
