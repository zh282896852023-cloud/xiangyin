"""text_revision 的 mock 测试：不调用真实模型，不联网，不写项目目录。"""

import sys
import tempfile
import unittest
from pathlib import Path
from unittest import mock

_PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(_PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(_PROJECT_ROOT))

from services import text_revision  # noqa: E402

_AUDIO_BYTES = b"RIFF....WAVEfake-test-audio"


class RevisionTestCase(unittest.TestCase):
    """每个用例使用独立的临时音频目录，并 mock 掉 LLM 与 TTS。"""

    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name).resolve()
        self.audio_dir = self.root / "audio"
        self.audio_dir.mkdir()
        self.old_audio = self.audio_dir / "old.wav"
        self.old_audio.write_bytes(b"OLD-AUDIO")

        patcher = mock.patch.object(text_revision.llm, "translate")
        self.translate = patcher.start()
        self.addCleanup(patcher.stop)

        patcher = mock.patch.object(text_revision.tts, "synthesize")
        self.synthesize = patcher.start()
        self.addCleanup(patcher.stop)

        self.translate.return_value = {"ok": True, "text": "默认译文"}
        self._audio_seq = 0
        self.synthesize.side_effect = self._fake_synthesize

    def _fake_synthesize(self, text, language):
        self._audio_seq += 1
        path = self.audio_dir / f"new_{self._audio_seq}.wav"
        path.write_bytes(_AUDIO_BYTES + str(self._audio_seq).encode())
        return {"ok": True, "audio_path": str(path)}

    def max_length(self):
        return text_revision._max_text_length()


