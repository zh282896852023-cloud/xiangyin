package com.xiangyin.miedoutong

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/** 六项固定求助语，点击后全屏展示并播放本地普通话。 */
class HelpCenterActivity : ModeActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_help_center)
        BackButton.bind(this, BackButton.Destination.HOME)
        bindAction(findViewById(R.id.btn_back), "返回首页", R.raw.prompt_back) { finish() }

        val container = findViewById<LinearLayout>(R.id.help_list)
        val scale = Prefs.fontScale(this)
        val spacing = (12 * resources.displayMetrics.density).toInt()
        LocalContent.urgentHelp.forEachIndexed { index, help ->
            val button = Button(this).apply {
                text = help.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 21f * scale)
                setTextColor(Color.WHITE)
                typeface = android.graphics.Typeface.DEFAULT_BOLD
                setBackgroundResource(R.drawable.bg_button_primary)
                minHeight = (76 * resources.displayMetrics.density).toInt()
                isAllCaps = false
            }
            val prompt = when (index) {
                0 -> R.raw.prompt_help
                1 -> R.raw.prompt_help_lost
                2 -> R.raw.prompt_help_unwell
                3 -> R.raw.prompt_help_family_lost
                4 -> R.raw.prompt_help_bus
                else -> R.raw.prompt_help_contact
            }
            bindAction(button, help.title, prompt) {
                startActivity(
                    Intent(this@HelpCenterActivity, HelpCardActivity::class.java)
                        .putExtra(HelpCardActivity.EXTRA_URGENT_INDEX, index)
                )
            }
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = spacing }
            container.addView(button, params)
        }
    }
}
