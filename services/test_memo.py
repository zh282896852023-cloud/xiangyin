"""memo.extract_memo 的 mock 测试：不调用真实模型、不联网、不打印原文。"""

import io
import json
import sys
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest import mock

_PROJECT_ROOT = Path(__file__).resolve().parents[1]
if str(_PROJECT_ROOT) not in sys.path:
    sys.path.insert(0, str(_PROJECT_ROOT))

from services import memo  # noqa: E402

U = "未说明"


def _node(value, evidence):
    return {"value": value, "evidence": evidence}


def _item(time=(U, ""), location=(U, ""), materials=([U], ""), fee=(U, "")):
    return {
        "time": _node(*time),
        "location": _node(*location),
        "materials": {"value": materials[0], "evidence": materials[1]},
        "fee": _node(*fee),
    }


def _unspec_item():
    return _item()


class MemoTestCase(unittest.TestCase):
    def setUp(self):
        self._patcher = mock.patch.object(memo, "_request_completion")
        self.completion = self._patcher.start()
        self.addCleanup(self._patcher.stop)

    def set_output(self, obj):
        self.completion.return_value = json.dumps(obj, ensure_ascii=False)

    def call(self, text, obj):
        self.set_output(obj)
        return memo.extract_memo(text)


class SuccessCases(MemoTestCase):
    def test_all_four_fields(self):
        text = "下周一上午9点去社区服务中心办理，带身份证和户口簿，工本费5元。"
        item = _item(
            time=("下周一上午9点", "下周一上午9点去社区服务中心办理"),
            location=("社区服务中心", "去社区服务中心办理"),
            materials=(["身份证", "户口簿"], "带身份证和户口簿"),
            fee=("5元", "工本费5元"),
        )
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"], result)
        got = result["items"][0]
        self.assertEqual(got["time"]["value"], "下周一上午9点")
        self.assertEqual(got["location"]["value"], "社区服务中心")
        self.assertEqual(got["materials"]["value"], ["身份证", "户口簿"])
        self.assertEqual(got["fee"]["value"], "5元")

    def test_only_time_and_location(self):
        text = "明天去民政局办个事。"
        item = _item(time=("明天", "明天去民政局"), location=("民政局", "去民政局"))
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"])
        got = result["items"][0]
        self.assertEqual(got["materials"]["value"], [U])
        self.assertEqual(got["materials"]["evidence"], "")
        self.assertEqual(got["fee"]["value"], U)
        self.assertEqual(got["fee"]["evidence"], "")

    def test_explicit_free(self):
        text = "凭老年卡免费办理。"
        item = _item(fee=("免费", "免费办理"))
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"])
        self.assertEqual(result["items"][0]["fee"]["value"], "免费")

    def test_fee_not_mentioned_is_unspecified(self):
        text = "下周一去社区中心登记。"
        item = _item(time=("下周一", "下周一去社区中心登记"),
                     location=("社区中心", "去社区中心登记"))
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"])
        self.assertEqual(result["items"][0]["fee"], {"value": U, "evidence": ""})

    def test_conditional_fee_and_relative_time(self):
        text = "符合条件者免费，其他人每次10元，明天去办。"
        item = _item(
            time=("明天", "明天去办"),
            fee=("符合条件者免费，其他人每次10元", "符合条件者免费，其他人每次10元"),
        )
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"])
        got = result["items"][0]
        self.assertEqual(got["time"]["value"], "明天")
        self.assertEqual(got["fee"]["value"], "符合条件者免费，其他人每次10元")


class MoreSuccessCases(MemoTestCase):
    def test_optional_and_either_or_materials_kept(self):
        text = "带身份证或社保卡，可选带一寸照片。"
        item = _item(
            materials=(["身份证或社保卡", "可选带一寸照片"],
                       "带身份证或社保卡，可选带一寸照片"),
        )
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"], result)
        self.assertEqual(
            result["items"][0]["materials"]["value"],
            ["身份证或社保卡", "可选带一寸照片"],
        )

    def test_multiple_items_and_conflict_kept(self):
        text = "下周一办理，也可以下周三办理，地点社区中心。"
        items = [
            _item(time=("下周一", "下周一办理"), location=("社区中心", "地点社区中心")),
            _item(time=("下周三", "下周三办理"), location=("社区中心", "地点社区中心")),
        ]
        result = self.call(text, {"items": items})
        self.assertTrue(result["ok"])
        self.assertEqual(len(result["items"]), 2)
        self.assertEqual(result["items"][0]["time"]["value"], "下周一")
        self.assertEqual(result["items"][1]["time"]["value"], "下周三")

    def test_no_business_info_returns_unspecified_item(self):
        text = "今天天气不错。"
        result = self.call(text, {"items": [_unspec_item()]})
        self.assertTrue(result["ok"])
        self.assertEqual(len(result["items"]), 1)
        item = result["items"][0]
        for field in ("time", "location", "fee"):
            self.assertEqual(item[field], {"value": U, "evidence": ""})
        self.assertEqual(item["materials"], {"value": [U], "evidence": ""})

    def test_empty_items_normalized_to_unspecified(self):
        text = "随便说两句。"
        result = self.call(text, {"items": []})
        self.assertTrue(result["ok"])
        self.assertEqual(len(result["items"]), 1)
        self.assertEqual(result["items"][0]["time"]["value"], U)

    def test_cantonese_input(self):
        text = "听日去民政处办，带身份证。"
        item = _item(
            time=("听日", "听日去民政处办"),
            location=("民政处", "去民政处办"),
            materials=(["身份证"], "带身份证"),
        )
        result = self.call(text, {"items": [item]})
        self.assertTrue(result["ok"], result)
        self.assertEqual(result["items"][0]["time"]["value"], "听日")


