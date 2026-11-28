package com.xiangyin.miedoutong

import android.Manifest
import android.app.Activity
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
class MainActivity : Activity() {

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
    private lateinit var modeCivic: TextView
    private lateinit var modeLearn: TextView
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
    private var pressStartedAt = 0L
    private var processStartedAt = 0L
    private var remainingSeconds = 30

    private val handler = Handler(Looper.getMainLooper())
    private val player = AudioPlayer()

    /** 播放区按钮的四种状态：无音频 / 播放中 / 已暂停 / 播完可重播。 */
    private enum class PlayState { NONE, PLAYING, PAUSED, ENDED }

    private var playState = PlayState.NONE
    private var activeHoldView: Button? = null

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
        modeCivic.setOnClickListener { switchMode("civic") }
        modeLearn.setOnClickListener { switchMode("learn") }
        findViewById<View>(R.id.btn_help).setOnClickListener {
            startActivity(Intent(this, HelpCenterActivity::class.java))
        }
        bindSceneCards()
        btnDailyPlay.setOnClickListener {
            val item = daily ?: return@setOnClickListener
            player.playRaw(this, item.audio, onError = { showToast(it) })
        }
        applyMode()

        attachHold(findViewById(R.id.btn_hold_yue), "yue2zh")
        attachHold(findViewById(R.id.btn_hold_zh), "zh2yue")

        findViewById<View>(R.id.btn_replay).setOnClickListener {
            onPlaybackButtonClick()
        }
        findViewById<View>(R.id.btn_more).setOnClickListener {
            startActivity(Intent(this, ConversationActivity::class.java))
        }

