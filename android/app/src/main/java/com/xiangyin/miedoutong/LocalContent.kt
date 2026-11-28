package com.xiangyin.miedoutong

/** 打包在安装包内的固定短句，双语均配本地音频。 */
data class Phrase(
    val mandarin: String,
    val cantonese: String,
    val mandarinAudio: Int,
    val cantoneseAudio: Int,
    val scene: String = "出行 · 问路",
    val category: String = "travel",
    val jyutping: String = "",
)

/** 求助卡只做本地大字展示，不依赖网络。 */
data class HelpCard(
    val mandarin: String,
    val cantonese: String,
)

/** 首页紧急求助：标题、全屏普通话和随包本地音频。 */
data class UrgentHelp(
    val title: String,
    val sentence: String,
    val audio: Int,
)

data class SymptomPhrase(val label: String, val sentence: String, val audio: Int)

data class ShoppingPhrase(
    val title: String,
    val mandarin: String,
    val cantonese: String,
    val mandarinAudio: Int,
    val cantoneseAudio: Int,
)

data class TravelPhrase(val title: String, val sentence: String, val audio: Int)

/** 听音挑战题：粤语原句、三个明显不同的普通话选项、正确答案和解释。 */
data class QuizQuestion(
    val cantonese: String,
    val jyutping: String,
    val meaning: String,
    val options: List<String>,
    val answer: Int,
    val explanation: String,
    val audio: Int,
)

/** 广府文化卡：名称、简介、相关粤语词句与详情。audio 为 0 表示暂无音频。 */
data class CultureCard(
    val title: String,
    val intro: String,
    val phrase: String,
    val jyutping: String,
    val meaning: String,
    val detail: String,
    val audio: Int,
    val image: Int,
    val caption: String,
    val credit: String = "",
)

data class GlossaryEntry(
    val term: String,
    val jyutping: String,
    val meaning: String,
    val suitable: String,
    val scene: String,
    val example: String,
    val audio: Int,
)

/** 每日一句：粤语原句、普通话释义、带声调数字的粤拼、使用场景、本地音频。 */
data class DailySentence(
    val cantonese: String,
    val mandarin: String,
    val jyutping: String,
    val scene: String,
    val audio: Int,
)

object LocalContent {

    val phrases = listOf(
        Phrase(
            mandarin = "请问，最近的地铁站在哪里？",
            cantonese = "唔該，最近嘅地鐵站喺邊度？",
            mandarinAudio = R.raw.phrase_metro_zh,
            cantoneseAudio = R.raw.phrase_metro_yue,
            scene = "出行 · 问路",
            category = "travel",
            jyutping = "m4 goi1, zeoi3 gan6 ge3 dei6 tit3 zaam6 hai2 bin1 dou6?",
        ),
        Phrase(
            mandarin = "谢谢你。",
            cantonese = "多謝你。",
            mandarinAudio = R.raw.phrase_thanks_zh,
            cantoneseAudio = R.raw.phrase_thanks_yue,
            scene = "礼貌 · 致谢",
            category = "polite",
            jyutping = "do1 ze6 nei5.",
        ),
        Phrase(
            mandarin = "多少钱？",
            cantonese = "幾多錢？",
            mandarinAudio = R.raw.phrase_price_zh,
            cantoneseAudio = R.raw.phrase_price_yue,
            scene = "出行 · 问价",
            category = "travel",
            jyutping = "gei2 do1 cin2?",
        ),
    )

    val helpCards = listOf(
        HelpCard("请帮帮我", "請幫幫我"),
        HelpCard("我迷路了", "我蕩失路喇"),
        HelpCard("请帮我联系家人", "請幫我聯絡屋企人"),
    )

    val urgentHelp = listOf(
        UrgentHelp("需要帮助", "不好意思，可以帮帮我吗？", R.raw.help_general_zh),
        UrgentHelp("迷路了", "请问这里怎么走？", R.raw.help_lost_zh),
        UrgentHelp("身体不舒服", "我身体不舒服，需要帮助。", R.raw.help_unwell_zh),
        UrgentHelp("找不到家人", "我找不到家人了。", R.raw.help_family_lost_zh),
        UrgentHelp("不知道怎么坐车", "请问应该坐哪一路车？", R.raw.help_bus_zh),
        UrgentHelp("需要联系家人", "可以帮我联系一下家人吗？", R.raw.help_contact_zh),
    )

