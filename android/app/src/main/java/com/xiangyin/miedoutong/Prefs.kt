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

    /** 显示文字："simplified" 简体中文 / "traditional" 繁體中文。仅影响展示，不改原始数据。 */
    fun script(context: Context): String =
        if (prefs(context).getString("script", "traditional") == "simplified") "simplified" else "traditional"

    fun setScript(context: Context, value: String) {
        prefs(context).edit().putString("script", value).apply()
    }

    /** 译文完成后是否自动朗读一次；关闭后仍可手动重播。 */
    fun autoRead(context: Context): Boolean = prefs(context).getBoolean("auto_read", true)

    fun setAutoRead(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("auto_read", value).apply()
    }

    /** 录音方式："hold" 按住说话 / "tap" 点按录音。 */
    fun recordMode(context: Context): String =
        if (prefs(context).getString("record_mode", "tap") == "hold") "hold" else "tap"

    fun setRecordMode(context: Context, value: String) {
        prefs(context).edit().putString("record_mode", value).apply()
    }

    /** 录音开始 / 结束是否跟随系统触感设置振动。 */
    fun recordVibration(context: Context): Boolean =
        prefs(context).getBoolean("record_vibration", false)

    fun setRecordVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("record_vibration", value).apply()
    }

    /** 是否在粤语文字下显示粤拼行。 */
    fun showJyutping(context: Context): Boolean =
        prefs(context).getBoolean("show_jyutping", true)

    /** 粤学页面沿用的别名，与实际设置共用同一份数据。 */
    fun traditional(context: Context): Boolean = script(context) == "traditional"

    fun setTraditional(context: Context, value: Boolean) {
        setScript(context, if (value) "traditional" else "simplified")
    }

    fun autoPlay(context: Context): Boolean = autoRead(context)

    fun setAutoPlay(context: Context, value: Boolean) = setAutoRead(context, value)

    fun vibration(context: Context): Boolean = recordVibration(context)

    fun setVibration(context: Context, value: Boolean) = setRecordVibration(context, value)

    fun setShowJyutping(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_jyutping", value).apply()
    }

    /** 预设翻译方向："yue2zh" / "zh2yue" / "last"（记住上次选择）。 */
    fun defaultDirection(context: Context): String {
        val value = prefs(context).getString("default_direction", "last") ?: "last"
        return if (value in setOf("yue2zh", "zh2yue", "last")) value else "last"
    }

    fun setDefaultDirection(context: Context, value: String) {
        prefs(context).edit().putString("default_direction", value).apply()
    }

    /** 最近一次实际使用的翻译方向，供“记住上次选择”恢复。 */
    fun lastDirection(context: Context): String =
        if (prefs(context).getString("last_direction", "zh2yue") == "yue2zh") "yue2zh" else "zh2yue"

    fun setLastDirection(context: Context, value: String) {
        prefs(context).edit()
            .putString("last_direction", if (value == "yue2zh") "yue2zh" else "zh2yue")
            .apply()
    }
}
