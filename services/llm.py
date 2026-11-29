"""乡音无界（XiangYin）—— 粤语 / 普通话双向文本转换的 LLM 服务。

调用阿里云百炼（DashScope）OpenAI 兼容接口完成翻译。
配置项来自项目根目录 .env：DASHSCOPE_API_KEY、DASHSCOPE_BASE_URL、LLM_MODEL。
"""

import json
import os
import time
from pathlib import Path
from typing import Any, Dict, List

from dotenv import load_dotenv
from openai import (
    APIConnectionError,
    APIStatusError,
    APITimeoutError,
    AuthenticationError,
    OpenAI,
    RateLimitError,
)

from .client import get_client

# 项目根目录的 .env（services/ 的上一级），不受启动目录影响
_ENV_PATH = Path(__file__).resolve().parents[1] / ".env"
load_dotenv(_ENV_PATH)

# 团队约定的初选模型；LLM_MODEL 未配置时使用该默认值
_DEFAULT_MODEL = "qwen3.8-flash"
_DEFAULT_BASE_URL = "https://dashscope.aliyuncs.com/compatible-mode/v1"
_TIMEOUT_SECONDS = 30.0

# 语言别名 -> 规范名称
_LANG_ALIASES = {
    "cantonese": "粤语",
    "yue": "粤语",
    "zh-yue": "粤语",
    "zh_yue": "粤语",
    "粤语": "粤语",
    "广东话": "粤语",
    "mandarin": "普通话",
    "zh": "普通话",
    "zh-cn": "普通话",
    "zh_cn": "普通话",
    "cmn": "普通话",
    "普通话": "普通话",
    "国语": "普通话",
}

_SYSTEM_PROMPT = """你是粤语母语者，负责社区便民服务中的粤语与普通话互译。
规则：
1. 必须真正转换语言，不能照抄原文。
2. 普通话转粤语：使用自然、日常的粤语口语和简体粤语字（如 喺边度、点样、唔该、呢个、几时、佢、啲、咗、睇），符合广东人日常说话习惯。
3. 严禁添加原文没有的内容：不加语气词（如 喂诶、呀、啦）、称呼、问候、客套话，不增不减任何实际信息。
4. 粤语转普通话：输出自然、规范的普通话书面表达。
5. 严格保留原文语义与全部信息，数字、时间、地点、人名、电话保持原样。
6. 药名、剂量和否定关系必须按原话准确表达，不能漏掉「不、没有、未、唔、冇」等否定含义，不补充诊断或用药建议。
7. 面向老年人社区便民服务，表达清楚、礼貌、容易理解。
8. 只输出译文，不加解释、标题、语言标签和引号。
示例：
普通话：你吃饭了吗？ -> 粤语：你食咗饭未？
普通话：这个多少钱？ -> 粤语：呢个几多钱？
普通话：请问洗手间在哪里？ -> 粤语：请问洗手间喺边度？
普通话：您慢慢走，注意安全。 -> 粤语：你慢慢行，小心啲。"""


def _normalize_lang(lang: str) -> str | None:
    """把语言标识统一成「粤语」或「普通话」，无法识别时返回 None。"""
    if not isinstance(lang, str):
        return None
    return _LANG_ALIASES.get(lang.strip().lower())


