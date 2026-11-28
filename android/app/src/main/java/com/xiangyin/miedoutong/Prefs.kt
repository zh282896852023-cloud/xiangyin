package com.xiangyin.miedoutong

import android.content.Context

/** 「我的」页面的本机设置，重开 App 后保留。 */
object Prefs {

    private const val NAME = "miedoutong_settings"

    private fun prefs(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun fontScale(context: Context): Float = prefs(context).getFloat("font_scale", 1f)

    fun setFontScale(context: Context, value: Float) {
        prefs(context).edit().putFloat("font_scale", value).apply()
    }

    fun speechRate(context: Context): Float = prefs(context).getFloat("speech_rate", 1f)

    fun setSpeechRate(context: Context, value: Float) {
        prefs(context).edit().putFloat("speech_rate", value).apply()
    }

    fun highContrast(context: Context): Boolean = prefs(context).getBoolean("high_contrast", false)

    fun setHighContrast(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("high_contrast", value).apply()
    }

    /** "civic" 粤伴生活（沿用旧版便民模式键值）或 "learn" 粤学模式。 */
    fun mode(context: Context): String =
        if (prefs(context).getString("home_mode", "civic") == "learn") "learn" else "civic"

    fun setMode(context: Context, value: String) {
        prefs(context).edit().putString("home_mode", value).apply()
    }
}