class RegenerateFromSourceTests(RevisionTestCase):
    def test_success_calls_translate_once_then_tts_once(self):
        self.translate.return_value = {"ok": True, "text": "你食咗饭未？"}
        result = text_revision.regenerate_from_source("你吃饭了吗？", "zh", "yue")
        self.assertTrue(result["ok"])
        self.assertEqual(result["source_text"], "你吃饭了吗？")
        self.assertEqual(result["translated_text"], "你食咗饭未？")
        self.assertEqual(result["source_lang"], "zh")
        self.assertEqual(result["target_lang"], "yue")
        self.assertEqual(Path(result["audio_path"]).name, "new_1.wav")
        self.translate.assert_called_once_with("你吃饭了吗？", "zh", "yue")
        self.synthesize.assert_called_once_with("你食咗饭未？", "yue")

    def test_input_is_stripped(self):
        result = text_revision.regenerate_from_source("  你好  ", "yue", "zh")
        self.assertTrue(result["ok"])
        self.assertEqual(result["source_text"], "你好")
        self.translate.assert_called_once_with("你好", "yue", "zh")

    def test_aliases_are_normalized(self):
        result = text_revision.regenerate_from_source("你好", "粤语", "普通话")
        self.assertTrue(result["ok"])
        self.assertEqual(result["source_lang"], "yue")
        self.assertEqual(result["target_lang"], "zh")
        self.translate.assert_called_once_with("你好", "yue", "zh")
        self.synthesize.assert_called_once_with("默认译文", "zh")

    def test_success_result_fields(self):
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertEqual(
            set(result),
            {"ok", "source_text", "translated_text", "source_lang", "target_lang", "audio_path"},
        )

    def test_invalid_text_type(self):
        for value in (None, 123, ["x"], {"a": 1}):
            result = text_revision.regenerate_from_source(value, "yue", "zh")
            self.assertFalse(result["ok"])
            self.assertEqual(result["stage"], "input", repr(value))
            self.assertEqual(result["code"], "invalid_text", repr(value))
        self.translate.assert_not_called()
        self.synthesize.assert_not_called()

    def test_blank_text(self):
        for value in ("", "   ", "\n\t"):
            result = text_revision.regenerate_from_source(value, "yue", "zh")
            self.assertEqual(result["stage"], "input", repr(value))
            self.assertEqual(result["code"], "empty_text", repr(value))
        self.translate.assert_not_called()
        self.synthesize.assert_not_called()
    def test_too_long_text_is_rejected_without_truncation(self):
        long_text = "字" * (self.max_length() + 1)
        result = text_revision.regenerate_from_source(long_text, "yue", "zh")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "input")
        self.assertEqual(result["code"], "text_too_long")
        self.assertNotIn("source_text", result)
        self.translate.assert_not_called()
        self.synthesize.assert_not_called()

    def test_unsupported_language(self):
        for source, target in (("en", "zh"), ("yue", "en"), (None, "zh"), ("yue", 5)):
            result = text_revision.regenerate_from_source("你好", source, target)
            self.assertFalse(result["ok"], (source, target))
            self.assertEqual(result["stage"], "input")
            self.assertEqual(result["code"], "unsupported_language", (source, target))
        self.translate.assert_not_called()
        self.synthesize.assert_not_called()

    def test_same_language_is_rejected(self):
        for source, target in (("yue", "粤语"), ("zh", "普通话"), ("cantonese", "zh-yue")):
            result = text_revision.regenerate_from_source("你好", source, target)
            self.assertFalse(result["ok"], (source, target))
            self.assertEqual(result["stage"], "input")
            self.assertEqual(result["code"], "same_language", (source, target))
        self.translate.assert_not_called()
        self.synthesize.assert_not_called()

    def test_translate_failure_skips_tts(self):
        self.translate.return_value = {"ok": False, "error": "模型请求超时"}
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "translate")
        self.assertEqual(result["code"], "translate_failed")
        self.assertEqual(result["error"], "模型请求超时")
        self.assertEqual(result["source_text"], "你好")
        self.synthesize.assert_not_called()

    def test_translate_empty_result(self):
        self.translate.return_value = {"ok": True, "text": "   "}
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertEqual(result["stage"], "translate")
        self.assertEqual(result["code"], "empty_translation")
        self.synthesize.assert_not_called()

    def test_translate_non_dict_result(self):
        for value in (None, "ok", [], 123):
            self.translate.return_value = value
            result = text_revision.regenerate_from_source("你好", "yue", "zh")
            self.assertEqual(result["stage"], "translate", repr(value))
            self.assertEqual(result["code"], "translate_failed", repr(value))
        self.synthesize.assert_not_called()

    def test_translation_too_long_keeps_text_and_skips_tts(self):
        long_text = "译" * (self.max_length() + 1)
        self.translate.return_value = {"ok": True, "text": long_text}
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "translate")
        self.assertEqual(result["code"], "translation_too_long")
        self.assertEqual(result["translated_text"], long_text)
        self.synthesize.assert_not_called()
    def test_tts_failure_keeps_translation(self):
        self.synthesize.side_effect = None
        self.synthesize.return_value = {"ok": False, "error": "语音合成失败"}
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "tts")
        self.assertEqual(result["code"], "tts_failed")
        self.assertEqual(result["error"], "语音合成失败")
        self.assertEqual(result["translated_text"], "默认译文")
        self.assertEqual(result["source_text"], "你好")
        self.assertEqual(self.translate.call_count, 1)

    def test_tts_returns_missing_file(self):
        self.synthesize.side_effect = None
        self.synthesize.return_value = {
            "ok": True, "audio_path": str(self.audio_dir / "nope.wav"),
        }
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertEqual(result["stage"], "tts")
        self.assertEqual(result["code"], "audio_missing")
        self.assertEqual(result["translated_text"], "默认译文")

    def test_tts_returns_empty_file(self):
        empty = self.audio_dir / "empty.wav"
        empty.write_bytes(b"")
        self.synthesize.side_effect = None
        self.synthesize.return_value = {"ok": True, "audio_path": str(empty)}
        result = text_revision.regenerate_from_source("你好", "yue", "zh")
        self.assertEqual(result["stage"], "tts")
        self.assertEqual(result["code"], "audio_missing")
        self.assertEqual(result["translated_text"], "默认译文")

    def test_tts_returns_invalid_shape(self):
        for value in (None, {"ok": True}, {"ok": True, "audio_path": ""}, 123):
            self.synthesize.side_effect = None
            self.synthesize.return_value = value
            result = text_revision.regenerate_from_source("你好", "yue", "zh")
            self.assertEqual(result["stage"], "tts", repr(value))
            self.assertIn(result["code"], ("tts_failed", "audio_missing"), repr(value))
            self.assertEqual(result["translated_text"], "默认译文")


