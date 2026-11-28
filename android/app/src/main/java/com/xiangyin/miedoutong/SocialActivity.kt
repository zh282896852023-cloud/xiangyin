package com.xiangyin.miedoutong

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.io.File

/** 普通话文字或语音 → 朋友聊天、礼貌正式两种粤语，结果可听、可复制。 */
class SocialActivity : ModeActivity() {

    override val showModeBar: Boolean = false

    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var timer: TextView
    private lateinit var btnRecord: Button
    private lateinit var btnGenerate: Button
    private lateinit var friendCard: View
    private lateinit var formalCard: View
    private lateinit var friendText: TextView
    private lateinit var friendJyutping: TextView
    private lateinit var formalText: TextView
    private lateinit var formalJyutping: TextView

    private val player = AudioPlayer()
    private val handler = Handler(Looper.getMainLooper())
    private var currentResult: SocialStylesResult? = null
    private var recorder: MediaRecorder? = null
    private var recordFile: File? = null
    private var recording = false
    private var tapMode = false
    private var busy = false
    private var pressStartedAt = 0L
    private var remainingSeconds = 30

    private val tick = object : Runnable {
        override fun run() {
            if (!recording) return
            remainingSeconds -= 1
            timer.text = "正在听 · 剩余 $remainingSeconds 秒"
            if (remainingSeconds > 0) handler.postDelayed(this, 1000)
        }
    }

    private val autoStop = Runnable {
        if (recording) stopAndProcess()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_social)
        PageChrome.bindHeader(
            this,
            "社交翻译",
            "粤语社交翻译官",
            "输入或直接说一句普通话，生成朋友聊天、礼貌正式两种粤语。",
            xiguan = true,
            backLabel = "返回",
        )
        PageChrome.bindBottomNav(this, 0)
        bindViews()
        player.speechRate = Prefs.speechRate(this)
        applyDisplayPreferences()

        bindAction(findViewById(R.id.btn_back), "返回", R.raw.prompt_back) { finish() }
        bindAction(btnGenerate, "生成两种粤语", R.raw.prompt_generate_styles) { generateFromInput() }
        attachHold(btnRecord)
        bindAction(findViewById(R.id.btn_friend_play), "播放朋友聊天版", R.raw.prompt_play_friend) {
            currentResult?.let { playStyle("朋友聊天", it.friend) }
        }
        bindAction(findViewById(R.id.btn_formal_play), "播放礼貌正式版", R.raw.prompt_play_formal) {
            currentResult?.let { playStyle("礼貌正式", it.formal) }
        }
        bindAction(findViewById(R.id.btn_friend_copy), "复制朋友聊天版", R.raw.prompt_copy_friend) {
            currentResult?.let { copyStyle("朋友聊天", it.friend) }
        }
        bindAction(findViewById(R.id.btn_formal_copy), "复制礼貌正式版", R.raw.prompt_copy_formal) {
            currentResult?.let { copyStyle("礼貌正式", it.formal) }
        }

