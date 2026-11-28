package com.xiangyin.miedoutong

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** 医院沟通、买菜购物、出行问路共用本地语音与双向翻译入口。 */
class LifeSceneActivity : ModeActivity() {

    override val showModeBar: Boolean = false

    private lateinit var container: LinearLayout
    private lateinit var status: TextView
    private val player = AudioPlayer()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_life_scene)
        container = findViewById(R.id.scene_content)
        status = findViewById(R.id.tv_scene_status)
        player.speechRate = Prefs.speechRate(this)
        bindAction(findViewById(R.id.btn_back), "返回首页", R.raw.prompt_back) { finish() }

        when (intent.getStringExtra(EXTRA_SCENE)) {
            SCENE_HOSPITAL -> {
                PageChrome.bindHeader(
                    this,
                    "就医",
                    "医院沟通",
                    "只用于就医沟通，不做诊断或用药建议。药名、剂量和否定词请按原话核对。",
                )
                renderHospital()
            }
            SCENE_SHOPPING -> {
                PageChrome.bindHeader(
                    this,
                    "买菜",
                    "买菜购物",
                    "点大按钮直接播普通话，也可以听粤语。金额、斤和公斤请以画面文字为准。",
                )
                renderShopping()
            }
            SCENE_TRAVEL -> {
                PageChrome.bindHeader(
                    this,
                    "出行",
                    "出行问路",
                    "点一句立即播放普通话；对方回答时，可用下方双向翻译。",
                )
                renderTravel()
            }
            else -> {
                finish()
                return
            }
        }

        PageChrome.applyTextPreferences(this, findViewById(android.R.id.content))
    }

    private fun renderHospital() {
        addSectionTitle("选择沟通方式")

        val symptoms = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        val expressive = addPaperCard()
        addCardHeader(expressive, "表达不适", "就医沟通")
        addPrimaryButton(expressive, "我哪里不舒服") {
            symptoms.visibility = if (symptoms.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            status.text = "点一个症状，立即用普通话告诉医生。"
        }
        expressive.addView(symptoms, lp(top = 8))
        LocalContent.symptoms.forEach { symptom ->
            addSecondaryButton(symptoms, symptom.label) {
                playLocal(symptom.audio, symptom.sentence)
            }
        }

        val listenDoctor = addPaperCard()
        addCardHeader(listenDoctor, "听医生讲", "普通话 → 粤语")
        addPrimaryButton(listenDoctor, "听医生讲（普通话 → 粤语）") {
            openConversation("zh2yue", "听医生讲")
        }

        val tellDoctor = addPaperCard()
        addCardHeader(tellDoctor, "告诉医生", "粤语 → 普通话")
        addPrimaryButton(tellDoctor, "我想告诉医生（粤语 → 普通话）") {
            openConversation("yue2zh", "我想告诉医生")
        }

        addNote("翻译页会保留原话和译文供双方核对。这里不解释病情，不修改药名、剂量或否定词。")
    }

    private fun renderShopping() {
        LocalContent.shopping.take(3).forEachIndexed { index, phrase ->
            val card = addPaperCard()
            addCardHeader(card, "买菜购物 · ${phrase.title}", "常用语")
            addBody(card, "普通话：${phrase.mandarin}")
            addBody(card, "粤语：${phrase.cantonese}")
            addPrimaryButton(card, phrase.title) {
                playLocal(phrase.mandarinAudio, phrase.mandarin)
            }
            if (index < 2) {
                addDashedDivider(card)
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                card.addView(row, lp(top = 2))
                addSecondaryButton(row, "听普通话", weight = 1f, fillHeight = true) {
                    playLocal(phrase.mandarinAudio, phrase.mandarin)
                }
                addSecondaryButton(row, "听粤语", weight = 1f, start = 8, fillHeight = true) {
                    playLocal(phrase.cantoneseAudio, phrase.cantonese)
                }
            }
        }
    }

    private fun renderTravel() {
        val phrases = LocalContent.travel
        addSectionTitle("说目的地")
        addTravelCard("目的地", phrases[0])

        addSectionTitle("问公交、地铁和下车地点")
        val labels = listOf("公交路线", "地铁入口", "下车地点")
        for (index in 1..3) {
            addTravelCard(labels[index - 1], phrases[index])
        }

        addSecondaryButton(container, "对方回答：按住听普通话，播粤语") {
            openConversation("zh2yue", "对方回答")
        }
    }

    private fun addTravelCard(label: String, phrase: TravelPhrase) {
        val card = addPaperCard()
        addCardHeader(card, label, "出行问路")
        addBody(card, phrase.sentence)
        addPrimaryButton(card, phrase.title, R.drawable.ic_speaker_white) {
            playLocal(phrase.audio, phrase.sentence)
        }
    }

    private fun openConversation(direction: String, title: String) {
        startActivity(
            Intent(this, ConversationActivity::class.java)
                .putExtra(ConversationActivity.EXTRA_DIRECTION, direction)
                .putExtra(ConversationActivity.EXTRA_TITLE, title)
        )
    }

    private fun playLocal(audio: Int, sentence: String) {
        status.text = "正在播放：$sentence"
        player.playRaw(
            this,
            audio,
            onError = { status.text = it },
            onComplete = { status.text = "播放结束，再点一次可以重播。" },
        )
    }

    private fun addSectionTitle(text: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val marker = View(this).apply { setBackgroundColor(getColor(R.color.paper_accent)) }
        row.addView(marker, LinearLayout.LayoutParams(dp(4), dp(18)).apply { marginEnd = dp(8) })
        row.addView(
            TextView(this).apply {
                this.text = text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                setTextColor(getColor(R.color.paper_title))
                typeface = Typeface.DEFAULT_BOLD
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        container.addView(row, lp(top = 18, bottom = 10))
    }

    private fun addPaperCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = getDrawable(R.drawable.bg_paper_card)
            elevation = dp(1).toFloat()
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        container.addView(card, lp(bottom = 14))
        return card
    }

    private fun addCardHeader(card: LinearLayout, label: String, tag: String) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(
            TextView(this).apply {
                text = label
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                setTextColor(getColor(R.color.paper_title))
                typeface = Typeface.DEFAULT_BOLD
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        row.addView(
            TextView(this).apply {
                text = tag
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTextColor(getColor(R.color.paper_accent))
                background = getDrawable(R.drawable.bg_paper_tag)
                setPadding(dp(8), dp(3), dp(8), dp(3))
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(8) },
        )
        card.addView(row, lp(bottom = 4))
    }

    private fun addBody(card: LinearLayout, text: String) {
        card.addView(
            TextView(this).apply {
                this.text = text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                setTextColor(getColor(R.color.paper_text))
                setLineSpacing(dp(3).toFloat(), 1f)
            },
            lp(top = 8, bottom = 2),
        )
    }

    private fun addNote(text: String) {
        container.addView(
            TextView(this).apply {
                this.text = text
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setTextColor(getColor(R.color.paper_muted))
                setLineSpacing(dp(4).toFloat(), 1f)
            },
            lp(top = 6, bottom = 8),
        )
    }

    private fun addPrimaryButton(
        parent: LinearLayout,
        text: String,
        iconRes: Int? = null,
        action: () -> Unit,
    ) {
        val button = Button(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            setTextColor(getColor(R.color.paper_white))
            typeface = Typeface.DEFAULT_BOLD
            background = getDrawable(R.drawable.bg_paper_primary)
            minHeight = dp(56)
            minWidth = 0
            isAllCaps = false
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            stateListAnimator = null
            if (iconRes != null) {
                setCompoundDrawablesWithIntrinsicBounds(iconRes, 0, 0, 0)
                compoundDrawablePadding = dp(8)
            }
        }
        bindAction(button, text, promptFor(text)) { action() }
        parent.addView(button, lp(top = 12, bottom = 2))
    }

    private fun addSecondaryButton(
        parent: LinearLayout,
        text: String,
        weight: Float = 0f,
        start: Int = 0,
        fillHeight: Boolean = false,
        action: () -> Unit,
    ) {
        val button = Button(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextColor(getColor(R.color.paper_accent))
            typeface = Typeface.DEFAULT_BOLD
            background = getDrawable(R.drawable.bg_paper_secondary)
            minHeight = dp(50)
            minWidth = 0
            isAllCaps = false
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            stateListAnimator = null
        }
        bindAction(button, text, promptFor(text)) { action() }
        val params = if (weight > 0f) {
            lp(
                width = 0,
                height = if (fillHeight) LinearLayout.LayoutParams.MATCH_PARENT
                else LinearLayout.LayoutParams.WRAP_CONTENT,
                weight = weight,
                start = start,
                bottom = 2,
            )
        } else {
            lp(start = start, bottom = 2)
        }
        parent.addView(button, params)
    }

    private fun addDashedDivider(card: LinearLayout) {
        val divider = View(this).apply {
            background = getDrawable(R.drawable.bg_paper_dashed)
            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
        }
        card.addView(divider, lp(height = dp(2), top = 14, bottom = 10))
    }

    private fun lp(
        width: Int = LinearLayout.LayoutParams.MATCH_PARENT,
        height: Int = LinearLayout.LayoutParams.WRAP_CONTENT,
        weight: Float = 0f,
        start: Int = 0,
        top: Int = 0,
        end: Int = 0,
        bottom: Int = 0,
    ): LinearLayout.LayoutParams = LinearLayout.LayoutParams(width, height, weight).apply {
        marginStart = dp(start)
        topMargin = dp(top)
        marginEnd = dp(end)
        bottomMargin = dp(bottom)
    }

    private fun promptFor(label: String): Int = when (label) {
        "我哪里不舒服" -> R.raw.prompt_hospital_symptoms
        "头痛" -> R.raw.prompt_symptom_headache
        "头晕" -> R.raw.prompt_symptom_dizzy
        "胃痛" -> R.raw.prompt_symptom_stomach
        "胸闷" -> R.raw.prompt_symptom_chest
        "发烧" -> R.raw.prompt_symptom_fever
        "咳嗽" -> R.raw.prompt_symptom_cough
        "听普通话" -> R.raw.prompt_play_zh
        "听粤语" -> R.raw.prompt_play_yue
        "问价格" -> R.raw.prompt_shop_price
        "问名称" -> R.raw.prompt_shop_name
        "问数量和重量" -> R.raw.prompt_shop_weight
        "讲价" -> R.raw.prompt_shop_bargain
        "付款" -> R.raw.prompt_shop_pay
        "找零" -> R.raw.prompt_shop_change
        "我要去医院" -> R.raw.prompt_travel_hospital
        "问公交线路" -> R.raw.prompt_travel_bus
        "问地铁入口" -> R.raw.prompt_travel_metro
        "问在哪里下车" -> R.raw.prompt_travel_alight
        "找附近厕所" -> R.raw.prompt_travel_toilet
        "找附近医院" -> R.raw.prompt_travel_nearby_hospital
        "找附近派出所" -> R.raw.prompt_travel_police
        "听医生讲（普通话 → 粤语）", "对方回答：按住听普通话，播粤语" -> R.raw.prompt_zh_to_yue
        "我想告诉医生（粤语 → 普通话）" -> R.raw.prompt_yue_to_zh
        else -> R.raw.prompt_play_yue
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_SCENE = "scene"
        const val SCENE_HOSPITAL = "hospital"
        const val SCENE_SHOPPING = "shopping"
        const val SCENE_TRAVEL = "travel"
    }
}
