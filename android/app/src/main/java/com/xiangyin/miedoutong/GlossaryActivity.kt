package com.xiangyin.miedoutong

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** 本地粤语梗百科：文字和音频均随包，离线可查、可听；西关骑楼纸质卡片排版。 */
class GlossaryActivity : ModeActivity() {

    override val showModeBar: Boolean = false

    private val player = AudioPlayer()
    private lateinit var status: TextView
    private var currentPlayLabel: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_glossary)
        PageChrome.bindHeader(
            this,
            "西关乡音",
            "粤语梗百科",
            "学会意思，也要看场合、看对象。首批 7 条文字与粤拼待成员 4 校对。",
            xiguan = true,
            backLabel = "返回首页",
        )
        PageChrome.bindBottomNav(this, 0)
        player.speechRate = Prefs.speechRate(this)
        status = findViewById(R.id.tv_glossary_status)

        bindAction(findViewById(R.id.btn_back), "返回首页", R.raw.prompt_back) { finish() }
        renderEntries()
        PageChrome.applyTextPreferences(this, findViewById(android.R.id.content))
    }

    private fun renderEntries() {
        val container = findViewById<LinearLayout>(R.id.glossary_content)
        val contrast = Prefs.highContrast(this)
        val cardBg = if (contrast) Color.WHITE else getColor(R.color.xiguan_card)
        val border = if (contrast) Color.BLACK else getColor(R.color.xiguan_border)
        val primary = if (contrast) Color.BLACK else getColor(R.color.xiguan_primary)
        val titleColor = if (contrast) Color.BLACK else getColor(R.color.xiguan_primary_dark)
        val textColor = if (contrast) Color.BLACK else getColor(R.color.xiguan_text)
        val muted = if (contrast) Color.parseColor("#222222") else getColor(R.color.xiguan_muted)
        val divider = if (contrast) Color.parseColor("#BBBBBB") else getColor(R.color.xiguan_divider)
        if (contrast) findViewById<View>(R.id.glossary_root).setBackgroundColor(Color.WHITE)

        val showJyutping = Prefs.showJyutping(this)
        LocalContent.glossary.forEach { entry ->
            container.addView(
                buildCard(entry, cardBg, border, primary, titleColor, textColor, muted, divider, showJyutping)
            )
        }
    }

    @Suppress("LongParameterList")
    private fun buildCard(
        entry: GlossaryEntry,
        cardBg: Int,
        border: Int,
        primary: Int,
        titleColor: Int,
        textColor: Int,
        muted: Int,
        divider: Int,
        showJyutping: Boolean,
    ): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = Theme.rectStroke(this@GlossaryActivity, cardBg, border, 1, 4)
            clipToOutline = true
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(14) }
        }

        val strip = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(3))
            setBackgroundResource(R.drawable.bg_xiguan_strip)
            if (border == Color.BLACK) background = Theme.rect(this@GlossaryActivity, Color.BLACK, 0)
        }
        card.addView(strip)

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(6))
        }
        card.addView(body)

        // 卡片小标题：左侧书本图标 + 页面名，右侧分类
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        body.addView(header)
        header.addView(
            ImageView(this).apply {
                setImageResource(R.drawable.ic_tab_book)
                imageTintList = ColorStateList.valueOf(primary)
                contentDescription = null
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            },
            LinearLayout.LayoutParams(dp(18), dp(18)),
        )
        header.addView(
            textView("粤语梗百科", 12f, primary, bold = true).apply {
                letterSpacing = 0.04f
                setPadding(dp(6), 0, 0, 0)
            },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        header.addView(textView("词条", 12f, muted, bold = false))

        body.addView(textView(entry.term, 26f, titleColor, bold = true, topMarginDp = 10))
        if (showJyutping) {
            body.addView(textView(entry.jyutping, 14f, primary, bold = false, topMarginDp = 4))
        }
        body.addView(
            textView(
                "普通话释义：${entry.meaning}", 17f, textColor, bold = false,
                topMarginDp = if (showJyutping) 12 else 8,
            )
        )
        body.addView(textView("适合跟谁说：${entry.suitable}", 15f, textColor, bold = false, topMarginDp = 8))
        body.addView(textView("场景与语气：${entry.scene}", 14f, muted, bold = false, topMarginDp = 6))
        body.addView(textView("粤语例句：${entry.example}", 16f, primary, bold = false, topMarginDp = 8))

        val line = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)).apply {
                topMargin = dp(14)
            }
            setBackgroundColor(divider)
        }
        body.addView(line)

        val playRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
            isClickable = true
            isFocusable = true
            val out = TypedValue()
            theme.resolveAttribute(android.R.attr.selectableItemBackground, out, true)
            setBackgroundResource(out.resourceId)
        }
        val playIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_speaker_green)
            imageTintList = ColorStateList.valueOf(primary)
            contentDescription = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        playRow.addView(playIcon, LinearLayout.LayoutParams(dp(20), dp(20)))
        val playLabel = textView("播放粤语", 15f, primary, bold = true).apply {
            setPadding(dp(8), dp(12), 0, dp(12))
        }
        playRow.addView(playLabel, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        body.addView(playRow)

        bindAction(playRow, "播放粤语：${entry.term}", R.raw.prompt_play_yue) {
            playEntry(entry, playLabel)
        }
        return card
    }

    private fun playEntry(entry: GlossaryEntry, label: TextView) {
        currentPlayLabel?.let { previous ->
            if (previous !== label) previous.text = "播放粤语"
        }
        currentPlayLabel = label
        label.text = "正在准备…"
        status.text = "正在准备「${entry.term}」的发音……"
        player.playRaw(
            this,
            entry.audio,
            onError = { message ->
                label.text = "播放粤语"
                status.text = message
            },
            onComplete = {
                label.text = "播放粤语"
                status.text = "「${entry.term}」播放结束，可再次播放。"
            },
            onStarted = {
                label.text = "正在播放"
                status.text = if (Prefs.showJyutping(this)) {
                    "正在播放：${entry.term} · ${entry.jyutping}"
                } else {
                    "正在播放：${entry.term}"
                }
            },
        )
    }

    private fun textView(
        value: String,
        sizeSp: Float,
        color: Int,
        bold: Boolean,
        topMarginDp: Int = 0,
    ): TextView = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(dp(2).toFloat(), 1f)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = dp(topMarginDp) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onModeChanged(mode: String) {
        PageChrome.refresh(this, "西关乡音", xiguan = true, backLabel = "返回首页")
    }

    override fun onStop() {
        if (player.isPlayingNow()) {
            player.stop()
            currentPlayLabel?.text = "播放粤语"
            if (::status.isInitialized) status.text = "播放已停止，点「播放粤语」可重新播放。"
        }
        super.onStop()
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }
}
