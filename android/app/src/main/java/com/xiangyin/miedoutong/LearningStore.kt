package com.xiangyin.miedoutong

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** 本地学习打卡：一个自然日只保存一次，连续天数按完成日期向前计算。 */
data class LearningProgress(
    val totalDays: Int,
    val streakDays: Int,
    val completedToday: Boolean,
)

object LearningStore {

    private const val PREFS_NAME = "learning_progress"
    private const val KEY_COMPLETED_DATES = "completed_dates"

    fun progress(context: Context): LearningProgress {
        val dates = completedDates(context)
        val today = Calendar.getInstance()
        val completedToday = dates.contains(dateKey(today))
        val cursor = today.clone() as Calendar

        // 今天还没完成时，昨天及以前的连续记录仍保留到今天结束。
        if (!completedToday) {
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (dates.contains(dateKey(cursor))) {
            streak += 1
            cursor.add(Calendar.DAY_OF_YEAR, -1)
        }
        return LearningProgress(dates.size, streak, completedToday)
    }

    fun completeToday(context: Context): LearningProgress {
        val dates = completedDates(context)
        dates.add(dateKey(Calendar.getInstance()))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_COMPLETED_DATES, dates)
            .apply()
        return progress(context)
    }

    private fun completedDates(context: Context): MutableSet<String> =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_COMPLETED_DATES, emptySet())
            ?.toMutableSet()
            ?: mutableSetOf()

    private fun dateKey(calendar: Calendar): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(calendar.time)
}
