package com.xiangyin.miedoutong

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 四页原生首页：首页（按住说话）/ 常用语 / 历史 / 我的。
 * 录音仍是整句处理：松手后上传 /api/pipeline，不提供流式字幕。
 */
class MainActivity : ModeActivity() {

    private lateinit var tvHomeStatus: TextView
    private lateinit var tvHomeTimer: TextView
    private lateinit var tvSource: TextView
    private lateinit var tvTranslated: TextView
    private lateinit var tvFaceSource: TextView
    private lateinit var tvFaceTranslated: TextView
    private lateinit var tvPlayStatus: TextView
    private lateinit var tvLatency: TextView
    private lateinit var cardResult: View
    private lateinit var normalResult: View
    private lateinit var faceResult: View
    private lateinit var btnReplay: Button
    private lateinit var phraseContainer: LinearLayout
    private lateinit var helpContainer: LinearLayout
    private lateinit var historyContainer: LinearLayout
    private lateinit var tvHistoryEmpty: TextView
    private lateinit var switchFace: Switch
    private lateinit var switchContrast: Switch
    private lateinit var sectionCivic: View
    private lateinit var sectionLearn: View
    private lateinit var tvDailyYue: TextView
    private lateinit var tvDailyJyutping: TextView
    private lateinit var tvDailyMandarin: TextView
    private lateinit var tvDailyScene: TextView
    private lateinit var btnDailyPlay: Button

    private var homeMode = "civic"
    private var daily: DailySentence? = null
    private val sceneTitles = mutableListOf<TextView>()

    private var currentPage = 0
    private var bindingSettings = false
    private var faceMode = false
    private var lastSource = ""
    private var lastTranslated = ""
    private var lastAudioUrl: String? = null
    private var lastDirectionLabel = ""
    private var history: MutableList<HistoryEntry> = mutableListOf()

    // 录音状态
    private var recorder: MediaRecorder? = null
    private var recordFile: File? = null
    private var recording = false
    private var tapMode = false
    private var busy = false
    private var direction = "zh2yue"
    private var pendingDirection: String? = null
    private var processStartedAt = 0L
    private var textShownAt = 0L
    private var perfCounter = 0
    private var activePerfId = ""
    private var remainingSeconds = 30

    private val handler = Handler(Looper.getMainLooper())
    private val player = AudioPlayer()

    private val tick = object : Runnable {
        override fun run() {
            if (!recording) return
            remainingSeconds -= 1
            tvHomeTimer.text = "正在听 · 剩余 $remainingSeconds 秒"
            if (remainingSeconds > 0) handler.postDelayed(this, 1000)
        }
    }

