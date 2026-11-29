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

    /** 显示文字：沿用原设置键，默认简体。 */
    fun traditional(context: Context): Boolean = prefs(context).getBoolean("text_traditional", false)

    fun setTraditional(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("text_traditional", value).apply()
    }

    /** 成员 2 的展示组件也读取同一份繁简设置。 */
    fun script(context: Context): String = if (traditional(context)) "traditional" else "simplified"

    fun setScript(context: Context, value: String) {
        setTraditional(context, value == "traditional")
    }

    /** 译文完成后是否自动朗读一次；关闭后仍可手动重播。 */
    fun autoPlay(context: Context): Boolean = prefs(context).getBoolean("auto_play", true)

    fun setAutoPlay(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("auto_play", value).apply()
    }

    /** 成员 2 页面沿用的别名，与实际设置共用同一份数据。 */
    fun autoRead(context: Context): Boolean = autoPlay(context)

    fun setAutoRead(context: Context, value: Boolean) = setAutoPlay(context, value)

    /** 录音开始 / 结束是否跟随系统触感设置振动。 */
    fun vibration(context: Context): Boolean = prefs(context).getBoolean("vibration", false)

    fun setVibration(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("vibration", value).apply()
    }

    fun recordVibration(context: Context): Boolean = vibration(context)

    fun setRecordVibration(context: Context, value: Boolean) = setVibration(context, value)

    /** 粤拼显示，默认显示。 */
    fun showJyutping(context: Context): Boolean = prefs(context).getBoolean("show_jyutping", true)

    fun setShowJyutping(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean("show_jyutping", value).apply()
    }

    /** 默认方向："last" 记住上次（默认）、"yue2zh" 或 "zh2yue"。 */
    fun defaultDirection(context: Context): String {
        val value = prefs(context).getString("default_direction", "last")
        return if (value == "yue2zh" || value == "zh2yue") value else "last"
    }

    fun setDefaultDirection(context: Context, value: String) {
        val safe = if (value == "yue2zh" || value == "zh2yue") value else "last"
        prefs(context).edit().putString("default_direction", safe).apply()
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
