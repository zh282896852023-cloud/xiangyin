package com.xiangyin.miedoutong

import android.app.Activity
import android.view.View
import android.widget.ImageView
import android.widget.TextView

/**
 * 返回入口统一按当前模式取图：
 * 粤伴生活用暖米色圆角方形砖红箭头，粤学模式用浅青绿圆形深绿折角。
 * 只改图标与读屏名称，点击事件仍由各页面原有监听器处理。
 */
object BackButton {

    enum class Destination { UP, HOME }

    fun bind(activity: Activity, destination: Destination, text: String? = null) {
        val icon = activity.findViewById<ImageView>(R.id.iv_back_icon)
        val label = activity.findViewById<TextView>(R.id.tv_back_label)
        val root = activity.findViewById<View>(R.id.btn_back)

        val learn = Prefs.mode(activity) == "learn"
        icon.setImageResource(if (learn) R.drawable.ic_back_learn else R.drawable.ic_back_civic)
        icon.background = null
        icon.imageTintList = null
        icon.setColorFilter(null)

        label.text = display(activity, text ?: activity.getString(R.string.back_home))
        // 图标与文字属于同一个按钮，只让父容器播报一次。
        label.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        root.contentDescription = when (destination) {
            Destination.UP -> display(activity, "返回上一级")
            Destination.HOME -> display(
                activity,
                if (learn) "返回粤学模式首页" else "返回粤伴生活首页"
            )
        }
    }

    private fun display(activity: Activity, text: String): String =
        ChineseConvert.apply(text, Prefs.script(activity))
}