    private val autoStop = Runnable {
        if (recording) {
            tvHomeStatus.text = "已到 30 秒，自动结束并开始翻译。"
            stopAndProcess()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        player.speechRate = Prefs.speechRate(this)

        homeMode = Prefs.mode(this)
        bindAction(findViewById(R.id.btn_help), "需要帮助", R.raw.prompt_help) {
            startActivity(Intent(this, HelpCenterActivity::class.java))
        }
        bindSceneCards()
        bindAction(btnDailyPlay, "听粤语", R.raw.prompt_play_yue) {
            val item = daily ?: return@bindAction
            player.playRaw(this, item.audio, onError = { showToast(it) })
        }
        bindAction(findViewById(R.id.btn_daily_challenge), "开始今日学习，听音挑战", R.raw.prompt_daily_challenge) {
            player.stop()
            startActivity(Intent(this, DailyActivity::class.java))
        }
        bindAction(findViewById(R.id.btn_glossary), "粤语梗百科", R.raw.prompt_glossary) {
            player.stop()
            startActivity(Intent(this, GlossaryActivity::class.java))
        }
        bindAction(findViewById(R.id.btn_social), "粤语社交翻译官", R.raw.prompt_social) {
            player.stop()
            startActivity(Intent(this, SocialActivity::class.java))
        }
        bindAction(findViewById(R.id.btn_culture), "广府文化与粤语", R.raw.prompt_culture) {
            player.stop()
            startActivity(Intent(this, CultureActivity::class.java))
        }
        applyMode()

        attachHold(findViewById(R.id.btn_hold_yue), "yue2zh")
        attachHold(findViewById(R.id.btn_hold_zh), "zh2yue")

        bindAction(findViewById(R.id.btn_replay), "重播", R.raw.prompt_replay) {
            lastAudioUrl?.let { playAudio(it, measureLatency = false) }
        }
        bindAction(findViewById(R.id.btn_more), "选择已有录音或输入文字", R.raw.prompt_more) {
            startActivity(Intent(this, ConversationActivity::class.java))
        }

        switchFace.contentDescription = "面对面。粤伴生活需两次点击，粤学模式点一次"
        switchFace.setOnClickListener {
            val checked = switchFace.isChecked
            if (confirmAction(switchFace, "面对面", R.raw.prompt_face)) {
                faceMode = checked
                updateResultMode()
            } else {
                switchFace.isChecked = faceMode
            }
        }
        switchContrast.contentDescription = "高对比度。粤伴生活需两次点击，粤学模式点一次"
        switchContrast.setOnClickListener {
            val checked = switchContrast.isChecked
            if (confirmAction(switchContrast, "高对比度", R.raw.prompt_contrast)) {
                Prefs.setHighContrast(this, checked)
                applyTheme()
                renderPhrases()
                renderHistory()
            } else {
                switchContrast.isChecked = Prefs.highContrast(this)
            }
        }

        initSettings()
        initNavigation()
        applyTheme()

        history = HistoryStore.load(this)
        renderPhrases()
        renderHistory()
        applyTypography()
        showPage(0)
    }

    private fun bindViews() {
        tvHomeStatus = findViewById(R.id.tv_home_status)
        tvHomeTimer = findViewById(R.id.tv_home_timer)
        tvSource = findViewById(R.id.tv_source)
        tvTranslated = findViewById(R.id.tv_translated)
        tvFaceSource = findViewById(R.id.tv_face_source)
        tvFaceTranslated = findViewById(R.id.tv_face_translated)
        tvPlayStatus = findViewById(R.id.tv_play_status)
        tvLatency = findViewById(R.id.tv_latency)
        cardResult = findViewById(R.id.card_result)
        normalResult = findViewById(R.id.normal_result)
        faceResult = findViewById(R.id.face_result)
        btnReplay = findViewById(R.id.btn_replay)
        phraseContainer = findViewById(R.id.phrase_container)
        helpContainer = findViewById(R.id.help_container)
        historyContainer = findViewById(R.id.history_container)
        tvHistoryEmpty = findViewById(R.id.tv_history_empty)
        switchFace = findViewById(R.id.switch_face)
        switchContrast = findViewById(R.id.switch_contrast)
        sectionCivic = findViewById(R.id.section_civic)
        sectionLearn = findViewById(R.id.section_learn)
        tvDailyYue = findViewById(R.id.tv_daily_yue)
        tvDailyJyutping = findViewById(R.id.tv_daily_jyutping)
        tvDailyMandarin = findViewById(R.id.tv_daily_mandarin)
        tvDailyScene = findViewById(R.id.tv_daily_scene)
        btnDailyPlay = findViewById(R.id.btn_daily_play)
    }

    // ---------- 底部导航 ----------

    private fun initNavigation() {
        val navIds = intArrayOf(R.id.nav_home, R.id.nav_phrases, R.id.nav_history, R.id.nav_profile)
        val labels = arrayOf("首页", "常用语", "历史", "我的")
        val prompts = intArrayOf(
            R.raw.prompt_nav_home,
            R.raw.prompt_nav_phrases,
            R.raw.prompt_nav_history,
            R.raw.prompt_nav_profile,
        )
        for (index in navIds.indices) {
            bindAction(findViewById(navIds[index]), labels[index], prompts[index]) {
                if (recording) {
                    cancelRecording("切换页面，已结束本次录音。")
                }
                showPage(index)
            }
        }
    }

    private fun showPage(index: Int) {
        clearPendingAction()
        currentPage = index
        val pageIds = intArrayOf(R.id.page_home, R.id.page_phrases, R.id.page_history, R.id.page_profile)
        val iconIds = intArrayOf(R.id.icon_home, R.id.icon_phrases, R.id.icon_history, R.id.icon_profile)
        val labelIds = intArrayOf(R.id.label_home, R.id.label_phrases, R.id.label_history, R.id.label_profile)

        for (i in pageIds.indices) {
            findViewById<View>(pageIds[i]).visibility = if (i == index) View.VISIBLE else View.GONE
            val color = navColor(i == index)
            findViewById<ImageView>(iconIds[i]).apply {
                imageTintList = ColorStateList.valueOf(color)
                setBackgroundResource(if (i == index) R.drawable.bg_nav_selected else 0)
            }
            findViewById<TextView>(labelIds[i]).apply {
                setTextColor(color)
                typeface = if (i == index) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            }
        }
    }

    private fun navColor(selected: Boolean): Int {
        val contrast = Prefs.highContrast(this)
        return when {
            selected -> if (contrast) Color.parseColor("#0B3B2E") else getColor(R.color.app_primary)
            contrast -> Color.BLACK
            else -> getColor(R.color.app_nav_unselected)
        }
    }

    private fun bindSceneCards() {
        sceneTitles.clear()
        bindSceneCard(R.id.card_notice, "拍照听通知", R.drawable.scene_notice) {
            startActivity(Intent(this, NoticeActivity::class.java))
        }
        bindSceneCard(R.id.card_hospital, "医院沟通", R.drawable.scene_hospital) {
            openLifeScene(LifeSceneActivity.SCENE_HOSPITAL)
        }
        bindSceneCard(R.id.card_market, "买菜购物", R.drawable.scene_market) {
            openLifeScene(LifeSceneActivity.SCENE_SHOPPING)
        }
        bindSceneCard(R.id.card_bus, "出行问路", R.drawable.scene_bus) {
            openLifeScene(LifeSceneActivity.SCENE_TRAVEL)
        }
    }

    private fun openLifeScene(scene: String) {
        startActivity(
            Intent(this, LifeSceneActivity::class.java)
                .putExtra(LifeSceneActivity.EXTRA_SCENE, scene)
        )
    }

    private fun bindSceneCard(cardId: Int, title: String, imageId: Int, action: () -> Unit) {
        val card = findViewById<View>(cardId)
        val titleView = card.findViewById<TextView>(R.id.tv_scene_title)
        titleView.text = title
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * Prefs.fontScale(this))
        sceneTitles.add(titleView)
        card.findViewById<ImageView>(R.id.iv_scene).apply {
            setImageResource(imageId)
            contentDescription = title
        }
        val prompt = when (title) {
            "拍照听通知" -> R.raw.prompt_scene_notice
            "医院沟通" -> R.raw.prompt_scene_hospital
            "买菜购物" -> R.raw.prompt_scene_market
            else -> R.raw.prompt_scene_bus
        }
        bindAction(card, title, prompt) { action() }
    }