        PageChrome.applyTextPreferences(this, findViewById(android.R.id.content))
    }

    private fun bindViews() {
        input = findViewById(R.id.input_social)
        status = findViewById(R.id.tv_social_status)
        timer = findViewById(R.id.tv_record_timer)
        btnRecord = findViewById(R.id.btn_social_record)
        btnGenerate = findViewById(R.id.btn_social_generate)
        friendCard = findViewById(R.id.card_friend)
        formalCard = findViewById(R.id.card_formal)
        friendText = findViewById(R.id.tv_friend_text)
        friendJyutping = findViewById(R.id.tv_friend_jyutping)
        formalText = findViewById(R.id.tv_formal_text)
        formalJyutping = findViewById(R.id.tv_formal_jyutping)
    }

    /** 粤拼开关、高对比度与字号由 PageChrome 统一处理，这里只补页面级颜色。 */
    private fun applyDisplayPreferences() {
        val jyutpingVisibility = if (Prefs.showJyutping(this)) View.VISIBLE else View.GONE
        friendJyutping.visibility = jyutpingVisibility
        formalJyutping.visibility = jyutpingVisibility
        if (!Prefs.highContrast(this)) return
        val border = Color.BLACK
        findViewById<View>(R.id.social_root).setBackgroundColor(Color.WHITE)
        listOf(R.id.social_card, R.id.card_friend, R.id.card_formal).forEach { id ->
            findViewById<View>(id).background = Theme.rectStroke(this, Color.WHITE, border, 1, 4)
        }
        input.background = Theme.rectStroke(this, Color.WHITE, border, 1, 3)
        input.setTextColor(Color.BLACK)
        input.setHintTextColor(Color.parseColor("#333333"))
        status.setTextColor(Color.parseColor("#222222"))
        findViewById<TextView>(R.id.tv_social_note).setTextColor(Color.parseColor("#222222"))
        friendText.setTextColor(Color.BLACK)
        formalText.setTextColor(Color.BLACK)
        friendJyutping.setTextColor(Color.BLACK)
        formalJyutping.setTextColor(Color.BLACK)
    }

    private fun generateFromInput() {
        if (busy) return
        if (recording) {
            status.text = "请先结束普通话录音，再生成两种粤语。"
            return
        }
        val text = input.text.toString().trim()
        if (text.isBlank()) {
            status.text = "请先输入或直接说一句普通话。"
            return
        }
        if (text.length > 600) {
            status.text = "一次最多输入 600 字，请精简后再试。"
            return
        }
        player.stop()
        setBusy(true)
        status.text = "正在生成朋友聊天、礼貌正式两种粤语……"
        Thread {
            try {
                val result = ApiClient.socialStyles(text)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    setBusy(false)
                    showStyles(result)
                    status.text = "两种粤语已生成。请分别播放，真人确认自然度与语气差异。"
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    setBusy(false)
                    status.text = e.message ?: "生成失败，请重试。"
                }
            }
        }.start()
    }

    private fun showStyles(result: SocialStylesResult) {
        currentResult = result
        friendText.text = result.friend.text
        friendJyutping.text = result.friend.jyutping
        formalText.text = result.formal.text
        formalJyutping.text = result.formal.jyutping
        friendCard.visibility = View.VISIBLE
        formalCard.visibility = View.VISIBLE
    }

    private fun playStyle(label: String, style: SocialStyle) {
        status.text = "正在准备${label}版音频……"
        player.playUrl(
            style.audioUrl,
            onError = { message -> status.text = message },
            onComplete = { status.text = "${label}版播放结束。" },
            onStarted = { status.text = "正在播放${label}版：${style.text}" },
        )
    }

    private fun copyStyle(label: String, style: SocialStyle) {
        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("粤语·$label", style.text))
        status.text = "已复制${label}版粤语。"
    }

    private fun setBusy(value: Boolean) {
        busy = value
        input.isEnabled = !value
        btnGenerate.isEnabled = !value
        btnRecord.isEnabled = !value
        btnGenerate.text = if (value) "正在处理，请稍候…" else "生成两种粤语"
        btnGenerate.alpha = if (value) 0.6f else 1f
        btnRecord.alpha = if (value) 0.6f else 1f
    }

    // ---------- 普通话录音与识别 ----------

    private fun attachHold(view: View) {
        val label = "按住说普通话"
        var waitingHint = false
        view.contentDescription = "$label。粤伴生活第一次轻点提示，第二次按住录音；粤学模式直接按住"
        view.setOnClickListener {
            if (busy) {
                status.text = "上一句还在处理，请稍等。"
                return@setOnClickListener
            }
            if (recording) {
                stopAndProcess()
                return@setOnClickListener
            }
            if (!confirmAction(view, label, R.raw.prompt_hold_zh, showButtonConfirmation = false)) return@setOnClickListener
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                status.text = "需要麦克风权限才能说普通话，正在申请……"
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
                return@setOnClickListener
            }
            if (startRecording()) {
                tapMode = true
                status.text = "正在听……无障碍操作已启动，再点一下录音按钮结束。"
            }
        }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    waitingHint = false
                    if (busy) {
                        status.text = "上一句还在处理，请稍等。"
                        return@setOnTouchListener true
                    }
                    if (recording && tapMode) return@setOnTouchListener true
                    if (!recording) {
                        if (Prefs.mode(this) == "civic" && !isPendingAction(view)) {
                            waitingHint = true
                            return@setOnTouchListener true
                        }
                        clearPendingAction()
                        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                            status.text = "需要麦克风权限才能说普通话，正在申请……"
                            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
                            return@setOnTouchListener true
                        }
                        if (startRecording()) pressStartedAt = SystemClock.elapsedRealtime()
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (waitingHint) {
                        waitingHint = false
                        confirmAction(view, label, R.raw.prompt_hold_zh, showButtonConfirmation = false)
                    } else if (recording) {
                        if (tapMode) {
                            stopAndProcess()
                        } else if (SystemClock.elapsedRealtime() - pressStartedAt < TAP_MODE_THRESHOLD_MS) {
                            tapMode = true
                            status.text = "正在听……再点一下录音按钮结束。"
                        } else {
                            stopAndProcess()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (recording && !tapMode) {
                        val slop = dp(56).toFloat()
                        val out = event.x < -slop || event.y < -slop ||
                            event.x > v.width + slop || event.y > v.height + slop
                        if (out) cancelRecording("手指移出按钮，已取消本次录音。")
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    waitingHint = false
                    if (recording) cancelRecording("已取消本次录音。")
                    true
                }

                else -> false
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun startRecording(): Boolean {
        val file = File(cacheDir, "social_${System.currentTimeMillis()}.m4a")
        return try {
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioChannels(1)
            recorder.setAudioSamplingRate(16000)
            recorder.setAudioEncodingBitRate(32000)
            recorder.setOutputFile(file.absolutePath)
            recorder.prepare()
            recorder.start()
            this.recorder = recorder
            recordFile = file
            recording = true
            tapMode = false
            remainingSeconds = 30
            timer.visibility = View.VISIBLE
            timer.text = "正在听 · 剩余 30 秒"
            status.text = "正在听普通话……松开按钮结束，最长 30 秒。"
            handler.postDelayed(tick, 1000)
            handler.postDelayed(autoStop, MAX_RECORD_MS)
            true
        } catch (e: Exception) {
            releaseRecorder()
            file.delete()
            status.text = "无法开始录音：${e.message ?: "麦克风被占用"}。请关闭其他录音应用后重试。"
            false
        }
    }

    private fun stopAndProcess() {
        if (!recording) return
        recording = false
        tapMode = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        timer.visibility = View.GONE

        val file = recordFile
        try {
            recorder?.stop()
        } catch (_: RuntimeException) {
            file?.delete()
            recordFile = null
            releaseRecorder()
            status.text = "录音太短，请按住多说一会儿。"
            return
        }
        releaseRecorder()
        recordFile = null
        if (file == null || !file.exists() || file.length() < 2000) {
            file?.delete()
            status.text = "录音太短，请按住多说一会儿。"
            return
        }
        transcribeAndGenerate(file)
    }

    private fun transcribeAndGenerate(file: File) {
        player.stop()
        setBusy(true)
        status.text = "正在识别普通话录音……"
        Thread {
            try {
                val text = ApiClient.transcribe(file, "social.m4a", "zh")
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    input.setText(text)
                    input.setSelection(input.text.length)
                    status.text = "普通话识别完成，正在生成两种粤语……"
                }
                val result = ApiClient.socialStyles(text)
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    setBusy(false)
                    showStyles(result)
                    status.text = "录音已识别，两种粤语已生成。请真人试听语气差异。"
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    setBusy(false)
                    status.text = e.message ?: "录音识别或生成失败，请重试。"
                }
            } finally {
                file.delete()
            }
        }.start()
    }

    private fun cancelRecording(message: String) {
        if (!recording) return
        recording = false
        tapMode = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        timer.visibility = View.GONE
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        releaseRecorder()
        recordFile?.delete()
        recordFile = null
        status.text = message
    }

    private fun releaseRecorder() {
        try {
            recorder?.reset()
        } catch (_: Exception) {
        }
        try {
            recorder?.release()
        } catch (_: Exception) {
        }
        recorder = null
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        if (requestCode != REQUEST_MIC) {
            super.onRequestPermissionsResult(requestCode, permissions, grantResults)
            return
        }
        status.text = if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            if (startRecording()) {
                tapMode = true
                "麦克风已允许，正在听……再点一下按钮结束，或重新按住说话。"
            } else {
                "麦克风已允许，请再按住按钮说一句普通话。"
            }
        } else {
            "没有麦克风权限，仍可直接输入文字；也可到系统设置中开启录音权限。"
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onModeChanged(mode: String) {
        if (recording) cancelRecording("模式已切换，本次录音已取消。")
        PageChrome.refresh(this, "社交翻译", xiguan = true, backLabel = "返回")
    }

    override fun onStop() {
        if (recording) cancelRecording("App 已切到后台，本次录音已取消。")
        if (player.isPlayingNow()) player.stop()
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        releaseRecorder()
        recordFile?.delete()
        recordFile = null
        player.stop()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_MIC = 4001
        private const val MAX_RECORD_MS = 30_000L
        private const val TAP_MODE_THRESHOLD_MS = 450L
    }
}
