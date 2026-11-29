"""quick_cards 的单元测试。

只使用临时目录里的临时清单和临时素材，不读写项目 data/ 目录，不调用任何模型或网络。
运行方式（任意启动目录均可）：
    python services/test_quick_cards.py
    python -m pytest services/test_quick_cards.py
"""

import json
import os
import socket
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

_PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(_PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(_PROJECT_ROOT))

from services import quick_cards  # noqa: E402

_AUDIO_BYTES = b"RIFF....WAVEfake-test-audio"


_MISSING = object()


def _variant(text, audio):
    item = {"text": text}
    if audio is not _MISSING:
        item["audio"] = audio
    return item


def _card(card_id, category, sort_order, yue=None, zh=None):
    variants = {}
    if yue is not None:
        variants["yue"] = yue
    if zh is not None:
        variants["zh"] = zh
    return {
        "id": card_id,
        "category": category,
        "title": f"标题{card_id}",
        "sort_order": sort_order,
        "variants": variants,
    }


class QuickCardsTestCase(unittest.TestCase):
    """每个用例使用独立的临时清单和临时录音目录。"""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        self.audio_dir = self.root / "audio"
        self.audio_dir.mkdir()
        self.manifest = self.root / "cards.json"
        self.write_manifest(self.default_cards())
        for name, value in (("_AUDIO_DIR", self.audio_dir), ("_CARDS_PATH", self.manifest)):
            patcher = mock.patch.object(quick_cards, name, value)
            patcher.start()
            self.addCleanup(patcher.stop)

    def default_cards(self):
        return [
            _card("b_02", "shopping", 20,
                  yue=_variant("呢个几多钱？", "b_02_yue.wav"),
                  zh=_variant("这个多少钱？", "b_02_zh.wav")),
            _card("a_01", "greeting", 10,
                  yue=_variant("你好，早晨！", "a_01_yue.wav"),
                  zh=_variant("你好，早上好！", "a_01_zh.wav")),
            _card("c_03", "greeting", 30,
                  yue=_variant("唔该晒！", "c_03_yue.wav")),
            _card("d_04", "medical", 40,
                  yue=_variant("我头晕。", _MISSING),
                  zh=_variant("我头晕。", "")),
        ]

    def write_manifest(self, cards, categories=None):
        if categories is None:
            categories = [
                {"id": "greeting", "title": "问候", "sort_order": 10},
                {"id": "shopping", "title": "购物", "sort_order": 20},
                {"id": "medical", "title": "就医", "sort_order": 30},
                {"id": "empty_cat", "title": "空分类", "sort_order": 40},
            ]
        data = {"version": 1, "categories": categories, "cards": cards}
        self.manifest.write_text(json.dumps(data, ensure_ascii=False), encoding="utf-8")

    def put_audio(self, name, data=_AUDIO_BYTES):
        path = self.audio_dir / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(data)
        return path

    def files_in_audio_dir(self):
        return sorted(str(p.relative_to(self.audio_dir)) for p in self.audio_dir.rglob("*"))

    def card_map(self, result):
        return {item["id"]: item for item in result["cards"]}