    // ---------- 模式切换 / 每日一句 ----------

    private fun applyMode() {
        val civic = homeMode == "civic"
        sectionCivic.visibility = if (civic) View.VISIBLE else View.GONE
        sectionLearn.visibility = if (civic) View.GONE else View.VISIBLE
        if (!civic) renderDaily()
    }

    override fun onModeChanged(mode: String) {
        homeMode = mode
        if (recording) cancelRecording("模式已切换，本次录音已取消。")
        if (::sectionCivic.isInitialized) applyMode()
    }

    /** 按手机本地日期取句：同一天重开仍是同一句，换一天换一句。 */
    private fun renderDaily() {
        val sentences = LocalContent.dailySentences
        val item = sentences[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % sentences.size]
        daily = item
        val scale = Prefs.fontScale(this)
        tvDailyYue.text = item.cantonese
        tvDailyJyutping.text = item.jyutping
        tvDailyJyutping.visibility = if (Prefs.showJyutping(this)) View.VISIBLE else View.GONE
        tvDailyMandarin.text = item.mandarin
        tvDailyScene.text = item.scene
        val progress = LearningStore.progress(this)
        findViewById<TextView>(R.id.tv_daily_progress).text =
            "连续 ${progress.streakDays} 天 · 累计 ${progress.totalDays} 天" +
                if (progress.completedToday) " · 今日已打卡" else " · 今日待完成"
        tvDailyYue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        tvDailyJyutping.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        tvDailyMandarin.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        tvDailyScene.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        if (Prefs.highContrast(this)) {
            tvDailyYue.setTextColor(Color.BLACK)
            tvDailyMandarin.setTextColor(Color.parseColor("#222222"))
            tvDailyScene.setTextColor(Color.BLACK)
        }
    }

    // ---------- 按住说话 ----------

