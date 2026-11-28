package com.xiangyin.miedoutong

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** 医院沟通、买菜购物、出行问路共用本地语音与双向翻译入口。 */
class LifeSceneActivity : ModeActivity() {

    private lateinit var container: LinearLayout
    private lateinit var status: TextView
    private val player = AudioPlayer()
    private var scale = 1f

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_life_scene)
        container = findViewById(R.id.scene_content)
        status = findViewById(R.id.tv_scene_status)
        scale = Prefs.fontScale(this)
        player.speechRate = Prefs.speechRate(this)
        bindAction(findViewById(R.id.btn_back), "返回首页", R.raw.prompt_back) { finish() }

        val title = findViewById<TextView>(R.id.tv_scene_title)
        val subtitle = findViewById<TextView>(R.id.tv_scene_subtitle)
        when (intent.getStringExtra(EXTRA_SCENE)) {
            SCENE_HOSPITAL -> {
                title.text = "医院沟通"
                subtitle.text = "只用于就医沟通，不做诊断或用药建议。药名、剂量和否定词请按原话核对。"
                renderHospital()
            }
            SCENE_SHOPPING -> {
                title.text = "买菜购物"
                subtitle.text = "点大按钮直接播普通话，也可以听粤语。金额、斤和公斤请以画面文字为准。"
                renderShopping()
            }
            SCENE_TRAVEL -> {
                title.text = "出行问路"
                subtitle.text = "点一句立即播放普通话；对方回答时，可用下方双向翻译。"
                renderTravel()
            }
            else -> {
                finish()
                return
            }
        }
    }

    private fun renderHospital() {
        val symptoms = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        addButton(container, "我哪里不舒服") {
            symptoms.visibility = if (symptoms.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            status.text = "点一个症状，立即用普通话告诉医生。"
        }
        container.addView(symptoms, contentParams())
        LocalContent.symptoms.forEach { symptom ->
            addButton(symptoms, symptom.label, secondary = true) {
                playLocal(symptom.audio, symptom.sentence)
            }
        }
        addButton(container, "听医生讲（普通话 → 粤语）") {
            openConversation("zh2yue", "听医生讲")
        }
        addButton(container, "我想告诉医生（粤语 → 普通话）") {
            openConversation("yue2zh", "我想告诉医生")
        }
        addText(
            container,
            "翻译页会保留原话和译文供双方核对。这里不解释病情，不修改药名、剂量或否定词。",
            14,
        )
    }

    private fun renderShopping() {
        LocalContent.shopping.forEach { phrase ->
            val card = addCard()
            addButton(card, phrase.title) {
                playLocal(phrase.mandarinAudio, phrase.mandarin)
            }
            addText(card, "普通话：${phrase.mandarin}", 16)
            addText(card, "粤语：${phrase.cantonese}", 16)
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            card.addView(row, contentParams())
            addButton(row, "听普通话", secondary = true, weight = 1f) {
                playLocal(phrase.mandarinAudio, phrase.mandarin)
            }
            addButton(row, "听粤语", secondary = true, weight = 1f) {
                playLocal(phrase.cantoneseAudio, phrase.cantonese)
            }
        }
    }

    private fun renderTravel() {
        LocalContent.travel.forEachIndexed { index, phrase ->
            when (index) {
                0 -> addText(container, "说目的地", 18, bold = true)
                1 -> addText(container, "问公交、地铁和下车地点", 18, bold = true)
                4 -> addText(container, "找附近地点", 18, bold = true)
            }
            val card = addCard()
            addButton(card, phrase.title) {
                playLocal(phrase.audio, phrase.sentence)
            }
            addText(card, phrase.sentence, 17)
        }
        addButton(container, "对方回答：按住听普通话，播粤语") {
            openConversation("zh2yue", "对方回答")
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

    private fun addCard(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(14), dp(14), dp(14), dp(14))
        }
        container.addView(card, contentParams())
        return card
    }

    private fun addText(parent: LinearLayout, text: String, size: Int, bold: Boolean = false) {
        val view = TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size * scale)
            setTextColor(getColor(R.color.app_text))
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
        parent.addView(view, contentParams())
    }

    private fun addButton(
        parent: LinearLayout,
        text: String,
        secondary: Boolean = false,
        weight: Float = 0f,
        action: () -> Unit,
    ) {
        val button = Button(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, (if (secondary) 16f else 20f) * scale)
            setTextColor(if (secondary) getColor(R.color.app_primary) else Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setBackgroundResource(if (secondary) R.drawable.bg_button_secondary else R.drawable.bg_button_primary)
            minHeight = dp(if (secondary) 50 else 64)
            isAllCaps = false
        }
        bindAction(button, text, promptFor(text)) { action() }
        val params = if (weight > 0f) {
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, weight)
        } else {
            contentParams()
        }
        params.bottomMargin = dp(10)
        if (weight > 0f) params.marginEnd = dp(6)
        parent.addView(button, params)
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

    private fun contentParams() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT,
    ).apply { bottomMargin = dp(10) }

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
