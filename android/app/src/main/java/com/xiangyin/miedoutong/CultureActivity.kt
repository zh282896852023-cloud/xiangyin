package com.xiangyin.miedoutong

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.os.Bundle
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.abs

/** 广府文化与粤语：单页横滑文化卡，文字和图片都可进入当前卡详情。 */
class CultureActivity : ModeActivity() {

    private lateinit var pager: CultureSwipeLayout
    private lateinit var tvCounter: TextView
    private val player = AudioPlayer()
    private var currentIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_culture)
        BackButton.bind(this, BackButton.Destination.UP, "返回")
        pager = findViewById(R.id.culture_pager)
        tvCounter = findViewById(R.id.tv_culture_counter)
        player.speechRate = Prefs.speechRate(this)

        val scale = Prefs.fontScale(this)
        findViewById<TextView>(R.id.tv_back_label).setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        findViewById<TextView>(R.id.tv_culture_page_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f * scale)
        findViewById<TextView>(R.id.tv_culture_page_intro).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        findViewById<TextView>(R.id.tv_culture_swipe_hint).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        tvCounter.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * scale)
        bindAction(findViewById(R.id.btn_back), "返回", R.raw.prompt_back) { finish() }

        pager.onSwipe = { delta -> showCard(currentIndex + delta) }
        currentIndex = savedInstanceState?.getInt(STATE_INDEX)
            ?.coerceIn(LocalContent.cultureCards.indices) ?: 0
        showCard(currentIndex)
    }

    private fun showCard(index: Int) {
        val cards = LocalContent.cultureCards
        if (index !in cards.indices) return
        if (player.isPlayingNow()) player.stop()
        currentIndex = index
        tvCounter.text = "${index + 1} / ${cards.size}"
        tvCounter.contentDescription = "第 ${index + 1} 张，共 ${cards.size} 张"
        pager.removeAllViews()
        pager.addView(
            createCard(cards[index], index),
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ),
        )
        Lang.apply(pager)
    }

    private fun createCard(card: CultureCard, index: Int): ScrollView {
        val scale = Prefs.fontScale(this)
        val cardView = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundResource(R.drawable.bg_card)
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.TOP
            setPadding(dp(16), dp(16), dp(16), dp(16))
        }
        cardView.addView(
            row,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )

        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        row.addView(
            textColumn,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.08f).apply {
            marginEnd = dp(12)
            },
        )
        addText(textColumn, card.title, 22f * scale, bold = true, color = R.color.app_primary)
        addText(textColumn, card.intro, 16f * scale, color = R.color.app_text, topMargin = 8)
        if (card.audio != 0) {
            val play = Button(this).apply {
                text = "听粤语"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
                setTextColor(getColor(R.color.app_primary))
                typeface = Typeface.DEFAULT_BOLD
                setBackgroundResource(R.drawable.bg_button_secondary)
                minHeight = dp(50)
                isAllCaps = false
            }
            textColumn.addView(
                play,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { topMargin = dp(12) },
            )
            bindAction(play, "听粤语：${card.phrase}", R.raw.prompt_play_yue) {
                player.playRaw(this, card.audio, onError = { message -> play.text = message })
            }
        }

        val image = ImageView(this).apply {
            setImageResource(card.image)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        row.addView(
            image,
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.92f),
        )

        val prompts = intArrayOf(
            R.raw.prompt_culture_tea,
            R.raw.prompt_culture_politeness,
            R.raw.prompt_culture_opera,
            R.raw.prompt_culture_architecture,
        )
        val openDetail = {
            startActivity(
                Intent(this, CultureDetailActivity::class.java)
                    .putExtra(CultureDetailActivity.EXTRA_INDEX, index)
            )
        }
        bindAction(textColumn, "${card.title}，查看详情", prompts[index]) { openDetail() }
        bindAction(image, "${card.title}图片，查看详情", prompts[index]) { openDetail() }
        return cardView
    }

    private fun addText(
        parent: LinearLayout,
        text: String,
        size: Float,
        bold: Boolean = false,
        color: Int,
        topMargin: Int = 0,
    ): TextView {
        val view = TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            setTextColor(getColor(color))
            if (bold) typeface = Typeface.DEFAULT_BOLD
        }
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply { this.topMargin = dp(topMargin) }
        parent.addView(view, params)
        return view
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt(STATE_INDEX, currentIndex)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        if (player.isPlayingNow()) player.stop()
        super.onStop()
    }

    override fun onModeChanged(mode: String) {
        BackButton.bind(this, BackButton.Destination.UP, "返回")
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }

    companion object {
        private const val STATE_INDEX = "culture_card_index"
    }
}

/** 横滑时拦截并取消子控件点击，竖向滚动仍由卡片内部的 ScrollView 处理。 */
class CultureSwipeLayout @JvmOverloads constructor(
    context: Context,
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
