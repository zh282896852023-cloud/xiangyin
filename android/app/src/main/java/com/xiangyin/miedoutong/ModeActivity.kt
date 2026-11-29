package com.xiangyin.miedoutong

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** 全局模式栏与粤伴生活二次确认；所有 App 页面共用。 */
abstract class ModeActivity : Activity() {

    /** 页面若已自带品牌栏和模式切换（首页、生活帮手四页），可关掉全局模式栏避免重复。 */
    protected open val showModeBar: Boolean = true

    private data class PendingAction(
        val view: View,
        val textView: TextView?,
        val originalText: CharSequence?,
        val originalDescription: CharSequence?,
    )

    private var pendingAction: PendingAction? = null
    private var confirmationStatus: TextView? = null
    private var civicButton: TextView? = null
    private var learnButton: TextView? = null
    private var lastMode: String? = null
    private val langHandler = Handler(Looper.getMainLooper())
    private val langTick = object : Runnable {
        override fun run() {
            Lang.apply(window.decorView)
            langHandler.postDelayed(this, 400)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastMode = Prefs.mode(this)
    }

    override fun setContentView(layoutResID: Int) {
        val content = layoutInflater.inflate(layoutResID, null, false)
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.app_background))
        }
        if (showModeBar) wrapper.addView(buildModeBar())
        wrapper.addView(
            content,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )
        super.setContentView(wrapper)
        refreshModeBar()
        Lang.apply(wrapper)
    }

    private fun buildModeBar(): View {
        val scale = Prefs.fontScale(this)
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(getColor(R.color.app_surface))
            setPadding(dp(12), dp(6), dp(12), dp(4))
        }
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        bar.addView(
            row,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        // 左上角统一品牌：小羊 Logo + 咩都通（与首页及各功能页品牌栏保持一致）。
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.logo_miedutong_sheep_online)
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        row.addView(logo, LinearLayout.LayoutParams(dp(34), LinearLayout.LayoutParams.WRAP_CONTENT))
        val brand = TextView(this).apply {
            text = ChineseConvert.apply(getString(R.string.app_name), Prefs.script(this@ModeActivity))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * scale)
            setTextColor(getColor(R.color.app_primary_dark))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            setPadding(dp(7), 0, 0, 0)
        }
        row.addView(
            brand,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        row.addView(
            View(this),
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
        )
        val civic = modeButton("粤伴生活", 15f * scale)
        val learn = modeButton("粤学模式", 15f * scale)
        civicButton = civic
        learnButton = learn
        row.addView(civic)
        row.addView(
            learn,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { marginStart = dp(8) },
        )
        bindAction(civic, "粤伴生活", R.raw.prompt_mode_civic) { setAppMode("civic") }
        bindAction(learn, "粤学模式", R.raw.prompt_mode_learn) { setAppMode("learn") }

        val status = TextView(this).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
            setTextColor(getColor(R.color.app_primary_dark))
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            gravity = Gravity.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            visibility = View.INVISIBLE
            setPadding(dp(4), dp(5), dp(4), dp(2))
        }
        confirmationStatus = status
        bar.addView(status)
        return bar
    }

    private fun modeButton(label: String, textSize: Float): TextView = TextView(this).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, textSize)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        minHeight = dp(44)
        setPadding(dp(14), dp(7), dp(14), dp(7))
        isClickable = true
        isFocusable = true
    }

    private fun setAppMode(mode: String) {
        clearPendingAction()
        PromptAudio.stop()
        Prefs.setMode(this, mode)
        lastMode = mode
        refreshModeBar()
        onModeChanged(mode)
    }

    private fun refreshModeBar() {
        val civic = Prefs.mode(this) == "civic"
        val normal = if (Prefs.highContrast(this)) Color.BLACK else getColor(R.color.app_primary)
        civicButton?.apply {
            setBackgroundResource(if (civic) R.drawable.bg_mode_selected else 0)
            setTextColor(if (civic) Color.WHITE else normal)
            contentDescription = modeDescription("粤伴生活", civic)
        }
        learnButton?.apply {
            setBackgroundResource(if (civic) 0 else R.drawable.bg_mode_selected)
            setTextColor(if (civic) normal else Color.WHITE)
            contentDescription = modeDescription("粤学模式", !civic)
        }
    }

    private fun modeDescription(label: String, selected: Boolean): String {
        val state = if (selected) "当前模式" else "点击切换"
        val rule = if (Prefs.mode(this) == "civic") "第一次点击播放粤语提示，第二次点击确认" else "点击立即执行"
        return "$label，$state，$rule"
    }

    /** 普通按钮、卡片、底部导航和无障碍 performClick 统一走这里。 */
    protected fun bindAction(
        view: View,
        label: String,
        promptAudio: Int,
        action: () -> Unit,
    ) {
        view.contentDescription = "$label。粤伴生活需两次点击，粤学模式点一次"
        view.setOnClickListener {
            if (confirmAction(view, label, promptAudio)) action()
        }
    }

    /** 返回 true 才执行原功能；第一次点击只显示确认状态并播放粤语提示。 */
    protected fun confirmAction(
        view: View,
        label: String,
        promptAudio: Int,
        showButtonConfirmation: Boolean = true,
    ): Boolean {
        if (Prefs.mode(this) == "learn") {
            clearPendingAction()
            return true
        }
        if (pendingAction?.view === view) {
            clearPendingAction()
            return true
        }
        clearPendingAction()
        val textView = if (showButtonConfirmation) findTextView(view) else null
        pendingAction = PendingAction(
            view = view,
            textView = textView,
            originalText = textView?.text,
            originalDescription = view.contentDescription,
        )
        textView?.let { it.text = "${it.text}\n再次点击确认" }
        view.contentDescription = "$label，再次点击确认"
        view.announceForAccessibility("$label，再次点击确认")
        showConfirmation("再次点击确认：$label")
        PromptAudio.play(this, promptAudio, label) {
            showConfirmation("提示音暂不可用：$label。再次点击确认仍可执行。")
        }
        return false
    }

    protected fun isPendingAction(view: View): Boolean = pendingAction?.view === view

    /** 开始录音前调用，确保手机不会把按钮提示音录进去。 */
    protected fun stopPromptAudio() {
        PromptAudio.stop()
    }

    protected fun clearPendingAction() {
        pendingAction?.let { pending ->
            pending.textView?.text = pending.originalText
            pending.view.contentDescription = pending.originalDescription
        }
        pendingAction = null
        confirmationStatus?.visibility = View.INVISIBLE
        PromptAudio.stop()
    }

    private fun showConfirmation(message: String) {
        confirmationStatus?.apply {
            text = message
            visibility = View.VISIBLE
            announceForAccessibility(message)
        }
    }

    private fun findTextView(view: View): TextView? {
        if (view is TextView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findTextView(view.getChildAt(index))?.let { return it }
            }
        }
        return null
    }

    protected open fun onModeChanged(mode: String) = Unit

    override fun onResume() {
        super.onResume()
        val mode = Prefs.mode(this)
        if (lastMode != mode) {
            clearPendingAction()
            lastMode = mode
            onModeChanged(mode)
        }
        refreshModeBar()
        Lang.apply(window.decorView)
    }

    override fun onStart() {
        super.onStart()
        langHandler.removeCallbacks(langTick)
        langHandler.post(langTick)
    }

    override fun onStop() {
        langHandler.removeCallbacks(langTick)
        clearPendingAction()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        clearPendingAction()
        super.onBackPressed()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}

/** 提示音与业务音频分开，换按钮或换模式可准确停止提示音。 */
private object PromptAudio {
    private val player = AudioPlayer()
    private val missing = mutableSetOf<String>()

    fun play(activity: Activity, audio: Int, label: String, onUnavailable: () -> Unit) {
        player.stop()
        player.speechRate = Prefs.speechRate(activity)
        player.playRaw(
            activity,
            audio,
            onError = {
                if (missing.add(label)) Log.w("ModePrompt", "缺少粤语提示音：$label")
                onUnavailable()
            },
        )
    }

    fun stop() = player.stop()
}