class RegenerateFromTranslationTests(RevisionTestCase):
    def test_success_only_calls_tts_with_user_text(self):
        text = "我想用手机扫码俾钱，可以吗？"
        result = text_revision.regenerate_from_translation(text, "yue")
        self.assertTrue(result["ok"])
        self.assertEqual(result["translated_text"], text)
        self.assertEqual(result["target_lang"], "yue")
        self.assertTrue(Path(result["audio_path"]).is_file())
        self.synthesize.assert_called_once_with(text, "yue")
        self.translate.assert_not_called()

    def test_user_text_is_not_rewritten(self):
        text = " 用户自己改的句子 "
        result = text_revision.regenerate_from_translation(text, "zh")
        self.assertTrue(result["ok"])
        self.assertEqual(result["translated_text"], "用户自己改的句子")
        self.synthesize.assert_called_once_with("用户自己改的句子", "zh")
        self.translate.assert_not_called()
    def test_success_result_fields(self):
        result = text_revision.regenerate_from_translation("你好", "zh")
        self.assertEqual(
            set(result), {"ok", "translated_text", "target_lang", "audio_path"}
        )

    def test_aliases(self):
        cases = [("粤语", "yue"), (" Cantonese ", "yue"), ("ZH-CN", "zh"), ("普通话", "zh")]
        for value, expected in cases:
            self.synthesize.reset_mock()
            result = text_revision.regenerate_from_translation("你好", value)
            self.assertTrue(result["ok"], value)
            self.assertEqual(result["target_lang"], expected, value)
            self.synthesize.assert_called_once_with("你好", expected)

    def test_invalid_input(self):
        cases = [
            (None, "invalid_text"),
            (5, "invalid_text"),
            ([], "invalid_text"),
            ("", "empty_text"),
            ("   ", "empty_text"),
            ("字" * (self.max_length() + 1), "text_too_long"),
        ]
        for value, expected in cases:
            result = text_revision.regenerate_from_translation(value, "zh")
            self.assertFalse(result["ok"], repr(value)[:20])
            self.assertEqual(result["stage"], "input", repr(value)[:20])
            self.assertEqual(result["code"], expected, repr(value)[:20])
        self.synthesize.assert_not_called()

    def test_unsupported_language(self):
        for value in ("en", "", None, 7):
            result = text_revision.regenerate_from_translation("你好", value)
            self.assertEqual(result["stage"], "input", repr(value))
            self.assertEqual(result["code"], "unsupported_language", repr(value))
            self.assertEqual(result["translated_text"], "你好")
        self.synthesize.assert_not_called()

    def test_tts_failure_keeps_text(self):
        self.synthesize.side_effect = None
        self.synthesize.return_value = {"ok": False, "error": "音频下载失败"}
        result = text_revision.regenerate_from_translation("用户改好的译文", "zh")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "tts")
        self.assertEqual(result["code"], "tts_failed")
        self.assertEqual(result["translated_text"], "用户改好的译文")
        self.assertEqual(result["target_lang"], "zh")
class NoAsrTests(RevisionTestCase):
    def test_module_does_not_import_asr(self):
        self.assertFalse(hasattr(text_revision, "asr"))

    def test_flows_never_call_asr(self):
        with mock.patch(
            "services.asr.transcribe", side_effect=AssertionError("不应调用 ASR")
        ) as transcribe:
            source_result = text_revision.regenerate_from_source("你好", "yue", "zh")
            translation_result = text_revision.regenerate_from_translation("你好", "zh")
        self.assertTrue(source_result["ok"])
        self.assertTrue(translation_result["ok"])
        transcribe.assert_not_called()


class NoOverwriteTests(RevisionTestCase):
    def test_new_audio_does_not_overwrite_old(self):
        before = self.old_audio.read_bytes()
        first = text_revision.regenerate_from_source("你好", "yue", "zh")
        second = text_revision.regenerate_from_source("再见", "yue", "zh")
        self.assertNotEqual(first["audio_path"], second["audio_path"])
        self.assertTrue(Path(first["audio_path"]).is_file())
        self.assertTrue(Path(second["audio_path"]).is_file())
        self.assertEqual(self.old_audio.read_bytes(), before)

    def test_existing_files_are_not_deleted(self):
        before = sorted(p.name for p in self.audio_dir.iterdir())
        text_revision.regenerate_from_translation("你好", "zh")
        after = sorted(p.name for p in self.audio_dir.iterdir())
        self.assertTrue(set(before) <= set(after))
        self.assertEqual(len(after), len(before) + 1)


class ErrorShapeTests(RevisionTestCase):
    def test_failure_fields(self):
        self.translate.return_value = {"ok": False, "error": "翻译挂了"}
        cases = [
            text_revision.regenerate_from_source("", "yue", "zh"),
            text_revision.regenerate_from_source("你好", "yue", "zh"),
            text_revision.regenerate_from_translation("", "zh"),
        ]
        for result in cases:
            self.assertFalse(result["ok"])
            self.assertIn(result["stage"], ("input", "translate", "tts"))
            self.assertTrue(result["code"])
            self.assertTrue(result["error"])


if __name__ == "__main__":
    unittest.main()