class ListCardsTests(QuickCardsTestCase):
    def test_sorted_by_sort_order_and_fields(self):
        result = quick_cards.list_cards("yue")
        self.assertTrue(result["ok"])
        self.assertEqual(result["language"], "yue")
        self.assertIsNone(result["category"])
        self.assertEqual([c["id"] for c in result["cards"]], ["a_01", "b_02", "c_03", "d_04"])
        first = result["cards"][0]
        for key in ("id", "category", "category_title", "title", "sort_order",
                    "language", "text", "available", "reason"):
            self.assertIn(key, first)
        self.assertEqual(first["category_title"], "问候")
        self.assertEqual(first["text"], "你好，早晨！")

    def test_categories_only_include_used_ones_in_order(self):
        result = quick_cards.list_cards("yue")
        self.assertEqual([c["id"] for c in result["categories"]],
                         ["greeting", "shopping", "medical"])

    def test_category_filter(self):
        result = quick_cards.list_cards("yue", "greeting")
        self.assertTrue(result["ok"])
        self.assertEqual(result["category"], "greeting")
        self.assertEqual([c["id"] for c in result["cards"]], ["a_01", "c_03"])

    def test_category_none_or_blank_means_no_filter(self):
        for value in (None, "", "   "):
            result = quick_cards.list_cards("zh", value)
            self.assertTrue(result["ok"])
            self.assertIsNone(result["category"])
            self.assertEqual(len(result["cards"]), 3)

    def test_known_category_without_cards_returns_empty_list(self):
        result = quick_cards.list_cards("yue", "empty_cat")
        self.assertTrue(result["ok"])
        self.assertEqual(result["cards"], [])

    def test_unknown_or_non_string_category(self):
        for value in ("nope", 123, ["greeting"]):
            result = quick_cards.list_cards("yue", value)
            self.assertFalse(result["ok"])
            self.assertEqual(result["code"], "unknown_category")

    def test_card_without_that_language_is_skipped(self):
        yue_ids = [c["id"] for c in quick_cards.list_cards("yue")["cards"]]
        zh_ids = [c["id"] for c in quick_cards.list_cards("zh")["cards"]]
        self.assertIn("c_03", yue_ids)
        self.assertNotIn("c_03", zh_ids)

    def test_yue_and_zh_use_their_own_text(self):
        yue = self.card_map(quick_cards.list_cards("yue"))
        zh = self.card_map(quick_cards.list_cards("zh"))
        self.assertEqual(yue["a_01"]["text"], "你好，早晨！")
        self.assertEqual(zh["a_01"]["text"], "你好，早上好！")
        self.assertNotEqual(yue["b_02"]["text"], zh["b_02"]["text"])
        self.assertEqual(yue["a_01"]["language"], "yue")
        self.assertEqual(zh["a_01"]["language"], "zh")

    def test_language_aliases_and_spacing(self):
        for value in ("yue", "YUE", " 粤语 ", "cantonese", "zh-yue", "广东话"):
            result = quick_cards.list_cards(value)
            self.assertTrue(result["ok"], value)
            self.assertEqual(result["language"], "yue")
        for value in ("zh", "ZH-CN", "普通话", " Mandarin ", "cmn", "国语"):
            result = quick_cards.list_cards(value)
            self.assertTrue(result["ok"], value)
            self.assertEqual(result["language"], "zh")

    def test_unsupported_language(self):
        for value in ("en", "", None, 5, "日语"):
            result = quick_cards.list_cards(value)
            self.assertFalse(result["ok"])
            self.assertEqual(result["code"], "unsupported_language")

