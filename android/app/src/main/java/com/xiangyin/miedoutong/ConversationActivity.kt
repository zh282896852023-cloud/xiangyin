package com.xiangyin.miedoutong

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.io.File

/**
 * 面对面交流页：录音 → 上传 /api/pipeline → 展示原话、译文并播放译文音频。
 * 同时保留「选择已有录音」和「输入文字」两条离线可进入的路径。
 */
class ConversationActivity : Activity() {

    private lateinit var btnRecord: Button
    private lateinit var btnRetry: Button
    private lateinit var btnPlay: Button
    private lateinit var btnPick: Button
    private lateinit var btnText: Button
    private lateinit var tvDirection: TextView
    private lateinit var tvStatus: TextView
    private lateinit var tvTimer: TextView
    private lateinit var tvSourceLabel: TextView
    private lateinit var tvAsr: TextView
    private lateinit var tvTargetLabel: TextView
    private lateinit var tvTranslated: TextView
    private lateinit var tvPlayStatus: TextView
    private lateinit var tvTextResult: TextView
    private lateinit var etText: EditText

    private lateinit var sourceLang: String
    private lateinit var targetLang: String
    private var recorder: MediaRecorder? = null
    private var recordFile: File? = null
    private var lastRecordFile: File? = null
    private var audioUrl: String? = null
    private var recording = false
    private var busy = false
    private var holdToTalk = false
    private var tapMode = false
    private var pressStartedAt = 0L
    private var remainingSeconds = 30

    private val handler = Handler(Looper.getMainLooper())
    private val player = AudioPlayer()

    private val tick = object : Runnable {
        override fun run() {
            if (!recording) return
            remainingSeconds -= 1
            tvTimer.text = "剩余 $remainingSeconds 秒"
            if (remainingSeconds > 0) handler.postDelayed(this, 1000)
        }
    }

    private val autoStop = Runnable {
        if (recording) {
            tvStatus.text = "已到 30 秒，正在结束录音……"
            stopAndUpload()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_conversation)
        BackButton.bind(this, BackButton.Destination.UP)

        bindViews()
        player.speechRate = Prefs.speechRate(this)

        val direction = intent.getStringExtra(EXTRA_DIRECTION) ?: "zh2yue"
        if (direction == "yue2zh") {
            sourceLang = "yue"
            targetLang = "zh"
        } else {
            sourceLang = "zh"
            targetLang = "yue"
        }
        val directionLabel = if (sourceLang == "zh") "普通话 → 粤语" else "粤语 → 普通话"
        val sceneTitle = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        tvDirection.text = if (sceneTitle.isBlank()) directionLabel else "$sceneTitle · $directionLabel"
        holdToTalk = intent.getBooleanExtra(EXTRA_HOLD_TO_TALK, false)
        if (holdToTalk) btnRecord.text = "按住说话"
        tvSourceLabel.text = getString(
            if (sourceLang == "zh") R.string.source_label_zh else R.string.source_label_yue
        )
        tvTargetLabel.text = getString(
            if (targetLang == "yue") R.string.target_label_yue else R.string.target_label_zh
        )

        findViewById<View>(R.id.btn_back).setOnClickListener { finish() }
        if (holdToTalk) {
            attachHoldRecord()
        } else {
            btnRecord.setOnClickListener {
                if (recording) stopAndUpload() else ensurePermissionAndRecord()
            }
        }
        btnRetry.setOnClickListener {
            val file = lastRecordFile
            if (file == null) {
                tvStatus.text = "没有可重试的录音，请重新录音。"
            } else {
                tvStatus.text = "正在重试上传……"
                upload(file, "record_retry.m4a")
            }
        }
        btnPlay.setOnClickListener { audioUrl?.let { playAudio(it) } }
        btnPick.setOnClickListener { pickAudioFile() }
        btnText.setOnClickListener { translateText() }

        val autoRecord = intent.getBooleanExtra(EXTRA_AUTO_RECORD, false)
        if (autoRecord && hasMicPermission()) {
            handler.post { startRecording() }
        } else if (!hasMicPermission()) {
            tvStatus.text = permissionHint()
        } else {
            tvStatus.text = "点「开始录音」说话，或使用下方已有录音 / 文字。"
        }
    }

