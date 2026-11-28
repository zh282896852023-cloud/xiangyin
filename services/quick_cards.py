"""乡音无界（XiangYin）—— 便民快捷卡片服务。

卡片使用提前录制好的固定音频。点击播放时只做清单查询和本地文件校验，
不调用 ASR、LLM、TTS 等任何模型；录音缺失时只标记不可用，不会自动合成。

- 卡片清单：services/quick_cards.json
- 固定录音目录：项目根/data/quick_cards/audio/
  与 TTS 临时产物 data/tts/ 分开，清理合成文件时不会误删固定录音。
"""

import json
from pathlib import Path, PureWindowsPath

# 路径一律以本文件位置推导，不受终端启动目录影响
_CARDS_PATH = Path(__file__).resolve().parent / "quick_cards.json"
_AUDIO_DIR = Path(__file__).resolve().parents[1] / "data" / "quick_cards" / "audio"

# 允许的音频扩展名 -> MIME 类型
_AUDIO_MIME_TYPES = {
    ".wav": "audio/wav",
    ".mp3": "audio/mpeg",
    ".m4a": "audio/mp4",
    ".aac": "audio/aac",
    ".flac": "audio/flac",
    ".ogg": "audio/ogg",
}

# 语言别名 -> 规范语言码（yue / zh），与项目其他服务的别名保持一致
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


def _normalize_language(language) -> str | None:
    """把语言标识统一成 yue 或 zh，无法识别时返回 None。"""
    if not isinstance(language, str):
        return None
    return _LANG_ALIASES.get(language.strip().lower())


def _fail(code: str, message: str) -> dict:
    return {"ok": False, "code": code, "error": message}


def _sort_value(card: dict) -> float:
    value = card.get("sort_order")
    if isinstance(value, (int, float)) and not isinstance(value, bool):
        return value
    return float("inf")


def _load_manifest() -> tuple[list[dict], dict[str, dict]]:
    """读取并校验卡片清单，返回（按 sort_order 排序的卡片列表, 分类表）。

    清单无法读取、结构不对或编号重复时抛出 ValueError。
    """
    try:
        with open(_CARDS_PATH, "r", encoding="utf-8") as file:
            data = json.load(file)
    except (OSError, ValueError) as exc:
        raise ValueError("卡片清单无法读取或不是合法 JSON") from exc

    if not isinstance(data, dict) or not isinstance(data.get("cards"), list):
        raise ValueError("卡片清单缺少 cards 列表")

    categories: dict[str, dict] = {}
    for item in data.get("categories") or []:
        if isinstance(item, dict) and isinstance(item.get("id"), str):
            categories[item["id"]] = item

    cards: list[dict] = []
    seen: set[str] = set()
    for card in data["cards"]:
        card_id = card.get("id") if isinstance(card, dict) else None
        if not isinstance(card_id, str) or not card_id.strip():
            raise ValueError("卡片清单中存在缺少 id 的卡片")
        if card_id in seen:
            raise ValueError(f"卡片编号重复：{card_id}")
        seen.add(card_id)
        cards.append(card)

    cards.sort(key=lambda item: (_sort_value(item), item["id"]))
    return cards, categories


def _non_empty_str(value) -> bool:
    return isinstance(value, str) and value.strip() != ""


def _get_variant(card: dict, lang: str) -> dict | None:
    variants = card.get("variants")
    if not isinstance(variants, dict):
        return None
    variant = variants.get(lang)
    return variant if isinstance(variant, dict) else None


def _resolve_audio(relative: str) -> Path | None:
    """把清单里的相对文件名解析为固定录音目录内的绝对路径。

    拒绝盘符、绝对路径、含 .. 的路径、不在白名单内的扩展名，
    以及经符号链接跳出固定目录的路径。不合法时返回 None。
    """
    if "\x00" in relative:
        return None
    parsed = PureWindowsPath(relative)
    if parsed.drive or parsed.root or ".." in parsed.parts:
        return None
    base = _AUDIO_DIR.resolve()
    target = (base / relative).resolve()
    try:
        target.relative_to(base)
    except ValueError:
        return None
    if target.suffix.lower() not in _AUDIO_MIME_TYPES:
        return None
    return target


def _check_audio(card: dict, lang: str) -> dict:
    """检查卡片某语言的固定录音，成功返回 {"ok": True, "path": Path}，否则返回错误结果。

    依次检查：录音是否配置 -> 路径是否合法 -> 文件是否存在 -> 文件是否为空。
    只检查已有文件，不生成、不补写任何音频。
    """
    variant = _get_variant(card, lang)
    relative = variant.get("audio") if variant else None
    if not _non_empty_str(relative):
        return _fail("audio_not_configured", f"卡片 {card['id']} 未配置 {lang} 录音")

    path = _resolve_audio(relative)
    if path is None:
        return _fail("invalid_path", f"卡片 {card['id']} 的 {lang} 录音路径不合法")

    try:
        if not path.is_file():
            return _fail("audio_missing", f"卡片 {card['id']} 的 {lang} 录音文件不存在")
        size = path.stat().st_size
    except OSError:
        return _fail("audio_missing", f"卡片 {card['id']} 的 {lang} 录音文件不存在")
    if size == 0:
        return _fail("audio_empty", f"卡片 {card['id']} 的 {lang} 录音文件为空")
    return {"ok": True, "path": path}


