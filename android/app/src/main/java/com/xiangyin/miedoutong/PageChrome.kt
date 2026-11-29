package com.xiangyin.miedoutong

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView

/**
 * 生活帮手四个场景页共用的纸张风顶栏与排版适配。
 * 颜色统一走 colors.xml 的 paper_*，不在各页面重复写色值。
 */
object PageChrome {

    /** 绑定品牌栏、模式切换、眉题、标题与说明。section 例：「通知」「就医」「社交翻译」「西关乡音」。 */
    fun bindHeader(
        activity: Activity,
        section: String,
        title: String,
        subtitle: String,
        xiguan: Boolean = false,
        backLabel: String? = null,
    ) {
        applySystemBars(activity, xiguan)

        activity.findViewById<TextView>(R.id.tv_page_brand).text =
            ChineseConvert.apply(activity.getString(R.string.app_name), Prefs.script(activity))

        val civicTab = activity.findViewById<TextView>(R.id.mode_civic)
        val learnTab = activity.findViewById<TextView>(R.id.mode_learn)
        civicTab.text = display(activity, "粤伴生活")
        learnTab.text = display(activity, "粤学模式")
        if (activity is ModeActivity) {
            // 沿用已修好的模式切换：粤伴生活第一次轻点播提示，第二次执行。
            activity.bindModeSwitch(civicTab, "civic") { refresh(activity, section, xiguan, backLabel) }
            activity.bindModeSwitch(learnTab, "learn") { refresh(activity, section, xiguan, backLabel) }
        } else {
            civicTab.contentDescription = display(activity, "切换到粤伴生活模式")
            learnTab.contentDescription = display(activity, "切换到粤学模式")
            civicTab.setOnClickListener { switchMode(activity, "civic", section, xiguan, backLabel) }
            learnTab.setOnClickListener { switchMode(activity, "learn", section, xiguan, backLabel) }
        }

        activity.findViewById<TextView>(R.id.tv_scene_title).text = display(activity, title)
        activity.findViewById<TextView>(R.id.tv_scene_subtitle).text = display(activity, subtitle)
        refresh(activity, section, xiguan, backLabel)
    }

    /** 模式在别处被切换后回来，刷新顶栏选中态、眉题与返回图标。 */
    fun refresh(
        activity: Activity,
        section: String,
        xiguan: Boolean = false,
        backLabel: String? = null,
    ) {
        val civic = Prefs.mode(activity) == "civic"
        styleTab(activity, activity.findViewById(R.id.mode_civic), civic, xiguan)
        styleTab(activity, activity.findViewById(R.id.mode_learn), !civic, xiguan)
        activity.findViewById<TextView>(R.id.tv_scene_eyebrow).text =
            display(activity, (if (civic) "粤伴生活 · " else "粤学模式 · ") + section)
        activity.findViewById<TextView>(R.id.tv_back_label)
            .setTextColor(activity.getColor(if (xiguan) R.color.xiguan_primary else R.color.paper_accent))
        // 模式切换后立即换成对应模式的返回图标，标题与按钮位置不变。
        BackButton.bind(activity, BackButton.Destination.HOME, backLabel)
        // 底部「设置」齿轮随模式即时切换（保留素材自身配色，不做 tint）。
        (activity.findViewById<View>(R.id.icon_profile) as? android.widget.ImageView)?.let { gear ->
            gear.setImageResource(if (civic) R.drawable.ic_settings_civic else R.drawable.ic_settings_learn)
            gear.imageTintList = null
        }
    }

    private fun switchMode(
        activity: Activity,
        mode: String,
        section: String,
        xiguan: Boolean,
        backLabel: String?,
    ) {
        if (Prefs.mode(activity) != mode) Prefs.setMode(activity, mode)
        // 不重建页面，避免打断识别、录音或播放状态；顶栏即时反馈。
        refresh(activity, section, xiguan, backLabel)
    }

    private fun styleTab(activity: Activity, tab: TextView, selected: Boolean, xiguan: Boolean) {
        val palette = Theme.palette(activity)
        tab.background = when {
            !selected -> null
            // 高对比度统一黑底白字，保证文字与图标可读。
            palette.highContrast -> Theme.rect(activity, palette.selectedBg, if (xiguan) 18 else 8)
            else -> activity.getDrawable(
                if (xiguan) R.drawable.bg_xiguan_pill_selected else R.drawable.bg_paper_pill_selected
            )
        }
        tab.setTextColor(
            when {
                palette.highContrast && selected -> palette.selectedText
                palette.highContrast -> palette.text
                selected && xiguan -> activity.getColor(R.color.xiguan_card)
                selected -> activity.getColor(R.color.paper_white)
                xiguan -> activity.getColor(R.color.xiguan_text)
                else -> activity.getColor(R.color.paper_text)
            }
        )
        tab.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        tab.isSelected = selected
    }