    private fun attachHold(view: View, dir: String) {
        val prompt = if (dir == "zh2yue") R.raw.prompt_hold_zh else R.raw.prompt_hold_yue
        val base = if (dir == "zh2yue") "说普通话" else "讲粤语"
        applyRecordButtonLabel(view, dir)
        val label = "按住$base"
        var waitingHint = false
        view.contentDescription = "$label。粤伴生活第一次轻点提示，第二次按住录音；粤学模式直接按住"
        view.setOnClickListener {
            if (busy) {
                tvHomeStatus.text = "上一句还在处理，请稍等。"
                return@setOnClickListener
            }
            if (recording) {
                stopAndProcess()
                return@setOnClickListener
            }
            if (!confirmAction(view, label, prompt, showButtonConfirmation = false)) return@setOnClickListener
            if (!hasMicPermission()) {
                pendingDirection = dir
                requestMicPermission()
                return@setOnClickListener
            }
            if (startRecording(dir)) {
                tapMode = true
                tvHomeStatus.text = "正在听……无障碍操作已启动，再点一下这个按钮结束。"
            }
        }
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    waitingHint = false
                    if (busy) {
                        tvHomeStatus.text = "上一句还在处理，请稍等。"
                        return@setOnTouchListener true
                    }
                    if (recording && tapMode) return@setOnTouchListener true
                    if (!recording) {
                        if (Prefs.mode(this) == "civic" && !isPendingAction(view)) {
                            waitingHint = true
                            return@setOnTouchListener true
                        }
                        clearPendingAction()
                        if (!hasMicPermission()) {
                            pendingDirection = dir
                            requestMicPermission()
                            return@setOnTouchListener true
                        }
                        startRecording(dir)
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (waitingHint) {
                        waitingHint = false
                        confirmAction(view, label, prompt, showButtonConfirmation = false)
                    } else if (recording) {
                        stopAndProcess()
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    waitingHint = false
                    if (recording && !tapMode) cancelRecording("已取消本次录音。")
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

                else -> false
            }
        }
    }

    private fun applyRecordButtonLabel(view: View, dir: String) {
        (view as? TextView)?.text = if (dir == "zh2yue") "按住说普通话" else "按住讲粤语"
    }

    private fun applyRecordingLabels() {
        applyRecordButtonLabel(findViewById(R.id.btn_hold_yue), "yue2zh")
        applyRecordButtonLabel(findViewById(R.id.btn_hold_zh), "zh2yue")
    }

    private fun recordViewFor(dir: String): View =
        findViewById(if (dir == "zh2yue") R.id.btn_hold_zh else R.id.btn_hold_yue)

    private fun hasMicPermission(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestMicPermission() {
        tvHomeStatus.text = "需要麦克风权限才能录音，正在申请……"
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
        val granted = grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED
        val dir = pendingDirection
        pendingDirection = null
        tvHomeStatus.text = if (granted) {
            if (dir != null && startRecording(dir)) {
                tapMode = true
                "麦克风已允许，正在听……再点一下按钮结束，或重新按住说话。"
            } else {
                "麦克风已允许。按住按钮说话，松开就翻译并播放。"
            }
        } else {
            "没有麦克风权限，无法录音。可点按钮再次申请，或到系统设置 → 应用 → 咩都通 → 权限 里开启。"
        }
    }

    @Suppress("DEPRECATION")
    private fun startRecording(dir: String): Boolean {
        stopPromptAudio()
        player.stop()
        val file = File(cacheDir, "hold_${System.currentTimeMillis()}.m4a")
        return try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else MediaRecorder()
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

            direction = dir
            recordFile = file
            recording = true
            activePerfId = ""
            tapMode = false
            Haptics.recordingStarted(this)
            (recordViewFor(dir) as? TextView)?.text = "松开结束"
            remainingSeconds = 30
            tvHomeTimer.visibility = View.VISIBLE
            tvHomeTimer.text = "正在听 · 剩余 30 秒"
            tvHomeStatus.text = "正在听……松开按钮结束。"
            handler.postDelayed(tick, 1000)
            handler.postDelayed(autoStop, MAX_RECORD_MS)
            true
        } catch (e: Exception) {
            releaseRecorder()
            file.delete()
            tvHomeStatus.text = "无法开始录音：${e.message ?: "麦克风被占用"}。请关闭其他录音应用后重试。"
            false
        }
    }

    private fun stopAndProcess() {
        if (!recording) return
        val releasedAt = SystemClock.elapsedRealtime()
        recording = false
        tapMode = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        tvHomeTimer.visibility = View.GONE

        val file = recordFile
        try {
            recorder?.stop()
        } catch (e: RuntimeException) {
            file?.delete()
            releaseRecorder()
            tvHomeStatus.text = "录音太短，请按住多说一会儿。"
            return
        }
        releaseRecorder()
        Haptics.recordingStopped(this)
        applyRecordingLabels()

        if (file == null || !file.exists() || file.length() < 2000) {
            file?.delete()
            tvHomeStatus.text = "录音太短，请按住多说一会儿。"
            return
        }

        processStartedAt = releasedAt
        textShownAt = 0L
        val requestId = "home-${++perfCounter}"
        activePerfId = requestId
        Log.i(
            "TranslationPerf",
            "phase=record_end request_id=$requestId direction=$direction " +
                "audio_bytes=${file.length()} finalize_ms=${SystemClock.elapsedRealtime() - releasedAt}",
        )
        lastAudioUrl = null
        btnReplay.visibility = View.GONE
        tvSource.text = "正在识别原话……"
        tvTranslated.text = "正在生成译文……"
        tvFaceSource.text = tvSource.text
        tvFaceTranslated.text = tvTranslated.text
        tvLatency.text = ""
        tvPlayStatus.text = ""
        cardResult.visibility = View.VISIBLE
        tvHomeStatus.text = "正在识别、翻译并准备语音……"
        upload(file, requestId)
    }