def list_cards(language, category=None) -> dict:
    """列出指定语言的快捷卡片，按 sort_order 排序。

    参数:
        language: yue / zh，或项目已有别名（cantonese、粤语、mandarin、普通话 等）。
        category: 分类编号，传 None 或空字符串表示不筛选。

    返回:
        成功: {'ok': True, 'language': 'yue', 'category': None,
               'categories': [{'id', 'title'}], 'cards': [{
                   'id', 'category', 'category_title', 'title', 'sort_order',
                   'language', 'text', 'available', 'reason'}]}
        失败: {'ok': False, 'code': '...', 'error': '...'}

    available 为 True 才表示固定录音文件真实存在且非空；否则 reason 给出原因码
    （audio_not_configured / audio_missing / audio_empty / invalid_path）。
    该语言没有 variant 或没有文字的卡片不会出现在列表中。
    返回值不含本地文件路径，播放时请用 get_card_audio。
    """
    lang = _normalize_language(language)
    if lang is None:
        return _fail("unsupported_language", f"不支持的语言：{language}，可选 yue 或 zh")

    try:
        cards, categories = _load_manifest()
    except ValueError as exc:
        return _fail("manifest_invalid", str(exc))

    if category is not None and not isinstance(category, str):
        return _fail("unknown_category", "category 必须是字符串")
    wanted = category.strip() if isinstance(category, str) else ""
    if wanted:
        known = set(categories) | {
            c.get("category") for c in cards if isinstance(c.get("category"), str)
        }
        if wanted not in known:
            return _fail("unknown_category", f"未知分类：{wanted}")

    items = []
    used_categories: set[str] = set()
    for card in cards:
        card_category = card.get("category")
        if wanted and card_category != wanted:
            continue
        variant = _get_variant(card, lang)
        text = variant.get("text") if variant else None
        if not _non_empty_str(text):
            continue

        checked = _check_audio(card, lang)
        available = checked["ok"]
        category_info = categories.get(card_category) or {}
        items.append({
            "id": card["id"],
            "category": card_category,
            "category_title": category_info.get("title", card_category),
            "title": card.get("title", ""),
            "sort_order": card.get("sort_order"),
            "language": lang,
            "text": text,
            "available": available,
            "reason": None if available else checked["code"],
        })
        if isinstance(card_category, str):
            used_categories.add(card_category)

    category_list = [
        {"id": cid, "title": info.get("title", cid)}
        for cid, info in sorted(
            categories.items(), key=lambda pair: (_sort_value(pair[1]), pair[0])
        )
        if cid in used_categories
    ]
    return {
        "ok": True,
        "language": lang,
        "category": wanted or None,
        "categories": category_list,
        "cards": items,
    }


def get_card_audio(card_id, language) -> dict:
    """校验并返回卡片指定语言的固定录音本地路径，供 Flask 层映射为 audio_url。

    成功: {'ok': True, 'card_id', 'language', 'text', 'audio_path': '绝对路径',
           'extension': '.wav', 'mime_type': 'audio/wav'}
    失败: {'ok': False, 'code': '...', 'error': '...'}
        code 取值：unsupported_language / unknown_card / audio_not_configured /
        invalid_path / audio_missing / audio_empty / manifest_invalid

    只读取已有文件，录音缺失时直接报错，不会调用 TTS，也不会创建任何音频。
    """
    lang = _normalize_language(language)
    if lang is None:
        return _fail("unsupported_language", f"不支持的语言：{language}，可选 yue 或 zh")

    if not isinstance(card_id, str) or not card_id.strip():
        return _fail("unknown_card", "卡片编号必须是非空字符串")
    try:
        cards, _ = _load_manifest()
    except ValueError as exc:
        return _fail("manifest_invalid", str(exc))

    wanted = card_id.strip()
    card = next((item for item in cards if item["id"] == wanted), None)
    if card is None:
        return _fail("unknown_card", f"未知卡片：{wanted}")

    checked = _check_audio(card, lang)
    if not checked["ok"]:
        return checked

    path = checked["path"]
    variant = _get_variant(card, lang) or {}
    extension = path.suffix.lower()
    return {
        "ok": True,
        "card_id": card["id"],
        "language": lang,
        "text": variant.get("text", ""),
        "audio_path": str(path),
        "extension": extension,
        "mime_type": _AUDIO_MIME_TYPES[extension],
    }

