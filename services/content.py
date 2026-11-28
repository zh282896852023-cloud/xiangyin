"""通知 OCR、通俗粤语讲解和粤语社交表达。"""

import base64
import json
import os
from pathlib import Path

from dotenv import load_dotenv
from openai import APIConnectionError, APIStatusError, APITimeoutError, AuthenticationError, OpenAI, RateLimitError

load_dotenv(Path(__file__).resolve().parents[1] / ".env")
BASE_URL = os.getenv("DASHSCOPE_BASE_URL") or "https://dashscope.aliyuncs.com/compatible-mode/v1"


def _client():
    key = os.getenv("DASHSCOPE_API_KEY")
    if not key:
        raise RuntimeError("未配置 DASHSCOPE_API_KEY，请检查项目根目录的 .env")
    return OpenAI(api_key=key, base_url=BASE_URL, timeout=60)


def _call(messages, model=None, json_mode=False):
    kwargs = {
        "model": model or os.getenv("LLM_MODEL") or "qwen3.8-flash",
        "messages": messages,
        "temperature": 0.2,
        "max_tokens": 2000,
    }
    if json_mode:
        kwargs["response_format"] = {"type": "json_object"}
    try:
        response = _client().chat.completions.create(**kwargs)
        content = (response.choices[0].message.content or "").strip()
        if not content:
            raise RuntimeError("模型返回内容为空，请稍后重试")
        return content
    except APITimeoutError:
        raise RuntimeError("请求超时，请检查网络后重试") from None
    except APIConnectionError:
        raise RuntimeError("网络连接失败，无法访问模型服务") from None
    except AuthenticationError:
        raise RuntimeError("API 鉴权失败，请检查 DASHSCOPE_API_KEY") from None
    except RateLimitError:
        raise RuntimeError("请求过于频繁或额度不足，请稍后重试") from None
    except APIStatusError as exc:
        raise RuntimeError(f"模型服务返回异常（HTTP {exc.status_code}）") from None


def _json_object(content):
    text = content.strip()
    if text.startswith("```") and "\n" in text:
        text = text.split("\n", 1)[1].rstrip("`").strip()
    start, end = text.find("{"), text.rfind("}")
    if start < 0 or end <= start:
        raise RuntimeError("模型未返回可解析的 JSON")
    try:
        value = json.loads(text[start:end + 1])
    except ValueError:
        raise RuntimeError("模型返回的 JSON 格式不正确") from None
    if not isinstance(value, dict):
        raise RuntimeError("模型返回结构不正确")
    return value


def recognize_notice(data, mime):
    encoded = base64.b64encode(data).decode("ascii")
    safe_mime = mime if mime in {"image/jpeg", "image/png", "image/webp"} else "image/jpeg"
    content = _call([
        {"role": "system", "content": "你是通知图片文字识别器。逐字识别图片中的中文，只输出原文，不解释，不补充。"},
        {"role": "user", "content": [
            {"type": "text", "text": "请识别这张通知的全部文字，保留换行。"},
            {"type": "image_url", "image_url": {"url": f"data:{safe_mime};base64,{encoded}"}},
        ]},
    ], model=os.getenv("OCR_MODEL") or os.getenv("LLM_MODEL") or "qwen3.8-flash")
    return {"ok": True, "text": content}


def explain_notice(text):
    prompt = """根据通知原文生成通俗粤语讲解。只输出 JSON：{
"explanation_yue":"自然、易懂的粤语口语讲解",
"time":"原文时间，缺失写未说明","location":"原文地点，缺失写未说明",
"amount":"原文金额，缺失写未说明",
"notes":[{"text":"注意事项","evidence":"注意事项对应的原文连续片段"}]}
注意事项必须有原文依据，不得推测；没有注意事项返回空数组。不要包含 Markdown。"""
    content = _call([
        {"role": "system", "content": prompt},
        {"role": "user", "content": text},
    ], json_mode=True)
    data = _json_object(content)
    notes = []
    if isinstance(data.get("notes"), list):
        for note in data["notes"]:
            if not isinstance(note, dict):
                continue
            note_text = str(note.get("text") or "").strip()
            evidence = str(note.get("evidence") or "").strip()
            if note_text and evidence and evidence in text:
                notes.append({"text": note_text, "evidence": evidence})
    explanation = str(data.get("explanation_yue") or "").strip()
    if not explanation:
        raise RuntimeError("模型未生成粤语讲解")
    return {
        "ok": True,
        "explanation_yue": explanation,
        "time": str(data.get("time") or "未说明"),
        "location": str(data.get("location") or "未说明"),
        "amount": str(data.get("amount") or "未说明"),
        "notes": notes,
    }


def social_translate(text):
    prompt = """把用户输入的普通话转成两种自然粤语，并标注粤拼。只输出 JSON：
{"friend":{"yue":"朋友聊天口吻的粤语","jyutping":"带声调数字的粤拼"},
"polite":{"yue":"礼貌正式口吻的粤语","jyutping":"带声调数字的粤拼"}}
保留原意，不添加事实。粤拼逐字对应，声调使用数字1-6。不要 Markdown。"""
    content = _call([
        {"role": "system", "content": prompt},
        {"role": "user", "content": text},
    ], json_mode=True)
    data = _json_object(content)
    result = {}
    for kind in ("friend", "polite"):
        node = data.get(kind)
        if not isinstance(node, dict) or not str(node.get("yue") or "").strip() or not str(node.get("jyutping") or "").strip():
            raise RuntimeError(f"模型缺少{kind}表达或粤拼")
        result[kind] = {"yue": str(node["yue"]).strip(), "jyutping": str(node["jyutping"]).strip()}
    return {"ok": True, **result}