    val symptoms = listOf(
        SymptomPhrase("头痛", "医生，我有点头痛，想检查一下。", R.raw.symptom_headache_zh),
        SymptomPhrase("头晕", "医生，我有点头晕，想检查一下。", R.raw.symptom_dizzy_zh),
        SymptomPhrase("胃痛", "医生，我有点胃痛，想检查一下。", R.raw.symptom_stomach_zh),
        SymptomPhrase("胸闷", "医生，我有点胸闷，想检查一下。", R.raw.symptom_chest_zh),
        SymptomPhrase("发烧", "医生，我有点发烧，想检查一下。", R.raw.symptom_fever_zh),
        SymptomPhrase("咳嗽", "医生，我有点咳嗽，想检查一下。", R.raw.symptom_cough_zh),
    )

    val shopping = listOf(
        ShoppingPhrase("问价格", "请问这个多少钱一斤？", "唔該，呢個幾多錢一斤？", R.raw.shop_price_zh, R.raw.shop_price_yue),
        ShoppingPhrase("问名称", "请问这个叫什么？", "唔該，呢個叫咩名？", R.raw.shop_name_zh, R.raw.shop_name_yue),
        ShoppingPhrase("问数量和重量", "请帮我称一公斤。", "唔該，幫我稱一公斤。", R.raw.shop_weight_zh, R.raw.shop_weight_yue),
        ShoppingPhrase("讲价", "太贵了，可以便宜一点吗？", "太貴喇，可唔可以平啲呀？", R.raw.shop_bargain_zh, R.raw.shop_bargain_yue),
        ShoppingPhrase("付款", "请问怎么付款？", "唔該，點樣俾錢呀？", R.raw.shop_pay_zh, R.raw.shop_pay_yue),
        ShoppingPhrase("找零", "请找我零钱，谢谢。", "唔該，找返零錢俾我，多謝。", R.raw.shop_change_zh, R.raw.shop_change_yue),
    )

    val travel = listOf(
        TravelPhrase("我要去医院", "麻烦问一下，去最近的医院应该怎么走？", R.raw.travel_hospital_zh),
        TravelPhrase("问公交线路", "请问应该坐哪一路公交车？", R.raw.travel_bus_zh),
        TravelPhrase("问地铁入口", "请问地铁入口在哪里？", R.raw.travel_metro_zh),
        TravelPhrase("问在哪里下车", "请问我应该在哪一站下车？", R.raw.travel_alight_zh),
        TravelPhrase("找附近厕所", "请问最近的厕所在哪里？", R.raw.travel_toilet_zh),
        TravelPhrase("找附近医院", "请问最近的医院在哪里？", R.raw.travel_nearby_hospital_zh),
        TravelPhrase("找附近派出所", "请问最近的派出所在哪里？", R.raw.travel_police_zh),
    )

    /** 听音挑战题库；内容、粤拼与语音待成员 4 校对。 */
    val quizQuestions = listOf(
        QuizQuestion(
            "早晨！",
            "zou2 san4",
            "早上好！",
            listOf("晚上好！", "早上好！", "谢谢你！"),
            1,
            "「早晨」是粤语里早上打招呼的常用说法，见到邻居、同事都可以说。",
            R.raw.daily_1,
        ),
        QuizQuestion(
            "唔該，最近嘅地鐵站喺邊度？",
            "m4 goi1, zeoi3 gan6 ge3 dei6 tit3 zaam6 hai2 bin1 dou6?",
            "请问，最近的地铁站在哪里？",
            listOf("请问，最近的地铁站在哪里？", "请问这班公交车几点来？", "请问最近的医院在哪里？"),
            0,
            "「唔該」先开口更礼貌，「喺邊度」就是「在哪里」。",
            R.raw.daily_2,
        ),
        QuizQuestion(
            "唔該，俾杯茶我。",
            "m4 goi1, bei2 bui1 caa4 ngo5.",
            "麻烦给我一杯茶。",
            listOf("麻烦给我一杯茶。", "请问茶楼在哪里？", "这杯茶多少钱？"),
            0,
            "「俾」是「给」，「杯茶」是「一杯茶」，整句是在请人给茶。",
            R.raw.daily_3,
        ),
        QuizQuestion(
            "呢個幾多錢？",
            "ni1 go3 gei2 do1 cin4?",
            "这个多少钱？",
            listOf("这个叫什么？", "可以便宜一点吗？", "这个多少钱？"),
            2,
            "「呢個」是「这个」，「幾多錢」是「多少钱」，用于问价。",
            R.raw.daily_4,
        ),
        QuizQuestion(
            "太貴喇，平啲得唔得？",
            "taai3 gwai3 laa3, peng4 di1 dak1 m4 dak1?",
            "太贵了，能便宜一点吗？",
            listOf("太贵了，能便宜一点吗？", "请帮我称一公斤。", "请问怎么付款？"),
            0,
            "「平啲」是「便宜一点」，「得唔得」是「可以吗」，合起来就是讲价。",
            R.raw.daily_5,
        ),
        QuizQuestion(
            "多謝，唔使喇。",
            "do1 ze6, m4 sai2 laa3.",
            "谢谢，不用了。",
            listOf("谢谢，不用了。", "对不起，我迟到了。", "麻烦再给我一份。"),
            0,
            "「唔使」是「不用」，用「多謝」加婉拒，礼貌又不生硬。",
            R.raw.daily_6,
        ),
        QuizQuestion(
            "唔好意思，我聽唔明。",
            "m4 hou2 ji3 si1, ngo5 teng1 m4 ming4.",
            "不好意思，我听不懂。",
            listOf("不好意思，我听不懂。", "请问你会说普通话吗？", "不好意思，我迷路了。"),
            0,
            "「聽唔明」是「听不懂」，听不懂时可以接着请对方讲慢一点。",
            R.raw.daily_7,
        ),
        QuizQuestion(
            "得閒飲茶！",
            "dak1 haan4 jam2 caa4",
            "有空一起喝茶。",
            listOf("有空一起喝茶。", "现在马上出发。", "我不喜欢喝茶。"),
            0,
            "「得閒」是「有空」，「飲茶」在广府语境里常指上茶楼吃点心。",
            R.raw.glossary_dak_haan,
        ),
        QuizQuestion(
            "食咗飯未呀？",
            "sik6 zo2 faan6 mei6 aa3?",
            "吃饭了吗？",
            listOf("吃饭了吗？", "你要去哪里？", "现在几点了？"),
            0,
            "这是广府熟人见面常用的问候，不一定是在邀请吃饭。",
            R.raw.glossary_sik_zo_faan,
        ),
        QuizQuestion(
            "吹水",
            "ceoi1 seoi2",
            "闲聊、聊天。",
            listOf("闲聊、聊天。", "游泳。", "下雨。"),
            0,
            "「吹水」指闲聊，语气随意，多用于朋友之间。",
            R.raw.glossary_ceoi_seoi,
        ),
    )

