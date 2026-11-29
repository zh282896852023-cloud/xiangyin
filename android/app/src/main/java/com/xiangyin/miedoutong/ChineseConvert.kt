package com.xiangyin.miedoutong

/**
 * 轻量本地繁简转换，只用于「显示」。
 * - 录音识别原文、历史记录原始数据都不会被改写；展示时才按需转换。
 * - 两个方向都做了映射，因此同一段文字在简/繁之间来回切换是幂等的。
 * - 不在表里的字符原样保留（大多是简繁同形字，或数字 / 粤拼 / 标点）。
 */
object ChineseConvert {

    /** 简体 → 繁体。覆盖本 App 文案与常见阅读词汇。 */
    private val simplifiedToTraditional = mapOf(
        "体" to "體", "与" to "與", "录" to "錄", "显" to "顯", "读" to "讀", "译" to "譯",
        "设" to "設", "计" to "計", "预" to "預", "览" to "覽", "触" to "觸", "发" to "發",
        "响" to "響", "应" to "應", "统" to "統", "简" to "簡", "单" to "單", "项" to "項",
        "说" to "說", "对" to "對", "话" to "話", "问" to "問", "号" to "號", "选" to "選",
        "择" to "擇", "记" to "記", "忆" to "憶", "导" to "導", "开" to "開", "关" to "關",
        "标" to "標", "题" to "題", "线" to "線", "节" to "節", "语" to "語", "请" to "請",
        "帮" to "幫", "联" to "聯", "络" to "絡", "给" to "給", "钱" to "錢", "铁" to "鐵",
        "边" to "邊", "点" to "點", "样" to "樣", "够" to "夠", "钟" to "鐘", "湾" to "灣",
        "灯" to "燈", "亲" to "親", "见" to "見", "贝" to "貝", "车" to "車", "东" to "東",
        "广" to "廣", "谢" to "謝", "听" to "聽", "贵" to "貴", "卖" to "賣", "买" to "買",
        "还" to "還", "个" to "個", "吗" to "嗎", "这" to "這", "么" to "麼", "时" to "時",
        "饮" to "飲", "饭" to "飯", "汤" to "湯", "鸡" to "雞", "鹅" to "鵝", "虾" to "蝦",
        "间" to "間", "长" to "長", "现" to "現", "觉" to "覺", "学" to "學", "习" to "習",
        "业" to "業", "书" to "書", "谁" to "誰", "让" to "讓", "认" to "認", "识" to "識",
        "证" to "證", "该" to "該", "试" to "試", "课" to "課", "谣" to "謠", "谤" to "謗",
        "讲" to "講", "粤" to "粵", "页" to "頁", "历" to "歷", "转" to "轉", "随" to "隨",
        "动" to "動", "医" to "醫", "沟" to "溝", "购" to "購", "历" to "歷", "厉" to "厲",
        "区" to "區", "处" to "處", "为" to "為", "无" to "無", "变" to "變", "换" to "換",
        "带" to "帶", "当" to "當", "党" to "黨", "复" to "復", "击" to "擊", "机" to "機",
        "积" to "積", "极" to "極", "际" to "際", "继" to "繼", "价" to "價", "艰" to "艱",
        "检" to "檢", "减" to "減", "见" to "見", "阶" to "階", "节" to "節", "尽" to "盡",
        "进" to "進", "经" to "經", "举" to "舉", "开" to "開", "壳" to "殼", "块" to "塊",
        "宽" to "寬", "矿" to "礦", "离" to "離", "里" to "裡", "历" to "歷", "联" to "聯",
        "两" to "兩", "疗" to "療", "临" to "臨", "岭" to "嶺", "卢" to "盧", "虏" to "虜",
        "录" to "錄", "虑" to "慮", "买" to "買", "卖" to "賣", "麦" to "麥", "蛮" to "蠻",
        "绵" to "綿", "难" to "難", "脑" to "腦", "聂" to "聶", "宁" to "寧", "疟" to "瘧",
        "盘" to "盤", "庞" to "龐", "赔" to "賠", "岂" to "豈", "气" to "氣", "牵" to "牽",
        "窃" to "竊", "亲" to "親", "寝" to "寢", "轻" to "輕", "氢" to "氫", "穷" to "窮",
        "趋" to "趨", "权" to "權", "劝" to "勸", "却" to "卻", "让" to "讓", "扰" to "擾",
        "热" to "熱", "认" to "認", "荣" to "榮", "软" to "軟", "洒" to "灑", "筛" to "篩",
        "闪" to "閃", "陕" to "陝", "师" to "師", "时" to "時", "实" to "實", "势" to "勢",
        "适" to "適", "释" to "釋", "寿" to "壽", "属" to "屬", "树" to "樹", "双" to "雙",
        "谁" to "誰", "顺" to "順", "说" to "說", "硕" to "碩", "丝" to "絲", "饲" to "飼",
        "岁" to "歲", "孙" to "孫", "损" to "損", "缩" to "縮", "琐" to "瑣", "态" to "態",
        "叹" to "嘆", "烫" to "燙", "讨" to "討", "条" to "條", "铁" to "鐵", "厅" to "廳",
        "头" to "頭", "图" to "圖", "团" to "團", "顽" to "頑", "为" to "為", "伟" to "偉",
        "稳" to "穩", "乌" to "烏", "务" to "務", "雾" to "霧", "牺" to "犧", "习" to "習",
        "险" to "險", "现" to "現", "献" to "獻", "乡" to "鄉", "响" to "響", "协" to "協",
        "写" to "寫", "泻" to "瀉", "谢" to "謝", "兴" to "興", "须" to "須", "悬" to "懸",
        "选" to "選", "逊" to "遜", "压" to "壓", "哑" to "啞", "亚" to "亞", "严" to "嚴",
        "颜" to "顏", "养" to "養", "样" to "樣", "瑶" to "瑤", "药" to "藥", "爷" to "爺",
        "业" to "業", "页" to "頁", "医" to "醫", "亿" to "億", "忆" to "憶", "应" to "應",
        "拥" to "擁", "佣" to "傭", "忧" to "憂", "优" to "優", "邮" to "郵", "园" to "園",
        "圆" to "圓", "远" to "遠", "愿" to "願", "跃" to "躍", "运" to "運", "酝" to "醞",
        "杂" to "雜", "凿" to "鑿", "枣" to "棗", "责" to "責", "择" to "擇", "战" to "戰",
        "赵" to "趙", "这" to "這", "贞" to "貞", "针" to "針", "镇" to "鎮", "争" to "爭",
        "织" to "織", "职" to "職", "执" to "執", "质" to "質", "钟" to "鐘", "种" to "種",
        "昼" to "晝", "猪" to "豬", "诸" to "諸", "烛" to "燭", "贮" to "貯", "铸" to "鑄",
        "专" to "專", "砖" to "磚", "妆" to "妝", "装" to "裝", "状" to "狀", "锥" to "錐",
        "赘" to "贅", "坠" to "墜", "缀" to "綴", "资" to "資", "纵" to "縱", "总" to "總",
        "邹" to "鄒", "组" to "組", "钻" to "鑽",
    )

    /** 繁体 → 简体（由上表反推，确保双向幂等）。 */
    private val traditionalToSimplified: Map<String, String> =
        simplifiedToTraditional.entries.associate { (s, t) -> t to s }

    fun toSimplified(text: String): String = text.map { ch ->
        traditionalToSimplified[ch.toString()] ?: ch.toString()
    }.joinToString("")

    fun toTraditional(text: String): String = text.map { ch ->
        simplifiedToTraditional[ch.toString()] ?: ch.toString()
    }.joinToString("")

    /** 按当前偏好返回展示文字；原始数据不变。 */
    fun apply(text: String, script: String): String = when (script) {
        "simplified" -> toSimplified(text)
        else -> toTraditional(text)
    }
}
