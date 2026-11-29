package com.xiangyin.miedoutong

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

/**
 * 双主题色板：粤学（西关骑楼）与粤伴生活（广式早茶）。
 * 高对比度开启时统一退化为黑白，优先保证可读性。
 * 所有形状都在代码里构造，便于跟随模式切换即时换色。
 */
data class ThemePalette(
    val isCivic: Boolean,
    val background: Int,
    val surface: Int,
    val card: Int,
    val title: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val accentDark: Int,
    val selectedBg: Int,
    val selectedText: Int,
    val border: Int,
    val divider: Int,
    val illustration: Int,
    val illustrationLight: Int,
    val highContrast: Boolean,
)

object Theme {

    fun palette(context: Context): ThemePalette {
        val civic = Prefs.mode(context) == "civic"
        val contrast = Prefs.highContrast(context)
        return if (contrast) {
            ThemePalette(
                isCivic = civic,
                background = Color.WHITE,
                surface = Color.WHITE,
                card = Color.WHITE,
                title = Color.BLACK,
                text = Color.BLACK,
                muted = Color.parseColor("#222222"),
                accent = Color.BLACK,
                accentDark = Color.BLACK,
                selectedBg = Color.BLACK,
                selectedText = Color.WHITE,
                border = Color.BLACK,
                divider = Color.parseColor("#BBBBBB"),
                illustration = Color.parseColor("#888888"),
                illustrationLight = Color.parseColor("#EEEEEE"),
                highContrast = true,
            )
        } else if (civic) {
            ThemePalette(
                isCivic = true,
                background = context.getColor(R.color.civic_bg),
                surface = context.getColor(R.color.civic_surface),
                card = context.getColor(R.color.civic_card),
                title = context.getColor(R.color.civic_title),
                text = context.getColor(R.color.civic_text),
                muted = context.getColor(R.color.civic_muted),
                accent = context.getColor(R.color.civic_accent),
                accentDark = context.getColor(R.color.civic_accent_dark),
                selectedBg = context.getColor(R.color.civic_selected_bg),
                selectedText = Color.WHITE,
                border = context.getColor(R.color.civic_border),
                divider = context.getColor(R.color.civic_divider),
                illustration = context.getColor(R.color.civic_illustration),
                illustrationLight = context.getColor(R.color.civic_illustration_light),
                highContrast = false,
            )
        } else {
            ThemePalette(
                isCivic = false,
                background = context.getColor(R.color.learn_bg),
                surface = context.getColor(R.color.learn_surface),
                card = context.getColor(R.color.learn_card),
                title = context.getColor(R.color.learn_title),
                text = context.getColor(R.color.learn_text),
                muted = context.getColor(R.color.learn_muted),
                accent = context.getColor(R.color.learn_accent),
                accentDark = context.getColor(R.color.learn_accent_dark),
                selectedBg = context.getColor(R.color.learn_selected_bg),
                selectedText = Color.WHITE,
                border = context.getColor(R.color.learn_border),
                divider = context.getColor(R.color.learn_divider),
                illustration = context.getColor(R.color.learn_illustration),
                illustrationLight = context.getColor(R.color.learn_illustration_light),
                highContrast = false,
            )
        }
    }

    private fun dp(context: Context, valueDp: Int): Float =
        valueDp * context.resources.displayMetrics.density

    fun rect(context: Context, color: Int, radiusDp: Int = 16): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(color)
        d.cornerRadius = dp(context, radiusDp)
        return d
    }

    fun rectStroke(
        context: Context,
        color: Int,
        strokeColor: Int,
        strokeWidthDp: Int = 1,
        radiusDp: Int = 16,
    ): GradientDrawable {
        val d = rect(context, color, radiusDp)
        d.setStroke(dp(context, strokeWidthDp).toInt(), strokeColor)
        return d
    }

    /** 页签 / 选中项底部短横线。 */
    fun underline(context: Context, color: Int): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(color)
        d.cornerRadius = dp(context, 2)
        return d
    }
}