def translate(text: str, source_lang: str, target_lang: str) -> dict:
    """在粤语与普通话之间转换文本。

    参数:
        text: 待转换文本。
        source_lang: 源语言，支持 cantonese / yue / 粤语 或 mandarin / zh / zh-cn / 普通话。
        target_lang: 目标语言，取值同上。

    返回:
        成功: {'ok': True, 'text': '转换后的文本'}
        失败: {'ok': False, 'error': '错误信息'}
        （失败格式为团队建议方案，最终需与组长确认。）
    """
    if text is None or not isinstance(text, str):
        return {"ok": False, "error": "待转换文本必须是非空字符串"}

    content = text.strip()
    if not content:
        return {"ok": False, "error": "待转换文本为空，请提供需要转换的内容"}

    source = _normalize_lang(source_lang)
    target = _normalize_lang(target_lang)
    if source is None:
        return {"ok": False, "error": f"不支持的源语言：{source_lang}"}
    if target is None:
        return {"ok": False, "error": f"不支持的目标语言：{target_lang}"}
    if source == target:
        return {"ok": True, "text": content}

    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        return {"ok": False, "error": "未配置 DASHSCOPE_API_KEY，请检查项目根目录的 .env"}

    base_url = os.getenv("DASHSCOPE_BASE_URL") or _DEFAULT_BASE_URL
    model = os.getenv("LLM_MODEL") or _DEFAULT_MODEL

    messages = [
        {"role": "system", "content": _SYSTEM_PROMPT},
        {
            "role": "user",
            "content": f"把下面的{source}转换为{target}，只输出译文：\n{content}",
        },
    ]

    try:
        client_started = time.perf_counter()
        client = OpenAI(api_key=api_key, base_url=base_url, timeout=_TIMEOUT_SECONDS)
        client_create_ms = round((time.perf_counter() - client_started) * 1000, 1)
        request_started = time.perf_counter()
        response = client.chat.completions.create(
            model=model,
            messages=messages,
            temperature=0.2,
            max_tokens=max(512, min(len(content) * 4, 4096)),
        )
        request_ms = round((time.perf_counter() - request_started) * 1000, 1)
        result = (response.choices[0].message.content or "").strip()
        if not result:
            return {"ok": False, "error": "模型返回内容为空，请稍后重试"}
        return {
            "ok": True,
            "text": result,
            "timing_ms": {"client_create_ms": client_create_ms, "request_ms": request_ms},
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
        return {"ok": False, "error": f"转换失败：{type(exc).__name__}"}


_NOTICE_SYSTEM_PROMPT = """你是社区便民服务里的粤语播报员，把普通话通知讲成自然、简短的粤语口语。
规则：
1. 第一句只讲「要做乜」，用动词开头，例如「去社区服务中心攞体检表」；第二句起再讲时间、地点、要带的材料、费用、例外情况，原文没有的项直接跳过。
2. 日期、时间、数字、电话、金额、否定词（唔、未、冇、唔使等）必须原样保留，不能改成大概。
3. 不补充、不猜测原文没有的信息；原文看不清或含糊的地方，用「呢度要再核对」提醒。
4. 用日常粤语口语和简体粤语字，不用书面语，不加标题、解释、引号，不寒暄。
5. 全文控制在 120 字以内，最多 4 句。
示例：
原文：本周六上午9点，请带身份证到社区服务中心领取体检表，免费。
粤语：去社区服务中心攞体检表。呢个星期六朝早九点，带身份证去就得，系免费嘅。
"""


def cantonese_notice_summary(text: str) -> dict:
    """把社区通知改写成适合朗读的粤语口语摘要。

    返回:
        成功: {'ok': True, 'text': '粤语播报稿'}
        失败: {'ok': False, 'error': '错误信息'}
    """
    if not isinstance(text, str):
        return {"ok": False, "error": "通知文字必须是字符串"}
    content = text.strip()
    if not content:
        return {"ok": False, "error": "通知文字为空，请先识别或输入"}
    if len(content) > 2000:
        return {"ok": False, "error": "通知文字超过 2000 字，请精简后再试"}

    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        return {"ok": False, "error": "未配置 DASHSCOPE_API_KEY，请检查项目根目录的 .env"}

    base_url = os.getenv("DASHSCOPE_BASE_URL") or _DEFAULT_BASE_URL
    model = os.getenv("LLM_MODEL") or _DEFAULT_MODEL
    messages = [
        {"role": "system", "content": _NOTICE_SYSTEM_PROMPT},
        {"role": "user", "content": f"把下面通知讲成粤语口语播报：\n{content}"},
    ]

    try:
        client = OpenAI(api_key=api_key, base_url=base_url, timeout=_TIMEOUT_SECONDS)
        response = client.chat.completions.create(
            model=model,
            messages=messages,
            temperature=0.3,
            max_tokens=512,
        )
        result = (response.choices[0].message.content or "").strip().strip("“”\"'")
        if not result:
            return {"ok": False, "error": "模型没有生成播报内容，请稍后重试"}
        return {"ok": True, "text": result}
    except APITimeoutError:
        return {"ok": False, "error": "生成粤语播报超时，请稍后重试"}
    except APIConnectionError:
        return {"ok": False, "error": "网络连接失败，无法访问模型服务"}
    except AuthenticationError:
        return {"ok": False, "error": "API 鉴权失败，请检查 DASHSCOPE_API_KEY 是否正确"}
    except RateLimitError:
        return {"ok": False, "error": "请求过于频繁或额度不足，请稍后重试"}
    except APIStatusError as exc:
        return {"ok": False, "error": f"模型服务返回异常（HTTP {exc.status_code}）"}
    except Exception as exc:  # 兜底
        return {"ok": False, "error": f"生成粤语播报失败：{type(exc).__name__}"}


_STYLE_SYSTEM_PROMPT = """你是粤语母语者，为社交场景一次生成两种自然粤语表达。
规则：
1. friend 用于朋友聊天，自然、随和、口语化；formal 用于礼貌正式场合，自然、客气、得体。
2. 两版都必须严格保留原文的人物、时间、数字、地点、否定关系和完整意思，不得添加、猜测或删减原句没有的事实。
3. 使用自然的简体粤语字；friend 不随意添加称呼或客套话，formal 可按语境使用「请、唔该、麻烦你」等礼貌表达，但不得增加新事项。
4. 每版同时给出香港语言学学会粤拼（Jyutping）：使用小写字母，每个音节必须带 1-6 声调数字，音节之间用空格分隔，并与粤语文字逐字对应；标点保留在粤拼中。
5. 只输出一个合法 JSON 对象，不要 Markdown、代码围栏、解释或额外字段，格式如下：
{"friend":{"text":"朋友版粤语","jyutping":"朋友版粤拼"},"formal":{"text":"正式版粤语","jyutping":"正式版粤拼"}}
"""


def _extract_style_json(result: str) -> dict | None:
    """从纯 JSON、代码围栏或少量附加文字中提取双风格 JSON 对象。"""
    decoder = json.JSONDecoder()
    for start, char in enumerate(result):
        if char != "{":
            continue
        try:
            payload, _ = decoder.raw_decode(result[start:])
        except json.JSONDecodeError:
            continue
        if isinstance(payload, dict) and all(key in payload for key in ("friend", "formal")):
            return payload
    return None


def cantonese_social_styles(text: str) -> dict:
    """一次调用模型生成朋友聊天与礼貌正式两种粤语及粤拼。"""
    if not isinstance(text, str):
        return {"ok": False, "error": "待转换文本必须是字符串"}
    content = text.strip()
    if not content:
        return {"ok": False, "error": "待转换文本为空"}

    api_key = os.getenv("DASHSCOPE_API_KEY")
    if not api_key:
        return {"ok": False, "error": "未配置 DASHSCOPE_API_KEY，请检查项目根目录的 .env"}

    base_url = os.getenv("DASHSCOPE_BASE_URL") or _DEFAULT_BASE_URL
    model = os.getenv("LLM_MODEL") or _DEFAULT_MODEL
    messages = [
        {"role": "system", "content": _STYLE_SYSTEM_PROMPT},
        {"role": "user", "content": f"把下面的原文分别改写成 friend 和 formal 两种粤语：\n{content}"},
    ]

    try:
        client = OpenAI(api_key=api_key, base_url=base_url, timeout=_TIMEOUT_SECONDS)
        response = client.chat.completions.create(
            model=model,
            messages=messages,
            temperature=0.2,
            max_tokens=max(1024, min(len(content) * 12, 8192)),
            response_format={"type": "json_object"},
        )
        result = (response.choices[0].message.content or "").strip()
        payload = _extract_style_json(result)
        if payload is None:
            return {"ok": False, "error": "模型未返回有效的双风格 JSON，请稍后重试"}

        styles = {}
        for style in ("friend", "formal"):
            item = payload.get(style)
            if not isinstance(item, dict):
                return {"ok": False, "error": f"模型返回缺少有效的 {style} 内容"}
            spoken = item.get("text")
            jyutping = item.get("jyutping")
            if not isinstance(spoken, str) or not spoken.strip():
                return {"ok": False, "error": f"模型返回的 {style} 粤语文字为空"}
            if not isinstance(jyutping, str) or not jyutping.strip():
                return {"ok": False, "error": f"模型返回的 {style} 粤拼为空"}
            styles[style] = {"text": spoken.strip(), "jyutping": jyutping.strip()}

        return {"ok": True, **styles}
    except APITimeoutError:
        return {"ok": False, "error": "生成粤语双风格文本超时，请稍后重试"}
    except APIConnectionError:
        return {"ok": False, "error": "网络连接失败，无法访问模型服务"}
    except AuthenticationError:
        return {"ok": False, "error": "API 鉴权失败，请检查 DASHSCOPE_API_KEY 是否正确"}
    except RateLimitError:
        return {"ok": False, "error": "请求过于频繁或额度不足，请稍后重试"}
    except APIStatusError as exc:
        return {"ok": False, "error": f"模型服务返回异常（HTTP {exc.status_code}）"}
    except Exception as exc:  # 兜底，避免异常泄漏到调用方
        return {"ok": False, "error": f"生成粤语双风格文本失败：{type(exc).__name__}"}


_CHAT_SYSTEM_PROMPT = (
    "你是「乡音无界」的方言文化助手。"
    "请用简洁、友好的中文回答，帮助用户了解各地方言、解释方言表达或进行普通话与方言之间的转换。"
)


def chat(messages: List[Dict[str, Any]], temperature: float = 0.7) -> str:
    """传入对话消息列表，返回模型回复文本。"""
    completion = get_client().chat.completions.create(
        model=os.getenv("LLM_MODEL", _DEFAULT_MODEL),
        messages=[{"role": "system", "content": _CHAT_SYSTEM_PROMPT}, *messages],
        temperature=temperature,
    )
    return (completion.choices[0].message.content or "").strip()