    private fun cancelRecording(message: String) {
        if (!recording) return
        recording = false
        tapMode = false
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        tvHomeTimer.visibility = View.GONE
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        releaseRecorder()
        Haptics.recordingStopped(this)
        applyRecordingLabels()
        recordFile?.delete()
        recordFile = null
        tvHomeStatus.text = message + "按住按钮可以重新录。"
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

    private fun upload(file: File, requestId: String) {
        if (busy) {
            file.delete()
            return
        }
        busy = true
        val dir = direction
        Thread {
            try {
                val result = ApiClient.pipeline(
                    file = file,
                    fileName = "hold.m4a",
                    sourceLang = sourceOf(dir),
                    targetLang = targetOf(dir),
                    requestId = requestId,
                    onAsr = { asrText ->
                        runOnUiThread {
                            if (requestId != activePerfId) return@runOnUiThread
                            val shown = asrText.ifBlank { "（没有识别到清晰人声）" }
                            tvSource.text = shown
                            tvFaceSource.text = shown
                            tvHomeStatus.text = "已识别原话，正在生成译文……"
                            Log.i(
                                "TranslationPerf",
                                "phase=asr_shown request_id=$requestId direction=$dir " +
                                    "release_to_asr_ms=${SystemClock.elapsedRealtime() - processStartedAt} asr=$asrText",
                            )
                        }
                    },
                    onTranslation = { asrText, translatedText ->
                        runOnUiThread {
                            if (requestId != activePerfId) return@runOnUiThread
                            showPipelineText(dir, asrText, translatedText, requestId)
                        }
                    },
                )
                runOnUiThread {
                    if (requestId != activePerfId) return@runOnUiThread
                    busy = false
                    onPipelineSuccess(dir, result, requestId)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (requestId != activePerfId) return@runOnUiThread
                    busy = false
                    tvHomeStatus.text = e.message ?: "转换失败，请重试。"
                    tvPlayStatus.text = "可以按住按钮重新录一句。"
                }
            } finally {
                file.delete()
            }
        }.start()
    }

    private fun showPipelineText(dir: String, asrText: String, translatedText: String, requestId: String) {
        if (textShownAt != 0L) return
        textShownAt = SystemClock.elapsedRealtime()
        val textMs = textShownAt - processStartedAt
        lastSource = asrText.ifBlank { "（没有识别到清晰人声）" }
        lastTranslated = translatedText.ifBlank { "（没有返回译文）" }
        lastDirectionLabel = if (dir == "zh2yue") "普通话 → 粤语" else "粤语 → 普通话"
        Prefs.setLastDirection(this, dir)

        tvSource.text = lastSource
        tvTranslated.text = lastTranslated
        tvFaceSource.text = lastSource
        tvFaceTranslated.text = lastTranslated
        cardResult.visibility = View.VISIBLE
        tvHomeStatus.text = "译文已显示，正在准备语音……"
        updateResultMode()

        history = HistoryStore.add(this, lastDirectionLabel, lastSource, lastTranslated)
        renderHistory()
        tvLatency.text = "松手到译文：$textMs ms · 等待声音"
        Log.i(
            "TranslationPerf",
            "phase=text_shown request_id=$requestId direction=$dir release_to_text_ms=$textMs " +
                "asr=$asrText translated=$translatedText",
        )
    }

    private fun onPipelineSuccess(dir: String, result: PipelineResult, requestId: String) {
        if (textShownAt == 0L) {
            showPipelineText(dir, result.asrText, result.translatedText, requestId)
        }
        lastAudioUrl = result.audioUrl
        btnReplay.visibility = View.VISIBLE
        tvHomeStatus.text = "转换完成。"
        if (Prefs.autoPlay(this)) {
            playAudio(result.audioUrl, measureLatency = true, requestId = requestId)
        } else {
            btnReplay.text = "▶ 重播"
            tvPlayStatus.text = "已关闭自动朗读，可点「重播」播放译文。"
            tvLatency.text = ""
        }
    }

    private fun sourceOf(dir: String) = if (dir == "zh2yue") "zh" else "yue"

    private fun targetOf(dir: String) = if (dir == "zh2yue") "yue" else "zh"

    private fun updateResultMode() {
        normalResult.visibility = if (faceMode) View.GONE else View.VISIBLE
        faceResult.visibility = if (faceMode) View.VISIBLE else View.GONE
    }

    private fun playAudio(url: String, measureLatency: Boolean, requestId: String = activePerfId) {
        btnReplay.text = "▶ 重播"
        tvPlayStatus.text = "正在播放译文……"
        player.playUrl(
            url,
            onError = { message ->
                if (requestId == activePerfId) tvPlayStatus.text = message
            },
            onComplete = {
                if (requestId == activePerfId) tvPlayStatus.text = "播放结束，可以点重播。"
            },
            onStarted = {
                if (requestId == activePerfId && measureLatency && processStartedAt > 0) {
                    val now = SystemClock.elapsedRealtime()
                    val textMs = textShownAt - processStartedAt
                    val soundMs = now - processStartedAt
                    tvLatency.text = "松手到译文：$textMs ms · 到第一声：$soundMs ms"
                    Log.i(
                        "TranslationPerf",
                        "phase=first_sound request_id=$requestId direction=$direction " +
                            "release_to_text_ms=$textMs release_to_first_sound_ms=$soundMs " +
                            "text_to_sound_ms=${now - textShownAt}",
                    )
                    Log.i("MiedoutongLatency", "release_to_first_sound_ms=$soundMs direction=$direction")
                }
            },
        )
    }

    // ---------- 常用语 / 求助卡 ----------

    private fun renderPhrases() {
        val scale = Prefs.fontScale(this)
        val contrast = Prefs.highContrast(this)

        phraseContainer.removeAllViews()
        for (phrase in LocalContent.phrases) {
            val item = layoutInflater.inflate(R.layout.item_phrase, phraseContainer, false)
            val zh = item.findViewById<TextView>(R.id.tv_mandarin)
            val yue = item.findViewById<TextView>(R.id.tv_cantonese)
            zh.text = phrase.mandarin
            yue.text = phrase.cantonese
            zh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
            yue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
            if (contrast) {
                zh.setTextColor(Color.BLACK)
                yue.setTextColor(Color.BLACK)
            }
            bindAction(item.findViewById(R.id.btn_play_zh), "听普通话", R.raw.prompt_play_zh) {
                player.playRaw(this, phrase.mandarinAudio, onError = { showToast(it) })
            }
            bindAction(item.findViewById(R.id.btn_play_yue), "听粤语", R.raw.prompt_play_yue) {
                player.playRaw(this, phrase.cantoneseAudio, onError = { showToast(it) })
            }
            phraseContainer.addView(item)
        }

        helpContainer.removeAllViews()
        LocalContent.helpCards.forEachIndexed { index, card ->
            val item = layoutInflater.inflate(R.layout.item_help_entry, helpContainer, false)
            val zh = item.findViewById<TextView>(R.id.tv_help_zh)
            val yue = item.findViewById<TextView>(R.id.tv_help_yue)
            zh.text = card.mandarin
            yue.text = card.cantonese
            zh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
            yue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
            if (contrast) {
                zh.setTextColor(Color.BLACK)
                yue.setTextColor(Color.parseColor("#222222"))
            }
            val prompt = when (index) {
                0 -> R.raw.prompt_help_card_general
                1 -> R.raw.prompt_help_card_lost
                else -> R.raw.prompt_help_card_contact
            }
            bindAction(item, card.mandarin, prompt) {
                startActivity(
                    Intent(this, HelpCardActivity::class.java)
                        .putExtra(HelpCardActivity.EXTRA_INDEX, index)
                )
            }
            helpContainer.addView(item)
        }
    }

    // ---------- 历史 ----------

    private fun renderHistory() {
        val scale = Prefs.fontScale(this)
        val contrast = Prefs.highContrast(this)
        historyContainer.removeAllViews()
        tvHistoryEmpty.visibility = if (history.isEmpty()) View.VISIBLE else View.GONE

        val timeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
        for (entry in history) {
            val item = layoutInflater.inflate(R.layout.item_history, historyContainer, false)
            item.findViewById<TextView>(R.id.tv_history_meta).text =
                "${entry.direction} · ${timeFormat.format(Date(entry.time))}"
            val source = item.findViewById<TextView>(R.id.tv_history_source)
            val translated = item.findViewById<TextView>(R.id.tv_history_translated)
            source.text = entry.source
            translated.text = entry.translated
            source.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            translated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
            if (contrast) {
                source.setTextColor(Color.parseColor("#222222"))
                translated.setTextColor(Color.BLACK)
            }

            val star = item.findViewById<TextView>(R.id.btn_star)
            star.text = if (entry.favorite) "★ 已收藏" else "☆ 收藏"
            val favoriteLabel = if (entry.favorite) "取消收藏" else "收藏"
            val favoritePrompt = if (entry.favorite) R.raw.prompt_unfavorite else R.raw.prompt_favorite
            bindAction(star, favoriteLabel, favoritePrompt) { toggleFavorite(entry.id) }
            bindAction(item.findViewById(R.id.btn_delete), "删除", R.raw.prompt_delete) {
                deleteHistory(entry.id)
            }
            historyContainer.addView(item)
        }
    }

    private fun toggleFavorite(id: Long) {
        val index = history.indexOfFirst { it.id == id }
        if (index < 0) return
        history[index] = history[index].copy(favorite = !history[index].favorite)
        HistoryStore.save(this, history)
        renderHistory()
    }

    private fun deleteHistory(id: Long) {
        history.removeAll { it.id == id }
        HistoryStore.save(this, history)
        renderHistory()
    }

    // ---------- 我的 ----------

    private fun initSettings() {
        val scale = Prefs.fontScale(this)
        val rate = Prefs.speechRate(this)
        bindingSettings = true
        findViewById<RadioButton>(
            when {
                scale < 0.95f -> R.id.rb_font_small
                scale > 1.1f -> R.id.rb_font_large
                else -> R.id.rb_font_normal
            }
        ).isChecked = true
        findViewById<RadioButton>(
            when {
                rate < 0.9f -> R.id.rb_rate_slow
                rate > 1.1f -> R.id.rb_rate_fast
                else -> R.id.rb_rate_normal
            }
        ).isChecked = true
        switchContrast.isChecked = Prefs.highContrast(this)
        findViewById<RadioButton>(
            if (Prefs.traditional(this)) R.id.rb_text_traditional else R.id.rb_text_simplified
        ).isChecked = true
        findViewById<RadioButton>(
            if (Prefs.autoPlay(this)) R.id.rb_autoplay_on else R.id.rb_autoplay_off
        ).isChecked = true
        findViewById<RadioButton>(
            if (Prefs.vibration(this)) R.id.rb_vibration_system else R.id.rb_vibration_off
        ).isChecked = true
        findViewById<RadioButton>(
            if (Prefs.showJyutping(this)) R.id.rb_jyutping_show else R.id.rb_jyutping_hide
        ).isChecked = true
        findViewById<RadioButton>(
            when (Prefs.defaultDirection(this)) {
                "yue2zh" -> R.id.rb_dir_yue2zh
                "zh2yue" -> R.id.rb_dir_zh2yue
                else -> R.id.rb_dir_last
            }
        ).isChecked = true
        bindingSettings = false

        bindSettingChoices(
            findViewById(R.id.rg_font),
            intArrayOf(R.id.rb_font_small, R.id.rb_font_normal, R.id.rb_font_large),
            arrayOf("小字号", "标准字号", "大字号"),
            intArrayOf(R.raw.prompt_font_small, R.raw.prompt_font_normal, R.raw.prompt_font_large),
        ) { checkedId ->
            val value = when (checkedId) {
                R.id.rb_font_small -> 0.9f
                R.id.rb_font_large -> 1.2f
                else -> 1f
            }
            Prefs.setFontScale(this, value)
            applyTypography()
        }

        bindSettingChoices(
            findViewById(R.id.rg_rate),
            intArrayOf(R.id.rb_rate_slow, R.id.rb_rate_normal, R.id.rb_rate_fast),
            arrayOf("慢速", "正常语速", "快速"),
            intArrayOf(R.raw.prompt_rate_slow, R.raw.prompt_rate_normal, R.raw.prompt_rate_fast),
        ) { checkedId ->
            val value = when (checkedId) {
                R.id.rb_rate_slow -> 0.8f
                R.id.rb_rate_fast -> 1.25f
                else -> 1f
            }
            Prefs.setSpeechRate(this, value)
            player.setRate(value)
        }

        bindSettingChoices(
            findViewById(R.id.rg_text_variant),
            intArrayOf(R.id.rb_text_simplified, R.id.rb_text_traditional),
            arrayOf("简体中文", "繁體中文"),
            intArrayOf(R.raw.prompt_text_simplified, R.raw.prompt_text_traditional),
        ) { checkedId ->
            Prefs.setTraditional(this, checkedId == R.id.rb_text_traditional)
            Lang.apply(window.decorView)
            renderDaily()
            renderPhrases()
            renderHistory()
        }

        bindSettingChoices(
            findViewById(R.id.rg_autoplay),
            intArrayOf(R.id.rb_autoplay_on, R.id.rb_autoplay_off),
            arrayOf("开启", "关闭"),
            intArrayOf(R.raw.prompt_autoplay_on, R.raw.prompt_autoplay_off),
        ) { checkedId ->
            Prefs.setAutoPlay(this, checkedId == R.id.rb_autoplay_on)
        }

        bindSettingChoices(
            findViewById(R.id.rg_vibration),
            intArrayOf(R.id.rb_vibration_system, R.id.rb_vibration_off),
            arrayOf("跟随系统", "关闭"),
            intArrayOf(R.raw.prompt_vibration_system, R.raw.prompt_vibration_off),
        ) { checkedId ->
            Prefs.setVibration(this, checkedId == R.id.rb_vibration_system)
        }

        bindSettingChoices(
            findViewById(R.id.rg_jyutping),
            intArrayOf(R.id.rb_jyutping_show, R.id.rb_jyutping_hide),
            arrayOf("显示", "隐藏"),
            intArrayOf(R.raw.prompt_jyutping_show, R.raw.prompt_jyutping_hide),
        ) { checkedId ->
            Prefs.setShowJyutping(this, checkedId == R.id.rb_jyutping_show)
            renderDaily()
        }

        bindSettingChoices(
            findViewById(R.id.rg_direction),
            intArrayOf(R.id.rb_dir_yue2zh, R.id.rb_dir_zh2yue, R.id.rb_dir_last),
            arrayOf("粤语转普通话", "普通话转粤语", "记住上次选择"),
            intArrayOf(R.raw.prompt_dir_yue2zh, R.raw.prompt_dir_zh2yue, R.raw.prompt_dir_last),
        ) { checkedId ->
            Prefs.setDefaultDirection(
                this,
                when (checkedId) {
                    R.id.rb_dir_yue2zh -> "yue2zh"
                    R.id.rb_dir_zh2yue -> "zh2yue"
                    else -> "last"
                },
            )
        }
    }

    private fun bindSettingChoices(
        group: RadioGroup,
        buttonIds: IntArray,
        labels: Array<String>,
        prompts: IntArray,
        onSelected: (Int) -> Unit,
    ) {
        var confirmedId = group.checkedRadioButtonId
        buttonIds.forEachIndexed { index, id ->
            val button = findViewById<RadioButton>(id)
            button.contentDescription = "${labels[index]}。粤伴生活需两次点击，粤学模式点一次"
            button.setOnClickListener {
                if (confirmAction(button, labels[index], prompts[index])) {
                    confirmedId = id
                    onSelected(id)
                } else {
                    group.check(confirmedId)
                }
            }
        }
    }

    private fun applyTypography() {
        clearPendingAction()
        val scale = Prefs.fontScale(this)
        tvSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        tvTranslated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        tvFaceSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        tvFaceTranslated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * scale)
        tvHomeTimer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        sceneTitles.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f * scale) }
        renderDaily()
        renderPhrases()
        renderHistory()
    }

    private fun applyTheme() {
        val contrast = Prefs.highContrast(this)
        findViewById<View>(R.id.main_root).setBackgroundColor(
            if (contrast) Color.WHITE else getColor(R.color.app_background)
        )
        findViewById<View>(R.id.bottom_nav).setBackgroundColor(
            if (contrast) Color.WHITE else getColor(R.color.app_surface)
        )
        val strong = if (contrast) Color.BLACK else getColor(R.color.app_text)
        val muted = if (contrast) Color.parseColor("#222222") else getColor(R.color.app_muted)
        tvSource.setTextColor(muted)
        tvFaceSource.setTextColor(muted)
        tvTranslated.setTextColor(strong)
        tvFaceTranslated.setTextColor(strong)
        tvHomeStatus.setTextColor(muted)
        tvPlayStatus.setTextColor(muted)
        tvLatency.setTextColor(muted)
        tvHomeTimer.setTextColor(if (contrast) Color.BLACK else getColor(R.color.app_primary))
        tvHistoryEmpty.setTextColor(muted)
        tvDailyYue.setTextColor(strong)
        tvDailyMandarin.setTextColor(muted)
        tvDailyScene.setTextColor(strong)
        if (daily != null) renderDaily()
        showPage(currentPage)
        applyMode()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showToast(message: String) {
        Toast.makeText(this, Lang.tr(this, message), Toast.LENGTH_SHORT).show()
    }

    override fun onResume() {
        super.onResume()
        if (homeMode == "learn" && ::tvDailyYue.isInitialized) renderDaily()
    }

    override fun onStop() {
        // 离开 App 时结束录音并释放麦克风
        if (recording) cancelRecording("App 已切到后台，已结束本次录音。")
        super.onStop()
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
        private const val REQUEST_MIC = 3001
        private const val MAX_RECORD_MS = 30_000L
    }
}
