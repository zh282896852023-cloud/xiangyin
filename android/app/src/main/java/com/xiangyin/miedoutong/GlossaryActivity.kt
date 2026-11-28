package com.xiangyin.miedoutong

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** 本地粤语梗百科：文字和音频均随包，离线可查、可听。 */
class GlossaryActivity : ModeActivity() {

    private val player = AudioPlayer()
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_life_scene)
        player.speechRate = Prefs.speechRate(this)

        bindAction(findViewById(R.id.btn_back), "返回", R.raw.prompt_back) { finish() }
        PageChrome.bindHeader(
            this,
            "粤学",
            "粤语梗百科",
            "学会意思，也要看场合、看对象。首批 7 条文字与粤拼待成员 4 校对。",
        )
        status = findViewById(R.id.tv_scene_status)
        status.text = "全部词条可离线查看，点「播放粤语」听发音。"
        renderEntries()
        PageChrome.applyTextPreferences(this, findViewById(android.R.id.content))
    }

    private fun renderEntries() {
        val container = findViewById<LinearLayout>(R.id.scene_content)
        val scale = Prefs.fontScale(this)
        val contrast = Prefs.highContrast(this)
        val strong = if (contrast) Color.BLACK else getColor(R.color.app_text)
        val muted = if (contrast) Color.parseColor("#222222") else getColor(R.color.app_muted)
        val primary = if (contrast) Color.BLACK else getColor(R.color.app_primary)

        LocalContent.glossary.forEach { entry ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
                setPadding(dp(16), dp(16), dp(16), dp(16))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(12) }
            }
            card.addText(entry.term, 24f * scale, strong, true)
            if (Prefs.showJyutping(this)) {
                card.addText(entry.jyutping, 15f * scale, primary, false, 4)
            }
            card.addText("普通话释义：${entry.meaning}", 18f * scale, strong, false, 12)
            card.addText("适合跟谁说：${entry.suitable}", 16f * scale, strong, true, 10)
            card.addText("场景与语气：${entry.scene}", 15f * scale, muted, false, 8)
            card.addText("粤语例句：${entry.example}", 17f * scale, primary, false, 10)

            val play = Button(this).apply {
                text = "播放粤语"
                isAllCaps = false
                minHeight = dp(48)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
                setTextColor(primary)
                setBackgroundResource(R.drawable.bg_button_secondary)
                setPadding(dp(18), dp(6), dp(18), dp(6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(12) }
            }
            bindAction(play, "播放粤语：${entry.term}", R.raw.prompt_play_yue) {
                status.text = "正在准备「${entry.term}」的发音……"
                player.playRaw(
                    this,
                    entry.audio,
                    onError = { message -> status.text = message },
                    onComplete = { status.text = "「${entry.term}」播放结束。" },
                    onStarted = {
                        status.text = if (Prefs.showJyutping(this)) {
                            "正在播放：${entry.term} · ${entry.jyutping}"
                        } else {
                            "正在播放：${entry.term}"
                        }
                    },
                )
            }
            card.addView(play)
            container.addView(card)
        }
    }

    private fun LinearLayout.addText(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean,
        topMarginDp: Int = 0,
    ) {
        val view = TextView(this@GlossaryActivity).apply {
            text = value
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(color)
            if (bold) typeface = Typeface.DEFAULT_BOLD
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(topMarginDp) }
        }
        addView(view)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onStop() {
        if (player.isPlayingNow()) {
            player.stop()
            status.text = "播放已停止，返回页面后可重新播放。"
        }
        super.onStop()
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }
}
