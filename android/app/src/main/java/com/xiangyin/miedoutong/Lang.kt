package com.xiangyin.miedoutong

import android.content.Context
import android.icu.text.Transliterator
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import java.util.WeakHashMap

/**
 * 全局繁简显示转换。
 * 固定文案与动态内容都在显示层转换；用户输入框（EditText）保持原文，
 * 识别原文、历史记录等底层数据不做修改。
 */
object Lang {

    private data class State(
        var original: String,
        var applied: String,
        var originalDescription: String,
        var appliedDescription: String,
    )

    private data class HintState(
        var original: String,
        var applied: String,
    )

    private val states = WeakHashMap<TextView, State>()
    private val hintStates = WeakHashMap<TextView, HintState>()

    private val toTraditional: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            create("Simplified-Traditional") ?: create("Hans-Hant")
        } else {
            null
        }
    }
    private val toSimplified: Transliterator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            create("Traditional-Simplified") ?: create("Hant-Hans")
        } else {
            null
        }
    }

    @android.annotation.TargetApi(Build.VERSION_CODES.Q)
    private fun create(id: String): Transliterator? = try {
        Transliterator.getInstance(id)
    } catch (_: Exception) {
        null
    }

    /** 按当前设置转换一段文字；不会改动调用方保存的原始数据。 */
    fun tr(context: Context, text: String): String {
        if (text.isBlank()) return text
        val script = Prefs.script(context)
        // android.icu Transliterator 从 API 29 才提供，低版本使用随包映射。
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return ChineseConvert.apply(text, script)
        }
        return try {
            val converted = if (Prefs.traditional(context)) {
                toTraditional?.transliterate(text)
            } else {
                toSimplified?.transliterate(text)
            }
            converted ?: ChineseConvert.apply(text, script)
        } catch (_: Exception) {
            ChineseConvert.apply(text, script)
        }
    }

    /** 就地刷新整棵视图树中的固定文字、动态文字和无障碍描述。 */
    fun apply(root: View?) {
        if (root == null) return
        walk(root, root.context)
    }

    private fun walk(view: View, context: Context) {
        if (view is EditText) {
            applyHint(view, context)
        } else if (view is TextView) {
            applyText(view, context)
            applyDescription(view, context)
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                walk(view.getChildAt(index), context)
            }
        }
    }

    /** 输入框内用户输入保持原文，只转换占位提示这类固定文案。 */
    private fun applyHint(view: EditText, context: Context) {
        val current = view.hint?.toString().orEmpty()
        val state = hintStates[view]
        if (state == null || current != state.applied) {
            hintStates[view] = HintState(original = current, applied = current)
        }
        val latest = hintStates[view] ?: return
        val desired = tr(context, latest.original)
        if (current != desired) view.hint = desired
        latest.applied = desired
    }

    private fun applyText(view: TextView, context: Context) {
        val current = view.text?.toString().orEmpty()
        val state = states[view]
        if (state == null || current != state.applied) {
            states[view] = State(
                original = current,
                applied = current,
                originalDescription = view.contentDescription?.toString().orEmpty(),
                appliedDescription = view.contentDescription?.toString().orEmpty(),
            )
        }
        val latest = states[view] ?: return
        val desired = tr(context, latest.original)
        if (current != desired) view.text = desired
        latest.applied = desired
    }

    private fun applyDescription(view: View, context: Context) {
        val state = states[view] ?: return
        val current = view.contentDescription?.toString().orEmpty()
        if (current != state.appliedDescription) {
            state.originalDescription = current
            state.appliedDescription = current
        }
        val desired = tr(context, state.originalDescription)
        if (current != desired) view.contentDescription = desired
        state.appliedDescription = desired
    }
}