    /** 二级页底部导航：四项统一跳回首页对应页签，「首页」标记为当前入口。 */
    fun bindBottomNav(activity: Activity, selectedIndex: Int = 0) {
        val items = listOf(
            intArrayOf(R.id.nav_home, R.id.icon_home, R.id.label_home, R.id.nav_home_pill, R.string.nav_home, 0, R.raw.prompt_nav_home),
            intArrayOf(R.id.nav_phrases, R.id.icon_phrases, R.id.label_phrases, R.id.nav_phrases_pill, R.string.nav_phrases, 1, R.raw.prompt_nav_phrases),
            intArrayOf(R.id.nav_history, R.id.icon_history, R.id.label_history, R.id.nav_history_pill, R.string.nav_history, 2, R.raw.prompt_nav_history),
            intArrayOf(R.id.nav_profile, R.id.icon_profile, R.id.label_profile, R.id.nav_profile_pill, R.string.nav_settings, 3, R.raw.prompt_nav_profile),
        )
        val contrast = Prefs.highContrast(activity)
        val selectedColor = if (contrast) Color.BLACK else activity.getColor(R.color.xiguan_primary)
        val normalColor = if (contrast) Color.parseColor("#333333") else activity.getColor(R.color.xiguan_muted)
        items.forEach { item ->
            val root = activity.findViewById<View>(item[0])
            val icon = activity.findViewById<android.widget.ImageView>(item[1])
            val label = activity.findViewById<TextView>(item[2])
            val pill = activity.findViewById<View>(item[3])
            val text = display(activity, activity.getString(item[4]))
            val selected = item[5] == selectedIndex
            icon.contentDescription = null
            icon.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            if (item[5] == 3) {
                // 「设置」齿轮：按模式换用砖红 / 浅绿素材，保留图片自身配色，不做 tint。
                val civic = Prefs.mode(activity) == "civic"
                icon.setImageResource(if (civic) R.drawable.ic_settings_civic else R.drawable.ic_settings_learn)
                icon.imageTintList = null
                icon.scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            } else {
                icon.imageTintList = android.content.res.ColorStateList.valueOf(
                    if (selected) selectedColor else normalColor
                )
            }
            label.text = text
            label.setTextColor(if (selected) selectedColor else normalColor)
            label.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            pill.background = when {
                !selected -> null
                contrast -> Theme.rectStroke(activity, Color.WHITE, Color.BLACK, 1, 999)
                else -> activity.getDrawable(R.drawable.bg_xiguan_nav_pill)
            }
            root.contentDescription = if (selected) "$text，当前入口" else text
            val openPage = {
                val intent = android.content.Intent(activity, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_PAGE, item[5])
                if (item[5] == 1) {
                    // 常用语需要保留来源页，返回时才能退一级，而不是被 CLEAR_TOP 清掉。
                    intent.putExtra(MainActivity.EXTRA_PHRASES_UP, true)
                } else {
                    intent.addFlags(
                        android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                            android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                }
                activity.startActivity(intent)
            }
            if (activity is ModeActivity) {
                activity.bindNavigationAction(root, text, item[6]) { openPage() }
                root.contentDescription = if (selected) {
                    "$text，当前入口。粤伴生活需两次点击，粤学模式点一次"
                } else {
                    "$text。粤伴生活需两次点击，粤学模式点一次"
                }
            } else {
                root.setOnClickListener { openPage() }
            }
        }
    }

    /** 让顶部状态栏与暖色纸张背景连贯，同时保留系统状态栏与底部安全区。 */
    fun applySystemBars(activity: Activity, xiguan: Boolean = false) {
        val window = activity.window
        val top = activity.getColor(if (xiguan) R.color.xiguan_bg else R.color.paper_top)
        window.statusBarColor = top
        var flags = window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            flags = flags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            window.navigationBarColor =
                activity.getColor(if (xiguan) R.color.xiguan_bg else R.color.paper_bg)
        }
        window.decorView.systemUiVisibility = flags
    }

    /**
     * 展示层繁简转换 + 应用「我的」里的字号缩放。
     * 逐层遍历，跳过用户输入/识别出来的正文，避免改写原始文字。
     */
    fun applyTextPreferences(activity: Activity, root: View) {
        val scale = Prefs.fontScale(activity)
        val script = Prefs.script(activity)
        applyToView(root, scale, script)
    }

    private fun applyToView(view: View, scale: Float, script: String) {
        if (view is TextView) {
            if (scale != 1f) {
                val currentSp = view.textSize / view.resources.displayMetrics.scaledDensity
                view.setTextSize(TypedValue.COMPLEX_UNIT_SP, currentSp * scale)
            }
            if (view is EditText) {
                view.hint = view.hint?.let { ChineseConvert.apply(it.toString(), script) }
            } else {
                val text = view.text?.toString()
                if (!text.isNullOrEmpty()) {
                    view.text = ChineseConvert.apply(text, script)
                }
            }
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                applyToView(view.getChildAt(index), scale, script)
            }
        }
    }

    private fun display(activity: Activity, text: String): String =
        ChineseConvert.apply(text, Prefs.script(activity))
}
