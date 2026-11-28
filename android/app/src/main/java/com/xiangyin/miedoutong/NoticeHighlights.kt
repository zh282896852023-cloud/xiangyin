package com.xiangyin.miedoutong

/** 从用户校对后的原文提取重点，只摘原句，不补充原文没有的信息。 */
object NoticeHighlights {

    private val timePattern = Regex(
        "\\d{4}年|\\d{1,2}月|\\d{1,2}日|\\d{1,2}[:：]\\d{2}|" +
            "上午|下午|晚上|早上|朝早|本周|星期|周[一二三四五六日天]|今天|明天|后天|截止",
    )
    private val placePattern = Regex(
        "地点|地址|社区|服务中心|医院|一楼|二楼|三楼|大厅|门口|广场|办事处|服务点|活动室|站",
    )
    private val moneyPattern = Regex("\\d+(?:\\.\\d+)?\\s*(?:万元|元|块)")
    private val notePattern = Regex(
        "携带|请带|证件|身份证|医保卡|材料|注意|预约|名额|截止|不得|禁止|否则|逾期|需要|须|免费|行动不便",
    )

    fun format(text: String): String {
        val parts = text.split(Regex("[\\r\\n。！？；!?;]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        fun select(pattern: Regex): String =
            parts.filter { pattern.containsMatchIn(it) }.joinToString("；").ifBlank { "未提及" }

        val amount = when {
            text.contains("免费") -> "免费"
            parts.any { moneyPattern.containsMatchIn(it) } -> select(moneyPattern)
            else -> "未提及"
        }
        return "时间：${select(timePattern)}\n" +
            "地点：${select(placePattern)}\n" +
            "金额：$amount\n" +
            "注意事项：${select(notePattern)}"
    }
}