    /** 首批广府文化卡；内容、粤拼与语音待成员 4 校对。 */
    val cultureCards = listOf(
        CultureCard(
            "广府早茶",
            "广府人把上茶楼喝茶吃点心叫作「饮茶」，一盅两件，慢慢倾偈，是街坊聚会和家庭叙旧的日常。",
            "得閒飲茶",
            "dak1 haan4 jam2 caa4",
            "有空一起喝茶。",
            "早茶通常从清晨开始，一壶茶配虾饺、烧卖、叉烧包等点心。茶楼里续水、揭盖示意都是常见礼数。\n\n「得閒飲茶」既可以是真诚邀约，也可以是熟人分别时的客气话，要看场合和关系。",
            R.raw.glossary_dak_haan,
            R.drawable.culture_tea,
            "图注：茶壶、茶杯、粥品与蒸笼点心组成的广府早茶茶桌。",
        ),
        CultureCard(
            "粤语中的礼貌用语",
            "粤语日常礼貌用语分得细：请人帮忙多用「唔該」，接受礼物或郑重道谢多用「多謝」。",
            "唔該",
            "m4 goi1",
            "麻烦你、劳驾，也可表示感谢。",
            "向店员、路人或熟人开口先说「唔該」，比直接提要求更顺耳；别人帮你递东西、让路时也可以说。\n\n接受礼物、收到祝福时通常说「多謝」，两种说法场景不同。严重道歉不能只说「唔好意思」。",
            R.raw.glossary_m_goi,
            R.drawable.culture_politeness,
            "图注：别人斟茶后，以手指轻叩桌面表达谢意的茶席礼节。",
        ),
        CultureCard(
            "粤剧",
            "粤剧又称「大戏」，用粤语演唱，融合唱做念打，2009 年列入联合国教科文组织人类非物质文化遗产名录。",
            "去睇大戲",
            "heoi3 tai2 daai6 hei3",
            "去看粤剧。",
            "粤剧在广府地区、港澳和海外粤语社群都有演出。传统戏台讲究水袖、锣鼓和脸谱，故事多取自历史演义和民间传说。\n\n「睇」是「看」，「大戲」是粤剧的俗称。",
            R.raw.culture_opera_yue,
            R.drawable.culture_opera,
            "图注：粤剧旦角的头饰、面部妆扮与戏服造型。",
        ),
        CultureCard(
            "广府传统建筑",
            "广府传统民居常见镬耳屋、西关大屋和骑楼。镬耳墙高出屋顶，形似锅耳，既有防火作用，也寄托富贵平安的寓意。",
            "西關大屋",
            "sai1 gwaan1 daai6 uk1",
            "广州西关一带的传统大屋。",
            "镬耳屋多见于珠三角村落，青砖石脚、三间两廊是常见格局。西关大屋则多见于广州老城，讲究趟栊门、满洲窗和冷巷通风。\n\n骑楼把楼层伸出人行道，既能遮阳避雨，也方便沿街开店。",
            R.raw.culture_architecture_yue,
            R.drawable.culture_architecture,
            "图注：历史照片中的西关住宅街景，可见趟栊门与传统砖墙。",
        ),
    )