class GetCardAudioTests(QuickCardsTestCase):
    def test_success_returns_path_inside_audio_dir(self):
        expected = self.put_audio("a_01_yue.wav")
        result = quick_cards.get_card_audio("a_01", "yue")
        self.assertTrue(result["ok"])
        self.assertEqual(result["card_id"], "a_01")
        self.assertEqual(result["language"], "yue")
        self.assertEqual(result["text"], "你好，早晨！")
        self.assertEqual(result["extension"], ".wav")
        self.assertEqual(result["mime_type"], "audio/wav")
        self.assertTrue(Path(result["audio_path"]).is_absolute())
        self.assertEqual(Path(result["audio_path"]), expected.resolve())

    def test_yue_and_zh_select_different_files(self):
        self.put_audio("a_01_yue.wav")
        self.put_audio("a_01_zh.wav")
        yue = quick_cards.get_card_audio("a_01", "yue")
        zh = quick_cards.get_card_audio("a_01", "zh")
        self.assertEqual(Path(yue["audio_path"]).name, "a_01_yue.wav")
        self.assertEqual(Path(zh["audio_path"]).name, "a_01_zh.wav")
        self.assertNotEqual(yue["text"], zh["text"])

    def test_language_aliases(self):
        self.put_audio("a_01_yue.wav")
        self.put_audio("a_01_zh.wav")
        self.assertEqual(quick_cards.get_card_audio("a_01", "粤语")["language"], "yue")
        self.assertEqual(quick_cards.get_card_audio("a_01", " Cantonese ")["language"], "yue")
        self.assertEqual(quick_cards.get_card_audio("a_01", "普通话")["language"], "zh")
        self.assertEqual(quick_cards.get_card_audio("a_01", "zh-CN")["language"], "zh")

    def test_unsupported_language(self):
        for value in ("en", "", None, 5, "日语"):
            result = quick_cards.get_card_audio("a_01", value)
            self.assertFalse(result["ok"])
            self.assertEqual(result["code"], "unsupported_language")

    def test_unknown_card(self):
        for value in ("zzz", "", "   ", None, 7):
            result = quick_cards.get_card_audio(value, "yue")
            self.assertFalse(result["ok"])
            self.assertEqual(result["code"], "unknown_card", value)

    def test_card_id_is_stripped(self):
        self.put_audio("a_01_yue.wav")
        self.assertTrue(quick_cards.get_card_audio("  a_01 ", "yue")["ok"])

    def test_language_missing_on_card_is_not_configured(self):
        result = quick_cards.get_card_audio("c_03", "zh")
        self.assertFalse(result["ok"])
        self.assertEqual(result["code"], "audio_not_configured")

    def test_audio_not_configured(self):
        for lang in ("yue", "zh"):
            result = quick_cards.get_card_audio("d_04", lang)
            self.assertFalse(result["ok"])
            self.assertEqual(result["code"], "audio_not_configured", lang)


class AudioFileStateTests(QuickCardsTestCase):
    def test_audio_missing(self):
        result = quick_cards.get_card_audio("a_01", "yue")
        self.assertFalse(result["ok"])
        self.assertEqual(result["code"], "audio_missing")

    def test_audio_empty(self):
        self.put_audio("a_01_yue.wav", b"")
        result = quick_cards.get_card_audio("a_01", "yue")
        self.assertFalse(result["ok"])
        self.assertEqual(result["code"], "audio_empty")

    def test_directory_instead_of_file_is_missing(self):
        (self.audio_dir / "a_01_yue.wav").mkdir()
        result = quick_cards.get_card_audio("a_01", "yue")
        self.assertFalse(result["ok"])
        self.assertEqual(result["code"], "audio_missing")

    def test_list_available_follows_files(self):
        self.put_audio("a_01_yue.wav")
        self.put_audio("b_02_yue.wav", b"")
        cards = self.card_map(quick_cards.list_cards("yue"))
        self.assertTrue(cards["a_01"]["available"])
        self.assertIsNone(cards["a_01"]["reason"])
        self.assertFalse(cards["b_02"]["available"])
        self.assertEqual(cards["b_02"]["reason"], "audio_empty")
        self.assertFalse(cards["c_03"]["available"])
        self.assertEqual(cards["c_03"]["reason"], "audio_missing")
        self.assertFalse(cards["d_04"]["available"])
        self.assertEqual(cards["d_04"]["reason"], "audio_not_configured")

    def test_list_reflects_files_added_later(self):
        before = self.card_map(quick_cards.list_cards("zh"))
        self.assertFalse(before["a_01"]["available"])
        self.put_audio("a_01_zh.wav")
        after = self.card_map(quick_cards.list_cards("zh"))
        self.assertTrue(after["a_01"]["available"])
        self.assertFalse(after["b_02"]["available"])

    def test_availability_is_per_language(self):
        self.put_audio("a_01_yue.wav")
        self.assertTrue(self.card_map(quick_cards.list_cards("yue"))["a_01"]["available"])
        self.assertFalse(self.card_map(quick_cards.list_cards("zh"))["a_01"]["available"])

    def test_list_does_not_expose_local_paths(self):
        self.put_audio("a_01_yue.wav")
        text = json.dumps(quick_cards.list_cards("yue"), ensure_ascii=False)
        self.assertNotIn(str(self.audio_dir), text)
        self.assertNotIn("a_01_yue.wav", text)

