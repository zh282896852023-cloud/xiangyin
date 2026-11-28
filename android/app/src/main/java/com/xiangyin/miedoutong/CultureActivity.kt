package com.xiangyin.miedoutong

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * 广府文化与粤语：一次只展示一张文化卡。
 * 通栏照片铺满屏宽，文字内收；底部翻页栏固定可点，横滑与按钮共用同一页码状态。
 */
class CultureActivity : ModeActivity() {

    override val showModeBar: Boolean = false

    private lateinit var pager: CultureSwipeLayout
    private lateinit var dots: LinearLayout
    private lateinit var btnPrev: View
    private lateinit var btnNext: View
    private lateinit var tvPrev: TextView
    private lateinit var tvNext: TextView
    private lateinit var tvCounterCurrent: TextView
    private lateinit var tvCounterTotal: TextView
    private lateinit var tvPageTitle: TextView
    private lateinit var civicTab: TextView
    private lateinit var learnTab: TextView
    private val player = AudioPlayer()
    private var currentIndex = 0
    private var listenLabel: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_culture)
        PageChrome.applySystemBars(this, true)
        player.speechRate = Prefs.speechRate(this)
        bindChrome()

        pager = findViewById(R.id.culture_pager)
        pager.onSwipe = { delta -> showCard(currentIndex + delta) }

        currentIndex = savedInstanceState?.getInt(STATE_INDEX)
            ?.coerceIn(LocalContent.cultureCards.indices) ?: 0
        showCard(currentIndex)
    }

    private fun bindChrome() {
        val scale = Prefs.fontScale(this)
        findViewById<TextView>(R.id.tv_page_brand).text =
            ChineseConvert.apply(getString(R.string.app_name), Prefs.script(this))

        civicTab = findViewById(R.id.mode_civic)
        learnTab = findViewById(R.id.mode_learn)
        // 沿用统一模式切换：粤伴生活第一次轻点播提示，第二次执行。
        bindModeSwitch(civicTab, "civic") { refreshModeTabs() }
        bindModeSwitch(learnTab, "learn") { refreshModeTabs() }
        refreshModeTabs()

        findViewById<TextView>(R.id.tv_back_label).setTextSize(SP, 16f * scale)
        BackButton.bind(this, BackButton.Destination.UP, "返回")
        bindAction(findViewById(R.id.btn_back), "返回上一级", R.raw.prompt_back) { finish() }

        findViewById<TextView>(R.id.tv_offline_label).setTextSize(SP, 13f * scale)

        tvPageTitle = findViewById(R.id.tv_culture_page_title)
        tvPageTitle.setTextSize(SP, 26f * scale)
        tvCounterCurrent = findViewById(R.id.tv_culture_counter_current)
        tvCounterCurrent.setTextSize(SP, 30f * scale)
        tvCounterTotal = findViewById(R.id.tv_culture_counter_total)
        tvCounterTotal.setTextSize(SP, 14f * scale)

        btnPrev = findViewById(R.id.btn_culture_prev)
        btnNext = findViewById(R.id.btn_culture_next)
        tvPrev = findViewById(R.id.tv_culture_prev)
        tvNext = findViewById(R.id.tv_culture_next)
        dots = findViewById(R.id.culture_dots)
        btnPrev.setOnClickListener { showCard(currentIndex - 1) }
        btnNext.setOnClickListener { showCard(currentIndex + 1) }

        applyChromeColors()
    }

    private fun applyChromeColors() {
        val contrast = Prefs.highContrast(this)
        findViewById<View>(R.id.culture_root)
            .setBackgroundColor(if (contrast) Color.WHITE else getColor(R.color.xiguan_bg))
        tvPageTitle.setTextColor(if (contrast) Color.BLACK else getColor(R.color.xiguan_primary_dark))
        tvCounterCurrent.setTextColor(if (contrast) Color.BLACK else getColor(R.color.xiguan_primary))
        tvCounterTotal.setTextColor(
            if (contrast) Color.parseColor("#222222") else getColor(R.color.xiguan_muted)
        )
    }

    private fun refreshModeTabs() {
        val learn = Prefs.mode(this) == "learn"
        styleModeTab(civicTab, !learn, "粤伴生活")
        styleModeTab(learnTab, learn, "粤学模式")
        civicTab.contentDescription = if (learn) "切换到粤伴生活" else "粤伴生活，当前模式"
        learnTab.contentDescription = if (learn) "粤学模式，当前模式" else "切换到粤学模式"
    }

    private fun styleModeTab(tab: TextView, selected: Boolean, label: String) {
        tab.text = ChineseConvert.apply(label, Prefs.script(this))
        val contrast = Prefs.highContrast(this)
        tab.background = when {
            !selected -> null
            contrast -> Theme.rect(this, Color.BLACK, 18)
            else -> getDrawable(R.drawable.bg_xiguan_pill_selected)
        }
        tab.setTextColor(
            when {
                contrast && selected -> Color.WHITE
                contrast -> Color.BLACK
                selected -> getColor(R.color.xiguan_card)
                else -> getColor(R.color.xiguan_text)
            }
        )
        tab.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        tab.isSelected = selected
    }

    private fun showCard(index: Int) {
        val cards = LocalContent.cultureCards
        if (index !in cards.indices) return
        // 翻页前结束上一张的播报，避免新卡出现后仍在读旧内容。
        player.stop()
        listenLabel = null
        currentIndex = index

        pager.removeAllViews()
        val cardView = layoutInflater.inflate(R.layout.item_culture_card, pager, false)
        pager.addView(
            cardView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        bindCard(cardView, cards[index], index)
        updateCounter()
        updatePagerBar()
        Lang.apply(pager)
        pager.announceForAccessibility("第 ${index + 1} 张，共 ${cards.size} 张：${cards[index].title}")
    }

    private fun bindCard(root: View, card: CultureCard, index: Int) {
        val scale = Prefs.fontScale(this)
        val contrast = Prefs.highContrast(this)

        root.findViewById<TextView>(R.id.tv_culture_card_title).apply {
            text = card.title
            setTextSize(SP, 34f * scale)
            if (contrast) setTextColor(Color.BLACK)
        }
        root.findViewById<TextView>(R.id.tv_culture_card_intro).apply {
            text = card.intro
            setTextSize(SP, 17f * scale)
            if (contrast) setTextColor(Color.BLACK)
        }

        val photo = root.findViewById<ImageView>(R.id.iv_culture_photo)
        photo.setImageResource(card.image)
        photo.contentDescription = card.caption
        photo.post {
            val width = if (pager.width > 0) pager.width else resources.displayMetrics.widthPixels
            val params = photo.layoutParams
            params.height = width * 3 / 4
            photo.layoutParams = params
        }

        val listen = root.findViewById<View>(R.id.btn_culture_listen)
        val label = root.findViewById<TextView>(R.id.tv_culture_listen_label)
        label.setTextSize(SP, 15f * scale)
        listenLabel = label
        if (contrast) listen.background = Theme.rect(this, Color.BLACK, 4)
        if (card.audio != 0) {
            bindAction(listen, "听粤语：${card.phrase}", R.raw.prompt_play_yue) {
                playCard(card, label)
            }
        } else {
            listen.isEnabled = false
            listen.alpha = 0.5f
            listen.contentDescription = "本张暂无粤语录音"
        }

        root.findViewById<TextView>(R.id.tv_culture_detail_label).apply {
            setTextSize(SP, 15f * scale)
            if (contrast) setTextColor(Color.BLACK)
        }
        root.findViewById<ImageView>(R.id.iv_culture_detail_arrow).imageTintList =
            if (contrast) ColorStateList.valueOf(Color.BLACK) else null

        val prompts = intArrayOf(
            R.raw.prompt_culture_tea,
            R.raw.prompt_culture_politeness,
            R.raw.prompt_culture_opera,
            R.raw.prompt_culture_architecture,
        )
        bindAction(
            root.findViewById(R.id.btn_culture_detail),
            "${card.title}，查看详情",
            prompts.getOrElse(index) { R.raw.prompt_culture },
        ) {
            startActivity(
                Intent(this, CultureDetailActivity::class.java)
                    .putExtra(CultureDetailActivity.EXTRA_INDEX, currentIndex)
            )
        }
    }

    private fun playCard(card: CultureCard, label: TextView) {
        if (player.isPlayingNow()) player.stop()
        label.text = "正在播放"
        player.playRaw(
            this,
            card.audio,
            onError = { label.text = "无法播放" },
            onComplete = { label.text = "听粤语" },
            onStarted = { label.text = "正在播放" },
        )
    }

    private fun updateCounter() {
        val cards = LocalContent.cultureCards
        val current = (currentIndex + 1).toString().padStart(2, '0')
        tvCounterCurrent.text = current
        tvCounterTotal.text = "/ ${cards.size.toString().padStart(2, '0')}"
        tvCounterCurrent.contentDescription = "第 ${currentIndex + 1} 张，共 ${cards.size} 张"
    }

    private fun updatePagerBar() {
        val cards = LocalContent.cultureCards
        val contrast = Prefs.highContrast(this)
        val active = if (contrast) Color.BLACK else getColor(R.color.xiguan_primary)
        val inactive = if (contrast) Color.parseColor("#BBBBBB") else getColor(R.color.xiguan_border)
        val disabled = if (contrast) Color.parseColor("#999999") else getColor(R.color.xiguan_border)

        val hasPrev = currentIndex > 0
        val hasNext = currentIndex < cards.lastIndex
        tvPrev.setTextColor(if (hasPrev) active else disabled)
        tvNext.setTextColor(if (hasNext) active else disabled)
        btnPrev.isEnabled = hasPrev
        btnNext.isEnabled = hasNext
        btnPrev.alpha = if (hasPrev) 1f else 0.55f
        btnNext.alpha = if (hasNext) 1f else 0.55f
        btnPrev.contentDescription =
            if (hasPrev) "上一张：${cards[currentIndex - 1].title}" else "已经是第一张"
        btnNext.contentDescription =
            if (hasNext) "下一张：${cards[currentIndex + 1].title}" else "已经是最后一张"

        dots.removeAllViews()
        dots.contentDescription = "第 ${currentIndex + 1} 张，共 ${cards.size} 张"
        cards.indices.forEach { index ->
            val selected = index == currentIndex
            val dot = View(this).apply {
                setBackgroundResource(
                    if (selected) R.drawable.bg_culture_dot_active else R.drawable.bg_culture_dot
                )
                backgroundTintList = ColorStateList.valueOf(if (selected) active else inactive)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            dots.addView(
                dot,
                LinearLayout.LayoutParams(
                    dp(if (selected) 18 else 6),
                    dp(if (selected) 4 else 6),
                ).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    marginStart = dp(4)
                    marginEnd = dp(4)
                },
            )
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_INDEX, currentIndex)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        player.stop()
        listenLabel?.text = "听粤语"
        super.onStop()
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }

    override fun onModeChanged(mode: String) {
        refreshModeTabs()
        BackButton.bind(this, BackButton.Destination.UP, "返回")
    }

    companion object {
        private const val STATE_INDEX = "culture_card_index"
        private const val SP = TypedValue.COMPLEX_UNIT_SP
    }
}

/** 横滑时拦截并取消子控件点击，竖向滚动仍由卡片内部的 ScrollView 处理。 */
class CultureSwipeLayout @JvmOverloads constructor(
    context: android.content.Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {

    var onSwipe: ((Int) -> Unit)? = null
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var swiping = false

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swiping && isHorizontalDrag(event)) {
                    swiping = true
                    return true
                }
            }
        }
        return false
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                swiping = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!swiping && isHorizontalDrag(event)) swiping = true
            }
            MotionEvent.ACTION_UP -> {
                if (swiping) {
                    val distance = event.x - downX
                    swiping = false
                    if (abs(distance) > width * 0.16f) {
                        onSwipe?.invoke(if (distance < 0) 1 else -1)
                    }
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> {
                swiping = false
                return true
            }
        }
        return swiping || super.onTouchEvent(event)
    }

    private fun isHorizontalDrag(event: MotionEvent): Boolean {
        val dx = abs(event.x - downX)
        val dy = abs(event.y - downY)
        return dx > touchSlop && dx > dy
    }
}