    /** 首批本地词条与粤拼，交成员 4 校对。 */
    val glossary = listOf(
        GlossaryEntry("得閒飲茶", "dak1 haan4 jam2 caa4", "有空一起喝茶。", "适合跟熟人、朋友或邻居说。", "熟人道别时可能是客套话，不一定真的马上约茶，要看场合和双方关系。", "今日倾得开心，得閒飲茶！", R.raw.glossary_dak_haan),
        GlossaryEntry("唔該", "m4 goi1", "麻烦你、劳驾，也可表达感谢。", "适合跟店员、服务员、路人或熟人说。", "请别人帮忙、借过或接受服务时常用；收到礼物通常用「多謝」。", "唔該，俾杯茶我。", R.raw.glossary_m_goi),
        GlossaryEntry("多謝", "do1 ze6", "谢谢。", "适合跟送礼物、帮你忙或支持你的人说。", "接受礼物、得到帮助后表达谢意，比「唔該」更偏感谢。", "你帮我攞咗咁多嘢，多謝你！", R.raw.glossary_do_ze),
        GlossaryEntry("係咁先", "hai6 gam2 sin1", "就这样吧、先到这里。", "适合跟熟人、同事或家人说。", "结束通话或聊天时使用，语气随意，不适合正式公文或郑重告别。", "我仲有啲事，係咁先啦！", R.raw.glossary_hai_gam_sin),
        GlossaryEntry("唔好意思", "m4 hou2 ji3 si1", "不好意思、抱歉、借过。", "适合跟陌生人、熟人或需要轻微致歉的人说。", "挡到别人、打断谈话或听不懂时都可用；严重道歉不能只靠这句。", "唔好意思，我聽唔明。", R.raw.glossary_m_hou_ji_si),
        GlossaryEntry("食咗飯未呀？", "sik6 zo2 faan6 mei6 aa3?", "吃饭了吗？", "适合跟熟人、邻居或家人说。", "广府熟人见面常用问候，不一定是在邀请对方吃饭，正式初次见面不宜乱用。", "咁啱嘅，食咗飯未呀？", R.raw.glossary_sik_zo_faan),
        GlossaryEntry("吹水", "ceoi1 seoi2", "闲聊、聊天，有时带吹牛意味。", "适合跟熟悉的朋友或同辈说。", "语气随意，正式场合或对长辈、陌生人应换用「倾偈」。", "得閒同你吹下水。", R.raw.glossary_ceoi_seoi),
    )

    /** 首批 7 条，待成员 4 校对文字与粤拼。 */
    val dailySentences = listOf(
        DailySentence(
            "早晨！",
            "早上好！",
            "zou2 san4",
            "早上见到邻居、同事，用「早晨」打招呼，比「你好」更地道。",
            R.raw.daily_1,
        ),
        DailySentence(
            "唔該，最近嘅地鐵站喺邊度？",
            "请问，最近的地铁站在哪里？",
            "m4 goi1, zeoi3 gan6 ge3 dei6 tit3 zaam6 hai2 bin1 dou6?",
            "向路人问路时先说「唔該」，显得有礼貌。",
            R.raw.daily_2,
        ),
        DailySentence(
            "唔該，俾杯茶我。",
            "麻烦给我一杯茶。",
            "m4 goi1, bei2 bui1 caa4 ngo5.",
            "饮茶时店员帮你倒茶，可以说「唔該」。",
            R.raw.daily_3,
        ),
        DailySentence(
            "呢個幾多錢？",
            "这个多少钱？",
            "ni1 go3 gei2 do1 cin4?",
            "在街市或小店问价时用，手指着商品说更清楚。",
            R.raw.daily_4,
        ),
        DailySentence(
            "太貴喇，平啲得唔得？",
            "太贵了，能便宜一点吗？",
            "taai3 gwai3 laa3, peng4 di1 dak1 m4 dak1?",
            "在街市讲价时用，「得唔得」比直接要求更客气。",
            R.raw.daily_5,
        ),
        DailySentence(
            "多謝，唔使喇。",
            "谢谢，不用了。",
            "do1 ze6, m4 sai2 laa3.",
            "婉拒推销或别人帮忙时用，礼貌又不生硬。",
            R.raw.daily_6,
        ),
        DailySentence(
            "唔好意思，我聽唔明。",
            "不好意思，我听不懂。",
            "m4 hou2 ji3 si1, ngo5 teng1 m4 ming4.",
            "听不懂对方时用，可以接着请对方「讲慢啲」。",
            R.raw.daily_7,
        ),
    )
}