class PathSafetyTests(QuickCardsTestCase):
    def use_audio_value(self, value):
        self.write_manifest([_card("x_01", "greeting", 10, yue=_variant("测试", value))])

    def test_rejects_unsafe_paths(self):
        # 目录外的同名文件放在临时根目录下，若被错误放行就会被读到
        (self.root / "outside.wav").write_bytes(_AUDIO_BYTES)
        self.put_audio("a.txt")
        self.put_audio("a.exe")
        unsafe = [
            "../outside.wav",
            "..\\outside.wav",
            "sub/../outside.wav",
            "sub/..\\outside.wav",
            "sub/../../outside.wav",
            str(self.root / "outside.wav"),
            "C:\\outside.wav",
            "C:/outside.wav",
            "C:outside.wav",
            "/outside.wav",
            "\\outside.wav",
            "\\\\server\\share\\outside.wav",
            "a\x00.wav",
            "a.txt",
            "a.exe",
            "noext",
        ]
        for value in unsafe:
            self.use_audio_value(value)
            result = quick_cards.get_card_audio("x_01", "yue")
            self.assertFalse(result["ok"], repr(value))
            self.assertEqual(result["code"], "invalid_path", repr(value))
            item = quick_cards.list_cards("yue")["cards"][0]
            self.assertFalse(item["available"], repr(value))
            self.assertEqual(item["reason"], "invalid_path", repr(value))

    def test_blank_or_non_string_audio_is_not_configured(self):
        for value in ("", "   ", None, 123, ["x.wav"], {"a": 1}):
            self.use_audio_value(value)
            result = quick_cards.get_card_audio("x_01", "yue")
            self.assertEqual(result["code"], "audio_not_configured", repr(value))

    def test_subdirectory_inside_audio_dir_is_allowed(self):
        expected = self.put_audio("sub/x.wav")
        self.use_audio_value("sub/x.wav")
        result = quick_cards.get_card_audio("x_01", "yue")
        self.assertTrue(result["ok"])
        self.assertEqual(Path(result["audio_path"]), expected.resolve())

    def test_extension_is_case_insensitive(self):
        self.put_audio("x_01_yue.WAV")
        self.use_audio_value("x_01_yue.WAV")
        result = quick_cards.get_card_audio("x_01", "yue")
        self.assertTrue(result["ok"])
        self.assertEqual(result["extension"], ".wav")
        self.assertEqual(result["mime_type"], "audio/wav")

    def test_symlink_escaping_audio_dir_is_rejected(self):
        outside_dir = self.root / "outside_dir"
        outside_dir.mkdir()
        (outside_dir / "x.wav").write_bytes(_AUDIO_BYTES)
        try:
            os.symlink(outside_dir, self.audio_dir / "link", target_is_directory=True)
            os.symlink(outside_dir / "x.wav", self.audio_dir / "evil.wav")
        except (OSError, NotImplementedError, AttributeError):
            self.skipTest("当前环境不允许创建符号链接")
        for value in ("link/x.wav", "evil.wav"):
            self.use_audio_value(value)
            result = quick_cards.get_card_audio("x_01", "yue")
            self.assertEqual(result["code"], "invalid_path", value)

