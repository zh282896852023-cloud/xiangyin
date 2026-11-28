package com.xiangyin.miedoutong

import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView

/** 单张文化卡详情，含相关粤语词句与本地音频。 */
class CultureDetailActivity : ModeActivity() {

    private val player = AudioPlayer()
    private lateinit var tvJyutping: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_culture_detail)

        val index = intent.getIntExtra(EXTRA_INDEX, 0)
        val card = LocalContent.cultureCards.getOrNull(index)
        if (card == null) {
            finish()
            return
        }
        player.speechRate = Prefs.speechRate(this)
        val scale = Prefs.fontScale(this)

        findViewById<TextView>(R.id.tv_back_label).setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        BackButton.bind(this, BackButton.Destination.UP, "返回文化卡")
        bindAction(findViewById(R.id.btn_back), "返回文化卡列表", R.raw.prompt_back) { finish() }

        findViewById<ImageView>(R.id.img_culture).apply {
            setImageResource(card.image)
            contentDescription = card.caption
        }
        findViewById<TextView>(R.id.tv_culture_caption).apply {
            text = card.caption
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        }
        findViewById<TextView>(R.id.tv_culture_credit).apply {
            text = card.credit.ifBlank {
                "作者、来源与许可：素材中未找到《图片来源与署名.md》，待补充。"
            }
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        }

        findViewById<TextView>(R.id.tv_culture_title).apply {
            text = card.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f * scale)
        }
        findViewById<TextView>(R.id.tv_culture_intro).apply {
            text = card.intro
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        }
        findViewById<TextView>(R.id.tv_culture_phrase).apply {
            text = card.phrase
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        }
        tvJyutping = findViewById(R.id.tv_culture_jyutping)
        tvJyutping.apply {
            text = card.jyutping
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
            visibility = if (Prefs.showJyutping(this@CultureDetailActivity)) View.VISIBLE else View.GONE
        }
        findViewById<TextView>(R.id.tv_culture_meaning).apply {
            text = "普通话释义：${card.meaning}"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        }
        findViewById<TextView>(R.id.tv_culture_detail).apply {
            text = card.detail
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        }

        val btnPlay = findViewById<Button>(R.id.btn_culture_play)
        val status = findViewById<TextView>(R.id.tv_culture_play_status)
        if (card.audio == 0) {
            btnPlay.visibility = View.GONE
            status.text = "这句暂未提供本地粤语音频。"
        } else {
            btnPlay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
            status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            bindAction(btnPlay, "听粤语：${card.phrase}", R.raw.prompt_play_yue) {
                status.text = "正在播放：${card.phrase}"
                player.playRaw(
                    this,
                    card.audio,
                    onError = { message -> status.text = message },
                    onComplete = { status.text = "播放结束，再点一次可以重播。" },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::tvJyutping.isInitialized) {
            tvJyutping.visibility = if (Prefs.showJyutping(this)) View.VISIBLE else View.GONE
        }
    }

    override fun onStop() {
        if (player.isPlayingNow()) player.stop()
        super.onStop()
    }

    override fun onModeChanged(mode: String) {
        BackButton.bind(this, BackButton.Destination.UP, "返回文化卡")
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_INDEX = "culture_index"
    }
}
