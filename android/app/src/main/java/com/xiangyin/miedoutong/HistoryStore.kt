package com.xiangyin.miedoutong

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryEntry(
    val id: Long,
    val time: Long,
    val direction: String,
    val source: String,
    val translated: String,
    val favorite: Boolean,
)

/** 历史只保存文字，不保存音频；最多保留 60 条。 */
object HistoryStore {

    private const val NAME = "miedoutong_history"
    private const val KEY = "entries_v1"
    private const val MAX_ENTRIES = 60

    private fun prefs(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun load(context: Context): MutableList<HistoryEntry> {
        val raw = prefs(context).getString(KEY, null) ?: return mutableListOf()
        val list = mutableListOf<HistoryEntry>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                list.add(
                    HistoryEntry(
                        id = item.optLong("id"),
                        time = item.optLong("time"),
                        direction = item.optString("direction"),
                        source = item.optString("source"),
                        translated = item.optString("translated"),
                        favorite = item.optBoolean("favorite"),
                    )
                )
            }
        } catch (_: Exception) {
            // 历史损坏时按空处理，不影响翻译
        }
        return list
    }

    fun save(context: Context, entries: List<HistoryEntry>) {
        val array = JSONArray()
        for (entry in entries.take(MAX_ENTRIES)) {
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("time", entry.time)
                    .put("direction", entry.direction)
                    .put("source", entry.source)
                    .put("translated", entry.translated)
                    .put("favorite", entry.favorite)
            )
        }
        prefs(context).edit().putString(KEY, array.toString()).apply()
    }

    fun add(
        context: Context,
        direction: String,
        source: String,
        translated: String,
    ): MutableList<HistoryEntry> {
        val now = System.currentTimeMillis()
        val list = load(context)
        list.add(
            0,
            HistoryEntry(
                id = now,
                time = now,
                direction = direction,
                source = source,
                translated = translated,
                favorite = false,
            )
        )
        val trimmed = list.take(MAX_ENTRIES).toMutableList()
        save(context, trimmed)
        return trimmed
    }
}