class ManifestInvalidTests(QuickCardsTestCase):
    """清单损坏时两个接口都应返回 manifest_invalid，而不是抛异常。"""

    def assert_manifest_invalid(self):
        listed = quick_cards.list_cards("yue")
        self.assertFalse(listed["ok"])
        self.assertEqual(listed["code"], "manifest_invalid")
        audio = quick_cards.get_card_audio("a_01", "yue")
        self.assertFalse(audio["ok"])
        self.assertEqual(audio["code"], "manifest_invalid")

    def test_broken_json(self):
        self.manifest.write_text("{not json", encoding="utf-8")
        self.assert_manifest_invalid()

    def test_manifest_file_missing(self):
        self.manifest.unlink()
        self.assert_manifest_invalid()

    def test_top_level_not_object(self):
        self.manifest.write_text("[]", encoding="utf-8")
        self.assert_manifest_invalid()

    def test_cards_missing_or_not_a_list(self):
        for data in ({"version": 1}, {"cards": {}}, {"cards": "x"}):
            self.manifest.write_text(json.dumps(data), encoding="utf-8")
            self.assert_manifest_invalid()

    def test_duplicate_ids(self):
        cards = self.default_cards()
        cards.append(_card("a_01", "greeting", 99, yue=_variant("重复", "dup.wav")))
        self.write_manifest(cards)
        self.assert_manifest_invalid()

    def test_card_without_id(self):
        for bad in ({"category": "greeting"}, {"id": ""}, {"id": 5}, "text"):
            self.write_manifest(self.default_cards() + [bad])
            self.assert_manifest_invalid()

    def test_unsupported_language_is_reported_before_manifest_error(self):
        self.manifest.write_text("{not json", encoding="utf-8")
        self.assertEqual(quick_cards.list_cards("en")["code"], "unsupported_language")
        self.assertEqual(quick_cards.get_card_audio("a_01", "en")["code"], "unsupported_language")


class NoSideEffectsTests(QuickCardsTestCase):
    """缺录音时只报错：不创建文件、不联网、不触发 TTS。"""

    def snapshot(self):
        return sorted(str(p.relative_to(self.root)) for p in self.root.rglob("*"))

    def exercise_all(self):
        for lang in ("yue", "zh"):
            quick_cards.list_cards(lang)
            quick_cards.list_cards(lang, "greeting")
            for card_id in ("a_01", "b_02", "c_03", "d_04", "unknown"):
                quick_cards.get_card_audio(card_id, lang)

    def test_missing_recordings_do_not_create_any_file(self):
        before = self.snapshot()
        self.exercise_all()
        self.assertEqual(self.files_in_audio_dir(), [])
        self.assertEqual(self.snapshot(), before)

    def test_existing_audio_is_not_modified(self):
        path = self.put_audio("a_01_yue.wav")
        before = (path.read_bytes(), path.stat().st_mtime_ns, self.snapshot())
        self.exercise_all()
        after = (path.read_bytes(), path.stat().st_mtime_ns, self.snapshot())
        self.assertEqual(before, after)

    def test_empty_audio_is_not_replaced(self):
        path = self.put_audio("a_01_yue.wav", b"")
        self.exercise_all()
        self.assertEqual(path.stat().st_size, 0)
        self.assertEqual(quick_cards.get_card_audio("a_01", "yue")["code"], "audio_empty")

    def test_no_network_access(self):
        with mock.patch.object(socket, "socket", side_effect=AssertionError("不应联网")) as sock:
            self.exercise_all()
        sock.assert_not_called()

    def test_no_subprocess_started(self):
        with mock.patch.object(subprocess, "Popen", side_effect=AssertionError("不应启动进程")) as popen:
            self.exercise_all()
        popen.assert_not_called()

    def test_module_has_no_tts_hook(self):
        for name in ("synthesize", "tts", "requests", "transcribe", "translate"):
            self.assertFalse(hasattr(quick_cards, name), name)

    def test_missing_recording_error_not_ok(self):
        result = quick_cards.get_card_audio("a_01", "yue")
        self.assertFalse(result["ok"])
        self.assertNotIn("audio_path", result)


# 模块导入时取值，早于任何用例里的 patch
_REAL_AUDIO_DIR = quick_cards._AUDIO_DIR
_REAL_CARDS_PATH = quick_cards._CARDS_PATH
# 运行前是否已存在，用于判断测试本身有没有创建目录
_AUDIO_DIR_EXISTED_AT_IMPORT = _REAL_AUDIO_DIR.exists()