class InputErrorCases(MemoTestCase):
    def test_non_string_or_empty(self):
        for value in (None, 123, ["x"], "", "   ", "\n\t"):
            result = memo.extract_memo(value)
            self.assertFalse(result["ok"], repr(value))
            self.assertEqual(result["stage"], "input", repr(value))
        self.completion.assert_not_called()

    def test_too_long_rejected_without_truncation(self):
        long_text = "字" * (memo._MAX_INPUT_LENGTH + 1)
        result = memo.extract_memo(long_text)
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "input")
        self.assertIn("超过上限", result["error"])
        self.completion.assert_not_called()


class ModelInvalidCases(MemoTestCase):
    def test_invalid_json_is_extract_error(self):
        self.completion.return_value = "{not json"
        result = memo.extract_memo("下周一去办事。")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "extract")

    def test_json_in_code_fence_is_parsed(self):
        text = "明天去社区中心。"
        item = _item(time=("明天", "明天去社区中心"), location=("社区中心", "去社区中心"))
        self.completion.return_value = "```json\n" + json.dumps(
            {"items": [item]}, ensure_ascii=False) + "\n```"
        result = memo.extract_memo(text)
        self.assertTrue(result["ok"], result)

    def test_missing_items_is_validate_error(self):
        self.set_output({"foo": 1})
        result = memo.extract_memo("明天去办事。")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "validate")

    def test_missing_field_in_item(self):
        item = {"time": _node("明天", "明天去"), "location": _node("社区", "去社区"),
                "materials": {"value": [U], "evidence": ""}}
        self.set_output({"items": [item]})
        result = memo.extract_memo("明天去社区。")
        self.assertEqual(result["stage"], "validate")
        self.assertIn("fee", result["error"])

    def test_wrong_types(self):
        item = _item(time=(123, "明天去"))  # value 非字符串
        self.set_output({"items": [item]})
        self.assertEqual(memo.extract_memo("明天去。")["stage"], "validate")

        item2 = _item(materials=("身份证", "带身份证"))  # value 非数组
        self.set_output({"items": [item2]})
        self.assertEqual(memo.extract_memo("带身份证。")["stage"], "validate")

    def test_fake_evidence_not_in_text(self):
        item = _item(time=("明天", "根本不在原文里的片段"))
        self.set_output({"items": [item]})
        result = memo.extract_memo("明天去办事。")
        self.assertEqual(result["stage"], "validate")

    def test_value_not_in_evidence(self):
        item = _item(time=("下周一", "明天去办理"))
        self.set_output({"items": [item]})
        result = memo.extract_memo("明天去办理，下周一再说。")
        self.assertEqual(result["stage"], "validate")

    def test_value_set_but_evidence_empty(self):
        item = _item(time=("明天", ""))
        self.set_output({"items": [item]})
        self.assertEqual(memo.extract_memo("明天去。")["stage"], "validate")


class FetchBehavior(MemoTestCase):
    def test_retries_after_invalid_json(self):
        valid = json.dumps({"items": [_item(time=("明天", "明天去办"))]},
                           ensure_ascii=False)
        self.completion.side_effect = ["{bad json", valid]
        result = memo.extract_memo("明天去办。")
        self.assertTrue(result["ok"], result)
        self.assertEqual(self.completion.call_count, 2)

    def test_falls_back_when_json_mode_unsupported(self):
        valid = json.dumps({"items": [_item(time=("明天", "明天去办"))]},
                           ensure_ascii=False)
        self.completion.side_effect = [
            memo._ExtractError("model_unsupported_json_mode"), valid,
        ]
        result = memo.extract_memo("明天去办。")
        self.assertTrue(result["ok"], result)
        self.assertEqual(self.completion.call_count, 2)

    def test_extract_error_propagates(self):
        self.completion.side_effect = memo._ExtractError("网络连接失败")
        result = memo.extract_memo("明天去办。")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "extract")
        self.assertEqual(result["error"], "网络连接失败")

    def test_client_error_is_not_swallowed(self):
        # 不 patch _request_completion，让真实路径走到 _client() 抛错，
        # 验证“未配置密钥”等错误不会被 except Exception 改写成笼统信息。
        self._patcher.stop()  # setUp 的 addCleanup 会再次 stop（幂等），最终恢复原函数
        with mock.patch.object(memo, "_client",
                               side_effect=memo._ExtractError("未配置 DASHSCOPE_API_KEY")):
            result = memo.extract_memo("明天去办。")
        self.assertFalse(result["ok"])
        self.assertEqual(result["stage"], "extract")
        self.assertEqual(result["error"], "未配置 DASHSCOPE_API_KEY")

    def test_does_not_print_full_text_or_secrets(self):
        self.set_output({"items": [_unspec_item()]})
        buf = io.StringIO()
        with redirect_stdout(buf):
            result = memo.extract_memo("明天去社区中心，带身份证，花10块钱。")
        self.assertTrue(result["ok"])
        self.assertEqual(buf.getvalue(), "")


if __name__ == "__main__":
    unittest.main()