        switchFace.setOnCheckedChangeListener { _, checked ->
            faceMode = checked
            updateResultMode()
        }
        switchContrast.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            Prefs.setHighContrast(this, checked)
            applyTheme()
            renderPhrases()
            renderHistory()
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
        modeCivic = findViewById(R.id.mode_civic)
        modeLearn = findViewById(R.id.mode_learn)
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
        for (index in navIds.indices) {
            findViewById<View>(navIds[index]).setOnClickListener {
                if (recording) {
                    cancelRecording("切换页面，已结束本次录音。")
                }
                showPage(index)
            }
        }
    }

    private fun showPage(index: Int) {
        currentPage = index
        val pageIds = intArrayOf(R.id.page_home, R.id.page_phrases, R.id.page_history, R.id.page_profile)
        val iconIds = intArrayOf(R.id.icon_home, R.id.icon_phrases, R.id.icon_history, R.id.icon_profile)
        val labelIds = intArrayOf(R.id.label_home, R.id.label_phrases, R.id.label_history, R.id.label_profile)
        val pillIds = intArrayOf(
            R.id.nav_home_pill, R.id.nav_phrases_pill, R.id.nav_history_pill, R.id.nav_profile_pill
        )

        for (i in pageIds.indices) {
            val selected = i == index
            findViewById<View>(pageIds[i]).visibility = if (selected) View.VISIBLE else View.GONE
            val color = navColor(selected)
            // 浅绿底只包住图标；未选中时清掉底色
            findViewById<View>(pillIds[i]).setBackgroundResource(
                if (selected) R.drawable.bg_nav_selected else 0
            )
            findViewById<ImageView>(iconIds[i]).apply {
                imageTintList = ColorStateList.valueOf(color)
                isSelected = selected
            }
            findViewById<TextView>(labelIds[i]).apply {
                setTextColor(color)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isSelected = selected
            }
        }
    }

    private fun navColor(selected: Boolean): Int {
        val contrast = Prefs.highContrast(this)
        return when {
            selected -> if (contrast) Color.BLACK else getColor(R.color.app_accent)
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
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * Prefs.fontScale(this))
        sceneTitles.add(titleView)
        card.findViewById<ImageView>(R.id.iv_scene).apply {
            setImageResource(imageId)
            contentDescription = title
        }
        card.setOnClickListener { action() }
    }

    // ---------- 模式切换 / 每日一句 ----------

    private fun switchMode(mode: String) {
        if (homeMode == mode) return
        homeMode = mode
        Prefs.setMode(this, mode)
        applyMode()
    }

    private fun applyMode() {
        val civic = homeMode == "civic"
        val unselectedColor =
            if (Prefs.highContrast(this)) Color.BLACK else getColor(R.color.app_text)

        modeCivic.apply {
            setBackgroundResource(if (civic) R.drawable.bg_mode_selected else 0)
            setTextColor(if (civic) Color.WHITE else unselectedColor)
            typeface = if (civic) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        modeLearn.apply {
            setBackgroundResource(if (civic) 0 else R.drawable.bg_mode_selected)
            setTextColor(if (civic) unselectedColor else Color.WHITE)
            typeface = if (civic) Typeface.DEFAULT else Typeface.DEFAULT_BOLD
        }
        sectionCivic.visibility = if (civic) View.VISIBLE else View.GONE
        sectionLearn.visibility = if (civic) View.GONE else View.VISIBLE
        if (!civic) renderDaily()
    }

    /** 按手机本地日期取句：同一天重开仍是同一句，换一天换一句。 */
    private fun renderDaily() {
        val sentences = LocalContent.dailySentences
        val item = sentences[Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % sentences.size]
        daily = item
        val scale = Prefs.fontScale(this)
        tvDailyYue.text = item.cantonese
        tvDailyJyutping.text = item.jyutping
        tvDailyMandarin.text = item.mandarin
        tvDailyScene.text = item.scene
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
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (busy) {
                        tvHomeStatus.text = "上一句还在处理，请稍等。"
                        return@setOnTouchListener true
                    }
                    if (recording && tapMode) {
                        return@setOnTouchListener true
                    }
                    if (!recording) {
                        if (!hasMicPermission()) {
                            pendingDirection = dir
                            requestMicPermission()
                            return@setOnTouchListener true
                        }
                        if (startRecording(dir)) {
                            pressStartedAt = SystemClock.elapsedRealtime()
                            setRecordingUi(v)
                        }
                    }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (recording) {
                        if (tapMode) {
                            stopAndProcess()
                        } else if (SystemClock.elapsedRealtime() - pressStartedAt < TAP_MODE_THRESHOLD_MS) {
                            tapMode = true
                            tvHomeStatus.text = "正在听……再点一下这个按钮结束。"
                        } else {
                            stopAndProcess()
                        }
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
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
        tvHomeStatus.text = if (granted) {
            "麦克风已允许。按住按钮说话，松开就翻译并播放。"
        } else {
            "没有麦克风权限，无法录音。可点按钮再次申请，或到系统设置 → 应用 → 咩都通 → 权限 里开启。"
        }
    }

    @Suppress("DEPRECATION")
    private fun startRecording(dir: String): Boolean {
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
            tapMode = false
            remainingSeconds = 30
            tvHomeTimer.visibility = View.VISIBLE
            tvHomeTimer.text = "正在听 · 剩余 30 秒"
            tvHomeStatus.text = "正在录音……松开按钮结束。"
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
        recording = false
        tapMode = false
        clearRecordingUi()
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

        if (file == null || !file.exists() || file.length() < 2000) {
            file?.delete()
            tvHomeStatus.text = "录音太短，请按住多说一会儿。"
            return
        }

        processStartedAt = SystemClock.elapsedRealtime()
        tvHomeStatus.text = "正在识别、翻译并准备语音……"
        upload(file)
    }

    private fun cancelRecording(message: String) {
        if (!recording) return
        recording = false
        tapMode = false
        clearRecordingUi()
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        tvHomeTimer.visibility = View.GONE
        try {
            recorder?.stop()
        } catch (_: Exception) {
        }
        releaseRecorder()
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

    // ---------- 录音按钮状态 ----------

    /** 录音中：按钮变陶红实底、白字白麦克风，文字与无障碍说明同步。 */
    private fun setRecordingUi(view: View) {
        val button = view as? Button ?: return
        activeHoldView = button
        button.setBackgroundResource(R.drawable.bg_hold_recording)
        button.setTextColor(Color.WHITE)
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_mic_white, 0, 0)
        button.compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
        button.setText(R.string.recording_state)
        button.contentDescription = getString(R.string.recording_state)
    }

    /** 录音结束 / 取消后恢复奶白底茶褐字，图标与说明回到“按住说话”。 */
    private fun clearRecordingUi() {
        val button = activeHoldView ?: return
        activeHoldView = null
        val contrast = Prefs.highContrast(this)
        val label = if (button.id == R.id.btn_hold_yue) "按住讲粤语" else "按住说普通话"
        button.setBackgroundResource(R.drawable.bg_hold_white)
        button.setTextColor(if (contrast) Color.BLACK else getColor(R.color.app_text))
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_mic_green, 0, 0)
        button.compoundDrawableTintList = ColorStateList.valueOf(
            if (contrast) Color.BLACK else getColor(R.color.app_accent)
        )
        button.text = label
        button.contentDescription = label
    }

    private fun upload(file: File) {
        if (busy) {
            file.delete()
            return
        }
        busy = true
        val dir = direction
        Thread {
            try {
                val result = ApiClient.pipeline(file, "hold.m4a", sourceOf(dir), targetOf(dir))
                runOnUiThread {
                    busy = false
                    onPipelineSuccess(dir, result)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    busy = false
                    tvHomeStatus.text = e.message ?: "转换失败，请重试。"
                    tvPlayStatus.text = "可以按住按钮重新录一句。"
                }
            } finally {
                file.delete()
            }
        }.start()
    }

    private fun onPipelineSuccess(dir: String, result: PipelineResult) {
        lastSource = result.asrText.ifBlank { "（没有识别到清晰人声）" }
        lastTranslated = result.translatedText.ifBlank { "（没有返回译文）" }
        lastDirectionLabel = if (dir == "zh2yue") "普通话 → 粤语" else "粤语 → 普通话"
        lastAudioUrl = result.audioUrl

        tvSource.text = lastSource
        tvTranslated.text = lastTranslated
        tvFaceSource.text = lastSource
        tvFaceTranslated.text = lastTranslated
        cardResult.visibility = View.VISIBLE
        tvHomeStatus.text = "转换完成。"
        updateResultMode()

        history = HistoryStore.add(this, lastDirectionLabel, lastSource, lastTranslated)
        renderHistory()

        playAudio(result.audioUrl, measureLatency = true)
    }

    private fun sourceOf(dir: String) = if (dir == "zh2yue") "zh" else "yue"

    private fun targetOf(dir: String) = if (dir == "zh2yue") "yue" else "zh"

    private fun updateResultMode() {
        normalResult.visibility = if (faceMode) View.GONE else View.VISIBLE
        faceResult.visibility = if (faceMode) View.VISIBLE else View.GONE
    }

    /** 按当前播放状态切换按钮：播放中→暂停，暂停→继续，播完→重播。 */
    private fun onPlaybackButtonClick() {
        val url = lastAudioUrl ?: return
        when (playState) {
            PlayState.PLAYING -> {
                player.pause()
                playState = PlayState.PAUSED
                tvPlayStatus.text = "已暂停，点继续播放接着听。"
            }
            PlayState.PAUSED -> {
                player.resume()
                playState = PlayState.PLAYING
                tvPlayStatus.text = "正在播放译文……"
            }
            PlayState.ENDED, PlayState.NONE -> {
                playAudio(url, measureLatency = false)
                return
            }
        }
        updatePlaybackUi()
    }

    /** 图标、文字、无障碍说明三者跟随同一个状态，避免互相矛盾。 */
    private fun updatePlaybackUi() {
        val (iconRes, label) = when (playState) {
            PlayState.PLAYING -> R.drawable.ic_pause to getString(R.string.pause_audio)
            PlayState.PAUSED -> R.drawable.ic_play to getString(R.string.resume_audio)
            PlayState.ENDED -> R.drawable.ic_replay to getString(R.string.replay_audio)
            PlayState.NONE -> R.drawable.ic_play to getString(R.string.play_audio)
        }
        btnReplay.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        btnReplay.text = label
        btnReplay.contentDescription = label
        btnReplay.visibility = if (lastAudioUrl == null) View.GONE else View.VISIBLE
        val tint = if (Prefs.highContrast(this)) Color.BLACK else getColor(R.color.app_accent)
        btnReplay.compoundDrawableTintList = ColorStateList.valueOf(tint)
        btnReplay.setTextColor(tint)
    }

    private fun playAudio(url: String, measureLatency: Boolean) {
        playState = PlayState.PLAYING
        updatePlaybackUi()
        tvPlayStatus.text = "正在播放译文……"
        player.playUrl(
            url,
            onError = { message ->
                playState = PlayState.NONE
                updatePlaybackUi()
                tvPlayStatus.text = message
            },
            onComplete = {
                playState = PlayState.ENDED
                updatePlaybackUi()
                tvPlayStatus.text = "播放结束，可以点重播。"
            },
            onStarted = {
                playState = PlayState.PLAYING
                updatePlaybackUi()
                tvPlayStatus.text = "正在播放译文……"
                if (measureLatency && processStartedAt > 0) {
                    val ms = SystemClock.elapsedRealtime() - processStartedAt
                    tvLatency.text = "松手到第一声：$ms ms（整句处理，不是流式）"
                    Log.i("MiedoutongLatency", "release_to_first_sound_ms=$ms direction=$direction")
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
            item.findViewById<View>(R.id.btn_play_zh).setOnClickListener {
                player.playRaw(this, phrase.mandarinAudio, onError = { showToast(it) })
            }
            item.findViewById<View>(R.id.btn_play_yue).setOnClickListener {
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
            item.setOnClickListener {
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
            star.setOnClickListener { toggleFavorite(entry.id) }
            item.findViewById<View>(R.id.btn_delete).setOnClickListener { deleteHistory(entry.id) }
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
        bindingSettings = false

        findViewById<RadioGroup>(R.id.rg_font).setOnCheckedChangeListener { _, checkedId ->
            if (bindingSettings) return@setOnCheckedChangeListener
            val value = when (checkedId) {
                R.id.rb_font_small -> 0.9f
                R.id.rb_font_large -> 1.2f
                else -> 1f
            }
            Prefs.setFontScale(this, value)
            applyTypography()
        }

        findViewById<RadioGroup>(R.id.rg_rate).setOnCheckedChangeListener { _, checkedId ->
            if (bindingSettings) return@setOnCheckedChangeListener
            val value = when (checkedId) {
                R.id.rb_rate_slow -> 0.8f
                R.id.rb_rate_fast -> 1.25f
                else -> 1f
            }
            Prefs.setSpeechRate(this, value)
            player.setRate(value)
        }
    }

    private fun applyTypography() {
        val scale = Prefs.fontScale(this)
        tvSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        tvTranslated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        tvFaceSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        tvFaceTranslated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * scale)
        tvHomeTimer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        findViewById<TextView>(R.id.tv_brand).setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        modeCivic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        modeLearn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        findViewById<TextView>(R.id.btn_help).setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        findViewById<TextView>(R.id.tv_translation_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        findViewById<TextView>(R.id.tv_translation_hint).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        switchFace.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        tvHomeStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        intArrayOf(R.id.tv_direction_yue, R.id.tv_direction_zh).forEach {
            findViewById<TextView>(it).setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
        }
        intArrayOf(R.id.tv_direction_yue_hint, R.id.tv_direction_zh_hint).forEach {
            findViewById<TextView>(it).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        }
        intArrayOf(R.id.btn_hold_yue, R.id.btn_hold_zh).forEach {
            findViewById<TextView>(it).setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
        }
        findViewById<TextView>(R.id.tv_life_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        // 底部标签随字号放大，但设上限，避免放大系统字体后挤成两行被截断
        val navLabelSize = minOf(11f * scale, 12.5f)
        intArrayOf(R.id.label_home, R.id.label_phrases, R.id.label_history, R.id.label_profile)
            .forEach { findViewById<TextView>(it).setTextSize(TypedValue.COMPLEX_UNIT_SP, navLabelSize) }
        sceneTitles.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale) }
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
        intArrayOf(
            R.id.tv_brand, R.id.tv_translation_title, R.id.tv_direction_yue,
            R.id.tv_direction_zh, R.id.tv_life_title
        ).forEach { findViewById<TextView>(it).setTextColor(strong) }
        intArrayOf(R.id.tv_translation_hint, R.id.tv_direction_yue_hint, R.id.tv_direction_zh_hint)
            .forEach { findViewById<TextView>(it).setTextColor(muted) }
        sceneTitles.forEach { it.setTextColor(strong) }
        switchFace.setTextColor(muted)
        findViewById<TextView>(R.id.btn_more).setTextColor(
            if (contrast) Color.BLACK else getColor(R.color.app_accent)
        )
        if (!recording) {
            val tint = if (contrast) Color.BLACK else getColor(R.color.app_accent)
            intArrayOf(R.id.btn_hold_yue, R.id.btn_hold_zh).forEach {
                findViewById<Button>(it).apply {
                    setTextColor(strong)
                    compoundDrawableTintList = ColorStateList.valueOf(tint)
                }
            }
        }
        tvHomeTimer.setTextColor(if (contrast) Color.BLACK else getColor(R.color.app_accent))
        tvHistoryEmpty.setTextColor(muted)
        tvDailyYue.setTextColor(strong)
        tvDailyMandarin.setTextColor(muted)
        tvDailyScene.setTextColor(strong)
        if (daily != null) renderDaily()
        showPage(currentPage)
        updatePlaybackUi()
        applyMode()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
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
        private const val TAP_MODE_THRESHOLD_MS = 450L
    }
}