class RealManifestTests(unittest.TestCase):
    """检查随项目提交的 quick_cards.json，不依赖真实录音是否存在。"""

    @classmethod
    def setUpClass(cls):
        with open(_REAL_CARDS_PATH, "r", encoding="utf-8") as file:
            cls.data = json.load(file)
        cls.cards = cls.data["cards"]

    def test_ids_unique_and_sort_order_ascending(self):
        ids = [c["id"] for c in self.cards]
        self.assertEqual(len(ids), len(set(ids)))
        orders = [c["sort_order"] for c in self.cards]
        self.assertEqual(orders, sorted(orders))
        self.assertEqual(len(orders), len(set(orders)))

    def test_every_card_has_distinct_yue_and_zh_text(self):
        for card in self.cards:
            yue = card["variants"]["yue"]["text"].strip()
            zh = card["variants"]["zh"]["text"].strip()
            self.assertTrue(yue and zh, card["id"])
            self.assertNotEqual(yue, zh, card["id"])

    def test_audio_names_follow_convention(self):
        for card in self.cards:
            for lang in ("yue", "zh"):
                self.assertEqual(card["variants"][lang]["audio"], f"{card['id']}_{lang}.wav")

    def test_categories_are_declared(self):
        declared = {c["id"] for c in self.data["categories"]}
        for card in self.cards:
            self.assertIn(card["category"], declared, card["id"])

    def test_all_unavailable_when_audio_dir_is_empty(self):
        with tempfile.TemporaryDirectory() as tmp:
            with mock.patch.object(quick_cards, "_AUDIO_DIR", Path(tmp)):
                for lang in ("yue", "zh"):
                    result = quick_cards.list_cards(lang)
                    self.assertTrue(result["ok"])
                    self.assertEqual(len(result["cards"]), len(self.cards))
                    for item in result["cards"]:
                        self.assertFalse(item["available"], item["id"])
                        self.assertEqual(item["reason"], "audio_missing")
                    audio = quick_cards.get_card_audio(self.cards[0]["id"], lang)
                    self.assertEqual(audio["code"], "audio_missing")
            self.assertEqual(list(Path(tmp).iterdir()), [])


class DirectoryLayoutTests(unittest.TestCase):
    """固定录音目录与 data/tts 分开，且路径由项目位置推导。"""

    def test_audio_dir_is_separate_from_tts_dir(self):
        tts_dir = _PROJECT_ROOT / "data" / "tts"
        audio_dir = _REAL_AUDIO_DIR.resolve()
        self.assertEqual(audio_dir, _PROJECT_ROOT / "data" / "quick_cards" / "audio")
        self.assertNotEqual(audio_dir, tts_dir)
        self.assertNotIn(tts_dir, audio_dir.parents)
        self.assertNotIn(audio_dir, tts_dir.parents)

    def test_paths_are_absolute_and_anchored_to_project(self):
        self.assertTrue(_REAL_AUDIO_DIR.is_absolute())
        self.assertTrue(_REAL_CARDS_PATH.is_absolute())
        self.assertEqual(_REAL_CARDS_PATH.parent, _PROJECT_ROOT / "services")

    def test_tests_do_not_create_audio_dir(self):
        # 用例都使用临时目录；运行前不存在的真实目录，运行后也不应被创建
        if not _AUDIO_DIR_EXISTED_AT_IMPORT:
            self.assertFalse(_REAL_AUDIO_DIR.exists())


class FreshInterpreterTests(unittest.TestCase):
    """新解释器只导入 quick_cards，不应带入 ASR、LLM、TTS 或网络库。"""

    def test_import_does_not_load_model_modules(self):
        code = (
            "import sys, json; sys.path.insert(0, sys.argv[1]);"
            "import services.quick_cards;"
            "banned = ['services.tts', 'services.asr', 'services.llm', 'requests'];"
            "print(json.dumps([m for m in banned if m in sys.modules]))"
        )
        out = subprocess.run(
            [sys.executable, "-c", code, str(_PROJECT_ROOT)],
            capture_output=True, text=True, cwd=tempfile.gettempdir(), timeout=60,
        )
        self.assertEqual(out.returncode, 0, out.stderr)
        self.assertEqual(json.loads(out.stdout.strip().splitlines()[-1]), [])


if __name__ == "__main__":
    unittest.main()