    private fun bindViews() {
        btnRecord = findViewById(R.id.btn_record)
        btnRetry = findViewById(R.id.btn_retry)
        btnPlay = findViewById(R.id.btn_play)
        btnPick = findViewById(R.id.btn_pick)
        btnText = findViewById(R.id.btn_text)
        tvDirection = findViewById(R.id.tv_direction)
        tvStatus = findViewById(R.id.tv_status)
        tvTimer = findViewById(R.id.tv_timer)
        tvSourceLabel = findViewById(R.id.tv_source_label)
        tvAsr = findViewById(R.id.tv_asr)
        tvTargetLabel = findViewById(R.id.tv_target_label)
        tvTranslated = findViewById(R.id.tv_translated)
        tvPlayStatus = findViewById(R.id.tv_play_status)
        tvTextResult = findViewById(R.id.tv_text_result)
        etText = findViewById(R.id.et_text)
    }

    private fun attachHoldRecord() {
        btnRecord.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (busy) {
                        tvStatus.text = "上一句还在处理，请稍等。"
                        return@setOnTouchListener true
                    }
                    if (!recording) {
                        pressStartedAt = SystemClock.elapsedRealtime()
                        ensurePermissionAndRecord()
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (recording) {
                        if (tapMode) {
                            stopAndUpload()
                        } else if (SystemClock.elapsedRealtime() - pressStartedAt < 450L) {
                            tapMode = true
                            tvStatus.text = "正在听……不方便长按的话，再点一下按钮结束。"
                        } else {
                            stopAndUpload()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (recording && !tapMode) cancelRecording()
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (recording && !tapMode) {
                        val slop = 56 * resources.displayMetrics.density
                        val outside = event.x < -slop || event.y < -slop ||
                            event.x > view.width + slop || event.y > view.height + slop
                        if (outside) cancelRecording()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun cancelRecording() {
        recording = false
        tapMode = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        tvTimer.visibility = View.GONE
        btnRecord.text = "按住说话"
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        releaseRecorder()
        recordFile?.delete()
        recordFile = null
        tvStatus.text = "已取消本次录音，可以重新按住说话。"
    }

    private fun hasMicPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun permissionHint(): String =
        "没有麦克风权限，无法录音。点「开始录音」可再次申请，或到系统设置 → 应用 → 咩都通 → 权限 里开启；" +
            "也可以先用下方「选择已有录音」或「输入文字」。"

    private fun ensurePermissionAndRecord() {
        if (hasMicPermission()) {
            startRecording()
            return
        }
        tvStatus.text = "正在申请麦克风权限……"
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQUEST_MIC)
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
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startRecording()
            if (holdToTalk) {
                tapMode = true
                tvStatus.text = "麦克风已允许，正在听……再点一下按钮结束。"
            }
        } else {
            tvStatus.text = permissionHint()
        }
    }

    @Suppress("DEPRECATION")
    private fun startRecording() {
        if (recording) return
        val file = File(cacheDir, "record_${System.currentTimeMillis()}.m4a")
        try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioChannels(1)
            mr.setAudioSamplingRate(16000)
            mr.setAudioEncodingBitRate(32000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
        } catch (e: Exception) {
            recorder?.release()
            recorder = null
            tvStatus.text = "无法开始录音：${e.message ?: "麦克风被占用"}。请关闭其他录音应用后重试。"
            return
        }

        recordFile = file
        recording = true
        tapMode = false
        remainingSeconds = 30
        audioUrl = null
        tvAsr.text = getString(R.string.waiting_record)
        tvTranslated.text = getString(R.string.waiting_translate)
        tvPlayStatus.text = ""
        btnPlay.visibility = View.GONE
        btnRetry.visibility = View.GONE
        tvTimer.visibility = View.VISIBLE
        tvTimer.text = "剩余 30 秒"
        tvStatus.text = if (holdToTalk) {
            "正在听……松开按钮结束，最长 30 秒。"
        } else {
            "正在听……说完了请点「我说完了」，最长 30 秒。"
        }
        btnRecord.text = if (holdToTalk) "正在听，松手结束" else getString(R.string.stop_record)

        handler.postDelayed(tick, 1000)
        handler.postDelayed(autoStop, MAX_RECORD_MS)
    }

    private fun stopAndUpload() {
        if (!recording) return
        recording = false
        tapMode = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        tvTimer.visibility = View.GONE
        btnRecord.text = if (holdToTalk) "按住说话" else getString(R.string.start_record)

        val file = recordFile
        try {
            recorder?.stop()
        } catch (e: RuntimeException) {
            file?.delete()
            releaseRecorder()
            tvStatus.text = "录音时间太短，请再说一次。"
            return
        }
        releaseRecorder()

        if (file == null || !file.exists() || file.length() < 1000) {
            file?.delete()
            tvStatus.text = "录音时间太短，请再说一次。"
            return
        }
        lastRecordFile = file
        tvStatus.text = "说完了，正在识别并翻译……"
        upload(file, "record.m4a")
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

    private fun upload(file: File, uploadName: String) {
        if (busy) return
        busy = true
        btnRecord.isEnabled = false
        btnRetry.isEnabled = false
        btnPlay.isEnabled = false
        btnRetry.visibility = View.GONE
        tvAsr.text = "正在识别原话……"
        tvTranslated.text = "正在生成译文……"

        Thread {
            try {
                val result = ApiClient.pipeline(file, uploadName, sourceLang, targetLang)
                runOnUiThread {
                    busy = false
                    btnRecord.isEnabled = true
                    btnRetry.isEnabled = true
                    tvAsr.text = result.asrText.ifBlank { "（没有识别到清晰人声）" }
                    tvTranslated.text = result.translatedText.ifBlank { "（没有返回译文）" }
                    tvStatus.text = "转换完成。可以播放译文，也可以再录一句。"
                    audioUrl = result.audioUrl
                    btnPlay.visibility = View.VISIBLE
                    btnPlay.isEnabled = true
                    playAudio(result.audioUrl)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busy = false
                    btnRecord.isEnabled = true
                    btnRetry.isEnabled = true
                    tvStatus.text = e.message ?: "转换失败，请重试。"
                    tvAsr.text = "这次没有拿到原话。"
                    tvTranslated.text = "这次没有拿到译文。"
                    btnRetry.visibility = if (lastRecordFile != null) View.VISIBLE else View.GONE
                    btnPlay.isEnabled = audioUrl != null
                }
            }
        }.start()
    }

    private fun playAudio(url: String) {
        btnPlay.text = getString(R.string.replay_result)
        tvPlayStatus.text = "正在播放译文……"
        player.playUrl(
            url,
            onError = { message -> tvPlayStatus.text = message },
            onComplete = { tvPlayStatus.text = "播放结束，可点「重播译文」。" },
        )
    }

    private fun pickAudioFile() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "audio/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        startActivityForResult(intent, REQUEST_FILE)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_FILE || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            val displayName = queryDisplayName(uri) ?: "已选择的录音"
            val rawSuffix = displayName.substringAfterLast('.', "").lowercase()
            val suffix = if (rawSuffix in ALLOWED_SUFFIXES) rawSuffix else "m4a"
            val target = File(cacheDir, "picked_${System.currentTimeMillis()}.$suffix")
            contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            if (!target.exists() || target.length() == 0L) {
                tvStatus.text = "这个录音读不出来，请换一个文件。"
                return
            }
            if (target.length() > MAX_UPLOAD_BYTES) {
                target.delete()
                tvStatus.text = "录音超过 10MB，请选短一些的文件。"
                return
            }
            lastRecordFile = target
            tvStatus.text = "已选择：$displayName，正在识别并翻译……"
            upload(target, target.name)
        } catch (e: Exception) {
            tvStatus.text = "读取录音失败：${e.message ?: "未知错误"}"
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun translateText() {
        val text = etText.text.toString().trim()
        if (text.isEmpty()) {
            tvTextResult.text = "先输入一句话。"
            return
        }
        if (busy) return
        busy = true
        btnText.isEnabled = false
        tvTextResult.text = "正在转换文字……"
        Thread {
            try {
                val result = ApiClient.translate(text, sourceLang, targetLang)
                runOnUiThread {
                    busy = false
                    btnText.isEnabled = true
                    tvTextResult.text = result
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busy = false
                    btnText.isEnabled = true
                    tvTextResult.text = e.message ?: "文字转换失败，请重试。"
                }
            }
        }.start()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        if (recording) {
            try {
                recorder?.stop()
            } catch (_: Exception) {
            }
            recordFile?.delete()
        }
        releaseRecorder()
        player.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_DIRECTION = "direction"
        const val EXTRA_AUTO_RECORD = "auto_record"
        const val EXTRA_TITLE = "title"
        const val EXTRA_HOLD_TO_TALK = "hold_to_talk"

        private const val REQUEST_MIC = 2001
        private const val REQUEST_FILE = 2002
        private const val MAX_RECORD_MS = 30_000L
        private const val MAX_UPLOAD_BYTES = 10L * 1024 * 1024
        private val ALLOWED_SUFFIXES = setOf("wav", "mp3", "m4a", "mp4", "aac", "ogg", "amr", "flac", "opus", "webm")
    }
}
