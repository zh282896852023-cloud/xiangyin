package com.xiangyin.miedoutong

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.TextView

/** 全屏大字求助卡；首页六项求助会自动播放随包普通话音频。 */
class HelpCardActivity : ModeActivity() {

    private val player = AudioPlayer()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val urgentIndex = intent.getIntExtra(EXTRA_URGENT_INDEX, -1)
        val urgent = LocalContent.urgentHelp.getOrNull(urgentIndex)
        val oldCard = if (urgent == null) {
            LocalContent.helpCards.getOrNull(intent.getIntExtra(EXTRA_INDEX, -1))
        } else {
            null
        }
        if (urgent == null && oldCard == null) {
            finish()
            return
        }

        setContentView(R.layout.activity_help_card)
        BackButton.bind(
            this,
            if (urgent != null) BackButton.Destination.UP else BackButton.Destination.HOME,
        )
        val scale = Prefs.fontScale(this)
        val contrast = Prefs.highContrast(this)
        player.speechRate = Prefs.speechRate(this)
        if (contrast) {
            findViewById<View>(R.id.help_card_root).setBackgroundColor(android.graphics.Color.WHITE)
        }
        findViewById<TextView>(R.id.tv_help_zh).apply {
            text = urgent?.sentence ?: oldCard!!.mandarin
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f * scale)
            if (contrast) setTextColor(android.graphics.Color.BLACK)
        }
        findViewById<TextView>(R.id.tv_help_yue).apply {
            if (urgent != null) {
                visibility = View.GONE
            } else {
                text = oldCard!!.cantonese
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 32f * scale)
                if (contrast) setTextColor(android.graphics.Color.BLACK)
            }
        }
        bindAction(findViewById(R.id.btn_back), "返回", R.raw.prompt_back) {
            if (urgent != null) {
                finish()
            } else {
                // 常用语里的原求助卡维持返回首页行为
                startActivity(
                    Intent(this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                )
                finish()
            }
        }

        if (urgent != null) {
            findViewById<View>(R.id.btn_replay).apply {
                visibility = View.VISIBLE
                bindAction(this, "重播", R.raw.prompt_replay) { playHelp(urgent.audio) }
            }
            findViewById<View>(R.id.tv_help_status).visibility = View.VISIBLE
            playHelp(urgent.audio)
        }
    }

    private fun playHelp(audio: Int) {
        val status = findViewById<TextView>(R.id.tv_help_status)
        status.text = "正在播放普通话（本地语音）……"
        player.playRaw(
            this,
            audio,
            onError = { status.text = it },
            onComplete = { status.text = "播放结束，可以点「重播」。" },
        )
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INDEX = "index"
        const val EXTRA_URGENT_INDEX = "urgent_index"
    }
}
