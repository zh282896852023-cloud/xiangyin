package com.xiangyin.miedoutong

/** 打包在安装包内的固定短句，双语均配本地音频。 */
data class Phrase(
    val mandarin: String,
    val cantonese: String,
    val mandarinAudio: Int,
    val cantoneseAudio: Int,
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
            "请问，最近的地铁站在哪里？",
            "唔該，最近嘅地鐵站喺邊度？",
            R.raw.phrase_metro_zh,
            R.raw.phrase_metro_yue,
        ),
        Phrase(
            "谢谢你。",
            "多謝你。",
            R.raw.phrase_thanks_zh,
            R.raw.phrase_thanks_yue,
        ),
        Phrase(
            "多少钱？",
            "幾多錢？",
            R.raw.phrase_price_zh,
            R.raw.phrase_price_yue,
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
