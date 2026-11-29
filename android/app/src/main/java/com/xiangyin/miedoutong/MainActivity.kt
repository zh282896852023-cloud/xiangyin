package com.xiangyin.miedoutong

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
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
import android.widget.ScrollView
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

    override val showModeBar: Boolean = false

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
    private lateinit var learnBanner: View
    private lateinit var learnBannerImageBox: View
    private lateinit var btnHoldLearn: View
    private lateinit var tvLearnHoldTitle: TextView
    private lateinit var tvLearnHoldSub: TextView
    private lateinit var btnHoldLearnYue: View
    private lateinit var tvLearnHoldTitleYue: TextView
    private lateinit var tvLearnHoldSubYue: TextView
    private lateinit var tvDailyDate: TextView

    // 全局品牌栏 / 常用语筛选 / 历史标签
    private lateinit var appHeader: View
    private lateinit var brandMark: View
    private lateinit var phrasesScroll: ScrollView
    private lateinit var phraseHero: View
    private lateinit var ivPhraseDeco: ImageView
    private lateinit var chipAll: TextView
    private lateinit var chipTravel: TextView
    private lateinit var chipPolite: TextView
    private var phraseFilter = "all"
    private var phraseStatus: TextView? = null
    private lateinit var tvHistoryTitle: TextView
    private lateinit var tabAll: View
    private lateinit var tabFav: View
    private lateinit var tvTabAll: TextView
    private lateinit var tvTabFav: TextView
    private lateinit var tvCountAll: TextView
    private lateinit var tvCountFav: TextView
    private lateinit var ivTabAllIcon: ImageView
    private lateinit var ivTabFavIcon: ImageView
    private lateinit var underlineAll: View
    private lateinit var underlineFav: View
    private lateinit var historyEmpty: View
    private lateinit var tvHistoryEmptyTitle: TextView
    private lateinit var tvHistoryEmptyDesc: TextView
    private lateinit var btnHistoryHome: View
    private lateinit var ivHistoryArt: ImageView
    private lateinit var historyScroll: ScrollView
    private lateinit var historyHintRow: View
    private lateinit var tvHistoryHint: TextView
    private var historyFavOnly = false

    // 「我的」双页签设置页
    private lateinit var profileTvBrand: TextView
    private lateinit var profileModeCivic: TextView
    private lateinit var profileModeLearn: TextView
    private lateinit var profileModeSwitch: View
    private lateinit var tabDisplay: View
    private lateinit var tabRecord: View
    private lateinit var tabIconDisplay: ImageView
    private lateinit var tabIconRecord: ImageView
    private lateinit var tabTextDisplay: TextView
    private lateinit var tabTextRecord: TextView
    private lateinit var tabUnderlineDisplay: View
    private lateinit var tabUnderlineRecord: View
    private lateinit var contentDisplay: View
    private lateinit var contentRecord: View
    private lateinit var tvPreviewYue: TextView
    private lateinit var tvPreviewJyutping: TextView
    private lateinit var ivPreview: ImageView
    private lateinit var switchAutoread: Switch
    private lateinit var switchVibrate: Switch
    private lateinit var switchJyutping: Switch
    private var currentTab = 0 // 0=显示与朗读 1=录音与翻译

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
        // 骑楼横幅按约 1.9:1 显示；文字过高时由外层自适应增高，不裁切。
        learnBannerImageBox.layoutParams.height =
            (resources.displayMetrics.widthPixels / 1.9f).toInt()

        homeMode = Prefs.mode(this)
        modeCivic.setOnClickListener { switchMode("civic") }
        modeLearn.setOnClickListener { switchMode("learn") }
        profileModeCivic.setOnClickListener { switchMode("civic") }
        profileModeLearn.setOnClickListener { switchMode("learn") }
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
        bindLearnHold()

        bindAction(findViewById(R.id.btn_replay), "重播", R.raw.prompt_replay) {
            onPlaybackButtonClick()
        }
        bindAction(findViewById(R.id.btn_more), "选择已有录音或输入文字", R.raw.prompt_more) {
            startActivity(
                Intent(this, ConversationActivity::class.java)
                    .putExtra(ConversationActivity.EXTRA_DIRECTION, resolveInitialDirection())
            )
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
                refreshProfilePreview()
                renderPhrases()
                renderHistory()
            } else {
                switchContrast.isChecked = Prefs.highContrast(this)
            }
        }

        initSettings()
        initNavigation()
        initPhraseFilters()
        initHistoryTabs()
        applyTheme()

        history = HistoryStore.load(this)
        renderPhrases()
        renderHistory()
        applyTypography()
        showPage(intent.getIntExtra(EXTRA_PAGE, 0).coerceIn(0, 3))
    }

    /** 从二级页底部导航回到首页时复用当前实例并定位页签。 */
    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        intent ?: return
        setIntent(intent)
        showPage(intent.getIntExtra(EXTRA_PAGE, 0).coerceIn(0, 3))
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
        appHeader = findViewById(R.id.app_header)
        brandMark = findViewById(R.id.brand_mark)
        phrasesScroll = findViewById(R.id.phrases_scroll)
        phraseHero = findViewById(R.id.phrase_hero)
        ivPhraseDeco = findViewById(R.id.iv_phrase_deco)
        chipAll = findViewById(R.id.chip_all)
        chipTravel = findViewById(R.id.chip_travel)
        chipPolite = findViewById(R.id.chip_polite)
        tvHistoryTitle = findViewById(R.id.tv_history_title)
        tabAll = findViewById(R.id.tab_all)
        tabFav = findViewById(R.id.tab_fav)
        tvTabAll = findViewById(R.id.tv_tab_all)
        tvTabFav = findViewById(R.id.tv_tab_fav)
        tvCountAll = findViewById(R.id.tv_count_all)
        tvCountFav = findViewById(R.id.tv_count_fav)
        ivTabAllIcon = findViewById(R.id.iv_tab_all_icon)
        ivTabFavIcon = findViewById(R.id.iv_tab_fav_icon)
        underlineAll = findViewById(R.id.underline_all)
        underlineFav = findViewById(R.id.underline_fav)
        historyEmpty = findViewById(R.id.history_empty)
        tvHistoryEmptyTitle = findViewById(R.id.tv_history_empty_title)
        tvHistoryEmptyDesc = findViewById(R.id.tv_history_empty_desc)
        btnHistoryHome = findViewById(R.id.btn_history_home)
        ivHistoryArt = findViewById(R.id.iv_history_art)
        historyScroll = findViewById(R.id.history_scroll)
        historyHintRow = findViewById(R.id.history_hint_row)
        tvHistoryHint = findViewById(R.id.tv_history_hint)
        switchFace = findViewById(R.id.switch_face)
        switchContrast = findViewById(R.id.switch_contrast)
        sectionCivic = findViewById(R.id.section_civic)
        sectionLearn = findViewById(R.id.section_learn)
        modeCivic = findViewById(R.id.mode_civic)
        modeLearn = findViewById(R.id.mode_learn)
        tvDailyYue = findViewById(R.id.tv_daily_yue)
        tvDailyJyutping = findViewById(R.id.tv_daily_jyutping)
        tvDailyMandarin = findViewById(R.id.tv_daily_mandarin)
        tvDailyScene = findViewById(R.id.tv_daily_scene)
        btnDailyPlay = findViewById(R.id.btn_daily_play)
        learnBanner = findViewById(R.id.learn_banner)
        learnBannerImageBox = findViewById(R.id.learn_banner_image_box)
        btnHoldLearn = findViewById(R.id.btn_hold_learn)
        tvLearnHoldTitle = findViewById(R.id.tv_learn_hold_title)
        tvLearnHoldSub = findViewById(R.id.tv_learn_hold_sub)
        btnHoldLearnYue = findViewById(R.id.btn_hold_learn_yue)
        tvLearnHoldTitleYue = findViewById(R.id.tv_learn_hold_title_yue)
        tvLearnHoldSubYue = findViewById(R.id.tv_learn_hold_sub_yue)
        tvDailyDate = findViewById(R.id.tv_daily_date)

        profileTvBrand = findViewById(R.id.profile_tv_brand)
        profileModeCivic = findViewById(R.id.profile_mode_civic)
        profileModeLearn = findViewById(R.id.profile_mode_learn)
        profileModeSwitch = findViewById(R.id.profile_mode_switch)
        tabDisplay = findViewById(R.id.tab_display)
        tabRecord = findViewById(R.id.tab_record)
        tabIconDisplay = findViewById(R.id.tab_icon_display)
        tabIconRecord = findViewById(R.id.tab_icon_record)
        tabTextDisplay = findViewById(R.id.tab_text_display)
        tabTextRecord = findViewById(R.id.tab_text_record)
        tabUnderlineDisplay = findViewById(R.id.tab_underline_display)
        tabUnderlineRecord = findViewById(R.id.tab_underline_record)
        contentDisplay = findViewById(R.id.profile_content_display)
        contentRecord = findViewById(R.id.profile_content_record)
        tvPreviewYue = findViewById(R.id.tv_preview_yue)
        tvPreviewJyutping = findViewById(R.id.tv_preview_jyutping)
        ivPreview = findViewById(R.id.iv_preview)
        switchAutoread = findViewById(R.id.switch_autoread)
        switchVibrate = findViewById(R.id.switch_vibrate)
        switchJyutping = findViewById(R.id.switch_jyutping)
    }

    // ---------- 底部导航 ----------

    private fun initNavigation() {
        val navIds = intArrayOf(R.id.nav_home, R.id.nav_phrases, R.id.nav_history, R.id.nav_profile)
        val labels = arrayOf("首页", "常用语", "历史", "设置")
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
        // 「我的」保留自己的品牌页头，其余页共用固定顶部品牌栏。
        appHeader.visibility = if (index == 3) View.GONE else View.VISIBLE
        val pageIds = intArrayOf(R.id.page_home, R.id.page_phrases, R.id.page_history, R.id.page_profile)
        val iconIds = intArrayOf(R.id.icon_home, R.id.icon_phrases, R.id.icon_history, R.id.icon_profile)
        val labelIds = intArrayOf(R.id.label_home, R.id.label_phrases, R.id.label_history, R.id.label_profile)
        val labelStrings = intArrayOf(R.string.nav_home, R.string.nav_phrases, R.string.nav_history, R.string.nav_settings)
        val pillIds = intArrayOf(
            R.id.nav_home_pill, R.id.nav_phrases_pill, R.id.nav_history_pill, R.id.nav_profile_pill
        )

        for (i in pageIds.indices) {
            val selected = i == index
            findViewById<View>(pageIds[i]).visibility = if (selected) View.VISIBLE else View.GONE
            val color = navColor(selected)
            // 选中时用主题浅色底包住图标，未选中清掉底色
            findViewById<View>(pillIds[i]).background = if (selected) {
                val palette = Theme.palette(this)
                if (palette.highContrast) {
                    Theme.rectStroke(this, Color.WHITE, Color.BLACK, 1, 999)
                } else {
                    Theme.rect(this, palette.selectedBg, 999)
                }
            } else {
                null
            }
            findViewById<ImageView>(iconIds[i]).apply {
                imageTintList = ColorStateList.valueOf(color)
                isSelected = selected
            }
            findViewById<TextView>(labelIds[i]).apply {
                text = disp(getString(labelStrings[i]))
                setTextColor(color)
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isSelected = selected
            }
        }
        applySettingsNav(index == 3)
    }

    /** 底部「设置」齿轮：按当前模式换用砖红/浅绿齿轮，保留图片自身配色（不做 tint）。 */
    private fun applySettingsNav(selected: Boolean) {
        val civic = homeMode == "civic"
        findViewById<ImageView>(R.id.icon_profile).apply {
            setImageResource(if (civic) R.drawable.ic_settings_civic else R.drawable.ic_settings_learn)
            imageTintList = null
            isSelected = selected
        }
        findViewById<TextView>(R.id.label_profile).apply {
            text = disp(getString(R.string.nav_settings))
            setTextColor(navColor(selected))
            typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun navColor(selected: Boolean): Int {
        val palette = Theme.palette(this)
        return when {
            selected -> palette.accent
            palette.highContrast -> Color.BLACK
            else -> palette.muted
        }
    }

    private fun bindSceneCards() {
        sceneTitles.clear()
        bindSceneCard(R.id.card_notice, "拍照听通知", R.drawable.ic_life_notice_camera) {
            startActivity(Intent(this, NoticeActivity::class.java))
        }
        bindSceneCard(R.id.card_hospital, "医院沟通", R.drawable.ic_life_hospital) {
            openLifeScene(LifeSceneActivity.SCENE_HOSPITAL)
        }
        bindSceneCard(R.id.card_market, "买菜购物", R.drawable.ic_life_shopping_basket) {
            openLifeScene(LifeSceneActivity.SCENE_SHOPPING)
        }
        bindSceneCard(R.id.card_bus, "出行问路", R.drawable.ic_life_transit) {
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
            // 图标仅作装饰，整张卡片由场景名称统一朗读一次。
            contentDescription = null
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            imageTintList = null
            setColorFilter(null)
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

    private fun switchMode(mode: String) {
        if (homeMode == mode) return
        homeMode = mode
        Prefs.setMode(this, mode)
        applyMode()
        applyTheme()
        refreshProfilePreview()
    }

    private fun applyMode() {
        val civic = homeMode == "civic"
        val palette = Theme.palette(this)
        val unselectedColor = palette.muted

        fun styleTab(tab: TextView, selected: Boolean) {
            tab.background = if (selected) Theme.rect(this, palette.accent, 8) else null
            tab.setTextColor(if (selected) Color.WHITE else unselectedColor)
            tab.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        styleTab(modeCivic, civic)
        styleTab(modeLearn, !civic)
        styleTab(profileModeCivic, civic)
        styleTab(profileModeLearn, !civic)
        modeCivic.text = disp("粤伴生活")
        modeLearn.text = disp("粤学模式")
        profileModeCivic.text = disp("粤伴生活")
        profileModeLearn.text = disp("粤学模式")
        profileModeSwitch.background = Theme.rectStroke(this, palette.illustrationLight, palette.border, 1, 12)

        sectionCivic.visibility = if (civic) View.VISIBLE else View.GONE
        sectionLearn.visibility = if (civic) View.GONE else View.VISIBLE
        // 粤学首页不显示「需要帮助」；粤伴生活保留原有显眼帮助入口。
        findViewById<View>(R.id.btn_help).visibility = if (civic) View.VISIBLE else View.GONE
        learnBanner.visibility = if (civic) View.GONE else View.VISIBLE
        btnHoldLearn.visibility = if (civic) View.GONE else View.VISIBLE
        btnHoldLearnYue.visibility = if (civic) View.GONE else View.VISIBLE
        findViewById<View>(R.id.card_hold_yue).visibility = if (civic) View.VISIBLE else View.GONE
        findViewById<View>(R.id.card_hold_zh).visibility = if (civic) View.VISIBLE else View.GONE
        findViewById<View>(R.id.tv_translation_hint).visibility = if (civic) View.VISIBLE else View.GONE
        if (!civic) {
            bindLearnHold()
            renderDaily()
        }
        applySettingsNav(currentPage == 3)
        refreshHomeRecordLabels()
    }

    private fun bindLearnHold() {
        if (!::btnHoldLearn.isInitialized) return
        // 粤学首页两个入口：普通话→粤语译文；粤语→保留说话人原意与用词，以粤语音色播报
        attachHold(btnHoldLearn, "zh2yue")
        attachHold(btnHoldLearnYue, "yue2yue")
        updateLearnBar()
    }

    /** 粤学首页录音条：普通话 / 粤语两条入口，文案与底色跟随本次操作的真实状态。 */
    private fun updateLearnBar(processing: Boolean = false) {
        if (!::tvLearnHoldTitle.isInitialized || homeMode != "learn") return
        renderLearnBar(btnHoldLearn, tvLearnHoldTitle, tvLearnHoldSub, "zh2yue", "普通话", processing)
        renderLearnBar(btnHoldLearnYue, tvLearnHoldTitleYue, tvLearnHoldSubYue, "yue2yue", "粤语", processing)
    }

    private fun renderLearnBar(
        bar: View,
        titleTv: TextView,
        subTv: TextView,
        dir: String,
        lang: String,
        processing: Boolean,
    ) {
        val hold = Prefs.recordMode(this) == "hold"
        val active = direction == dir
        val title: String
        val sub: String
        when {
            processing && active -> {
                title = "正在翻译…"
                sub = "正在识别并生成译文，请稍候"
            }
            recording && active -> {
                title = if (hold) "松开结束" else "再点一下结束"
                sub = "正在听，最多 30 秒"
            }
            playState == PlayState.PLAYING && active -> {
                title = "正在播放…"
                sub = "译文已生成，正在朗读"
            }
            else -> {
                title = if (hold) "按住说$lang" else "点按说$lang"
                sub = if (hold) "松手翻成粤语并播放" else "点按结束后翻成粤语并播放"
            }
        }
        titleTv.text = disp(title)
        subTv.text = disp(sub)
        bar.contentDescription = disp("$title，$sub")
        if (recording && active) {
            bar.background = Theme.rect(this, Theme.palette(this).accentDark, 10)
        } else {
            bar.setBackgroundResource(R.drawable.bg_learn_record_bar)
        }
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
        val palette = Theme.palette(this)
        val showJp = Prefs.showJyutping(this)
        tvDailyYue.text = disp(item.cantonese)
        tvDailyMandarin.text = disp(item.mandarin)
        tvDailyScene.text = disp(item.scene)
        tvDailyJyutping.text = item.jyutping
        tvDailyJyutping.visibility = if (showJp) View.VISIBLE else View.GONE
        val progress = LearningStore.progress(this)
        tvDailyDate.text = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())
        tvDailyDate.setTextColor(palette.muted)
        findViewById<TextView>(R.id.tv_daily_progress).text =
            "连续 ${progress.streakDays} 天 · " +
                if (progress.completedToday) "今日已打卡" else "今日待完成"
        findViewById<TextView>(R.id.tv_daily_progress).setTextColor(palette.muted)
        tvDailyYue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * scale)
        tvDailyJyutping.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        tvDailyMandarin.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        tvDailyScene.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        tvDailyYue.setTextColor(palette.title)
        tvDailyMandarin.setTextColor(palette.text)
        tvDailyScene.setTextColor(palette.muted)
        if (showJp) {
            tvDailyJyutping.text = item.jyutping
            tvDailyJyutping.visibility = View.VISIBLE
            tvDailyJyutping.setTextColor(palette.accent)
        } else {
            tvDailyJyutping.text = ""
            tvDailyJyutping.visibility = View.GONE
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
            val hold = Prefs.recordMode(this) == "hold"
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    waitingHint = false
                    if (busy) {
                        tvHomeStatus.text = "上一句还在处理，请稍等。"
                        return@setOnTouchListener true
                    }
                    if (recording && tapMode) return@setOnTouchListener true
                    if (!recording) {
                        // 点按模式交给点击监听器，避免触摸监听吞掉点击事件。
                        if (!hold) return@setOnTouchListener false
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
                    } else {
                        return@setOnTouchListener !hold
                    }
                    true
                }

                MotionEvent.ACTION_CANCEL -> {
                    waitingHint = false
                    if (!hold) return@setOnTouchListener false
                    if (recording && !tapMode) cancelRecording("已取消本次录音。")
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (!hold) return@setOnTouchListener false
                    if (recording && hold) {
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
        (view as? TextView)?.text = recordLabel(view.id)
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
            (recordViewFor(dir) as? TextView)?.text =
                if (Prefs.recordMode(this) == "hold") "松开结束" else "再点一下结束"
            remainingSeconds = 30
            tvHomeTimer.visibility = View.VISIBLE
            tvHomeTimer.text = "正在听 · 剩余 30 秒"
            tvHomeStatus.text = if (Prefs.recordMode(this) == "hold") {
                "正在录音……松开按钮结束。"
            } else {
                "正在听……再点一下这个按钮结束。"
            }
            handler.postDelayed(tick, 1000)
            handler.postDelayed(autoStop, MAX_RECORD_MS)
            updateLearnBar()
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
        clearRecordingUi()
        handler.removeCallbacks(tick)
        handler.removeCallbacks(autoStop)
        tvHomeTimer.visibility = View.GONE
        Prefs.setLastDirection(this, direction)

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
        updateLearnBar(processing = true)
        upload(file, requestId)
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
        Haptics.recordingStopped(this)
        applyRecordingLabels()
        recordFile?.delete()
        recordFile = null
        tvHomeStatus.text = message + "可以重新录。"
        updateLearnBar()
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

    /** 录音中：按钮变主题深底、白字白麦克风，文字与无障碍说明同步。 */
    private fun setRecordingUi(view: View) {
        val button = view as? Button ?: return
        activeHoldView = button
        button.background = Theme.rect(this, Theme.palette(this).accentDark, 14)
        button.setTextColor(Color.WHITE)
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_mic_white, 0, 0)
        button.compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
        button.setText(R.string.recording_state)
        button.contentDescription = getString(R.string.recording_state)
    }

    /** 录音结束 / 取消后恢复卡片底、主题字，按钮文案随录音方式切换。 */
    private fun clearRecordingUi() {
        updateLearnBar()
        val button = activeHoldView ?: return
        activeHoldView = null
        val palette = Theme.palette(this)
        val label = recordLabel(button.id)
        button.background = Theme.rectStroke(this, palette.surface, palette.border, 1, 14)
        button.setTextColor(if (palette.highContrast) Color.BLACK else palette.text)
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, R.drawable.ic_mic_green, 0, 0)
        button.compoundDrawableTintList = ColorStateList.valueOf(
            if (palette.highContrast) Color.BLACK else palette.accent
        )
        button.text = label
        button.contentDescription = label
    }

    private fun recordLabel(buttonId: Int): String {
        val hold = Prefs.recordMode(this) == "hold"
        val verb = if (hold) "按住" else "点按"
        val noun = if (buttonId == R.id.btn_hold_yue) "讲粤语" else "说普通话"
        return disp(verb + noun)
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
                    updateLearnBar()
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
        lastDirectionLabel = when (dir) {
            "zh2yue" -> "普通话 → 粤语"
            "yue2yue" -> "粤语 · 原话播报"
            else -> "粤语 → 普通话"
        }
        Prefs.setLastDirection(this, dir)

        // 原始数据保留；展示时按繁简偏好转换
        tvSource.text = disp(lastSource)
        tvTranslated.text = disp(lastTranslated)
        tvFaceSource.text = disp(lastSource)
        tvFaceTranslated.text = disp(lastTranslated)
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
            playState = PlayState.NONE
            updatePlaybackUi()
            tvPlayStatus.text = "已关闭自动朗读，可点「重播」播放译文。"
            tvLatency.text = ""
        }
        updateLearnBar()
    }

    private fun sourceOf(dir: String) = when (dir) {
        "zh2yue" -> "zh"
        "yue2yue" -> "yue"
        else -> "yue"
    }

    private fun targetOf(dir: String) = when (dir) {
        "zh2yue" -> "yue"
        "yue2yue" -> "yue"
        else -> "zh"
    }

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
        updateLearnBar()
    }

    /** 图标、文字、无障碍说明三者跟随同一个状态，避免互相矛盾。 */
    private fun updatePlaybackUi() {
        val (iconRes, label) = when (playState) {
            PlayState.PLAYING -> R.drawable.ic_pause to getString(R.string.pause_audio)
            PlayState.PAUSED -> R.drawable.ic_play to getString(R.string.resume_audio)
            PlayState.ENDED -> R.drawable.ic_replay to getString(R.string.replay_audio)
            PlayState.NONE -> R.drawable.ic_play to getString(R.string.play_audio)
        }
        val palette = Theme.palette(this)
        btnReplay.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        btnReplay.text = disp(label)
        btnReplay.contentDescription = disp(label)
        btnReplay.visibility = if (lastAudioUrl == null) View.GONE else View.VISIBLE
        val tint = if (palette.highContrast) Color.BLACK else palette.accent
        btnReplay.compoundDrawableTintList = ColorStateList.valueOf(tint)
        btnReplay.setTextColor(tint)
    }

    private fun playAudio(url: String, measureLatency: Boolean, requestId: String = activePerfId) {
        playState = PlayState.PLAYING
        updatePlaybackUi()
        tvPlayStatus.text = "正在播放译文……"
        player.playUrl(
            url,
            onError = { message ->
                if (requestId == activePerfId) {
                    playState = PlayState.NONE
                    updatePlaybackUi()
                    tvPlayStatus.text = message
                    updateLearnBar()
                }
            },
            onComplete = {
                if (requestId == activePerfId) {
                    playState = PlayState.ENDED
                    updatePlaybackUi()
                    tvPlayStatus.text = "播放结束，可以点重播。"
                    updateLearnBar()
                }
            },
            onStarted = {
                if (requestId == activePerfId) {
                    playState = PlayState.PLAYING
                    updatePlaybackUi()
                    tvPlayStatus.text = "正在播放译文……"
                    if (measureLatency && processStartedAt > 0) {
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
                }
            },
        )
    }

    // ---------- 常用语 / 求助卡 ----------

    private fun initPhraseFilters() {
        chipAll.setOnClickListener { setPhraseFilter("all") }
        chipTravel.setOnClickListener { setPhraseFilter("travel") }
        chipPolite.setOnClickListener { setPhraseFilter("polite") }
    }

    private fun setPhraseFilter(filter: String) {
        if (phraseFilter == filter) return
        phraseFilter = filter
        renderPhrases()
    }

    private fun renderPhrases() {
        val scale = Prefs.fontScale(this)
        val palette = Theme.palette(this)
        val contrast = palette.highContrast
        val accent = palette.accent
        val cardBg = if (contrast) Color.WHITE else palette.card
        val border = if (contrast) Color.BLACK else palette.border
        val textColor = if (contrast) Color.BLACK else palette.text
        val titleColor = if (contrast) Color.BLACK else palette.title
        val muted = if (contrast) Color.parseColor("#222222") else palette.muted
        val scrollY = phrasesScroll.scrollY
        phraseStatus = null

        phraseHero.setBackgroundColor(if (contrast) Color.WHITE else palette.illustrationLight)
        ivPhraseDeco.setImageResource(if (homeMode == "civic") R.drawable.ic_steamer else R.drawable.ic_qilou_deco)
        ivPhraseDeco.alpha = 0.45f
        findViewById<TextView>(R.id.tv_phrase_eyebrow).apply {
            text = disp(if (homeMode == "civic") "粤伴生活" else "粤学模式")
            setTextColor(accent)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
        }
        findViewById<TextView>(R.id.tv_phrase_title).apply {
            text = disp("常用语")
            setTextColor(titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f * scale)
        }
        findViewById<TextView>(R.id.tv_phrase_subtitle).apply {
            text = disp(if (homeMode == "civic") "普通话与粤语对照" else "粤语原句 · 粤拼对照")
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        }
        findViewById<TextView>(R.id.tv_help_title).apply {
            text = disp("求助卡")
            setTextColor(titleColor)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
        }
        findViewById<TextView>(R.id.tv_help_subtitle).apply {
            text = disp("点一张卡，全屏大字给对方看。")
            setTextColor(muted)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
        }

        styleChip(chipAll, phraseFilter == "all", 0)
        styleChip(chipTravel, phraseFilter == "travel", R.drawable.ic_travel)
        styleChip(chipPolite, phraseFilter == "polite", R.drawable.ic_polite)

        val civic = homeMode == "civic"
        val showJyutping = Prefs.showJyutping(this)
        phraseContainer.removeAllViews()
        LocalContent.phrases
            .filter { phraseFilter == "all" || it.category == phraseFilter }
            .forEach { phrase ->
                val item = layoutInflater.inflate(R.layout.item_phrase, phraseContainer, false)
                item.background = Theme.rectStroke(this, cardBg, border, 1, 6)

                val scene = item.findViewById<TextView>(R.id.tv_phrase_scene)
                scene.text = disp(phrase.scene)
                scene.setTextColor(accent)
                scene.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
                scene.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    if (phrase.category == "polite") R.drawable.ic_polite else R.drawable.ic_travel,
                    0, 0, 0,
                )
                scene.compoundDrawableTintList = ColorStateList.valueOf(accent)

                item.findViewById<TextView>(R.id.tv_cantonese).apply {
                    text = disp(phrase.cantonese)
                    setTextColor(titleColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(23f * scale, 28f))
                }
                item.findViewById<TextView>(R.id.tv_phrase_jyutping).apply {
                    text = phrase.jyutping
                    setTextColor(accent)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
                    visibility =
                        if (showJyutping && phrase.jyutping.isNotBlank()) View.VISIBLE else View.GONE
                }
                item.findViewById<TextView>(R.id.tv_mandarin).apply {
                    text = disp(phrase.mandarin)
                    setTextColor(textColor)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
                }
                item.findViewById<View>(R.id.phrase_divider).setBackgroundColor(palette.divider)

                val status = item.findViewById<TextView>(R.id.tv_phrase_status)
                status.setTextColor(muted)
                status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)

                val yueBtn = item.findViewById<Button>(R.id.btn_play_yue)
                val zhBtn = item.findViewById<Button>(R.id.btn_play_zh)
                stylePlayButton(yueBtn, true, cardBg)
                stylePlayButton(zhBtn, false, cardBg)
                yueBtn.text = disp(if (civic) "播粤语" else "听粤语")
                zhBtn.text = disp(if (civic) "播普通话" else "听普通话")
                bindAction(yueBtn, if (civic) "播粤语" else "听粤语", R.raw.prompt_play_yue) {
                    playPhrase(phrase.cantoneseAudio, status, "粤语")
                }
                bindAction(zhBtn, if (civic) "播普通话" else "听普通话", R.raw.prompt_play_zh) {
                    playPhrase(phrase.mandarinAudio, status, "普通话")
                }
                phraseContainer.addView(item)
            }

        helpContainer.removeAllViews()
        LocalContent.helpCards.forEachIndexed { index, card ->
            val item = layoutInflater.inflate(R.layout.item_help_entry, helpContainer, false)
            item.background = Theme.rectStroke(this, cardBg, border, 1, 6)
            val zh = item.findViewById<TextView>(R.id.tv_help_zh)
            val yue = item.findViewById<TextView>(R.id.tv_help_yue)
            zh.text = disp(card.mandarin)
            yue.text = disp(card.cantonese)
            zh.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
            yue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
            zh.setTextColor(titleColor)
            yue.setTextColor(muted)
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

        phrasesScroll.post { phrasesScroll.scrollTo(0, scrollY) }
    }

    private fun styleChip(chip: TextView, selected: Boolean, iconRes: Int) {
        val palette = Theme.palette(this)
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(15f * Prefs.fontScale(this), 18f))
        chip.background = if (selected) {
            Theme.rect(this, palette.accent, 12)
        } else {
            Theme.rectStroke(
                this,
                if (palette.highContrast) Color.WHITE else palette.card,
                if (palette.highContrast) Color.BLACK else palette.border,
                1, 12,
            )
        }
        chip.setTextColor(
            if (selected) Color.WHITE else if (palette.highContrast) Color.BLACK else palette.text
        )
        chip.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        if (iconRes != 0) {
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
            chip.compoundDrawableTintList =
                ColorStateList.valueOf(if (selected) Color.WHITE else palette.accent)
        } else {
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, 0, 0)
        }
        chip.isSelected = selected
    }

    private fun stylePlayButton(button: Button, primary: Boolean, cardBg: Int) {
        val palette = Theme.palette(this)
        val scale = Prefs.fontScale(this)
        button.background = if (primary) {
            Theme.rect(this, palette.accent, 8)
        } else {
            Theme.rectStroke(this, cardBg, palette.accent, 1, 8)
        }
        button.setTextColor(
            when {
                primary -> Color.WHITE
                palette.highContrast -> Color.BLACK
                else -> palette.text
            }
        )
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(15f * scale, 18f))
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_speaker_white, 0, 0, 0)
        button.compoundDrawableTintList =
            ColorStateList.valueOf(if (primary) Color.WHITE else palette.accent)
    }

    private fun playPhrase(audioRes: Int, status: TextView, label: String) {
        phraseStatus?.let { if (it !== status) it.visibility = View.GONE }
        phraseStatus = status
        status.visibility = View.VISIBLE
        status.text = disp("正在播放${label}…")
        player.playRaw(
            this,
            audioRes,
            onError = { message -> status.text = disp(message) },
            onComplete = { status.text = disp("播放结束，可再次播放。") },
            onStarted = { status.text = disp("正在播放${label}…") },
        )
    }

    // ---------- 历史 ----------

    private fun initHistoryTabs() {
        tabAll.setOnClickListener {
            if (!historyFavOnly) return@setOnClickListener
            historyFavOnly = false
            renderHistory()
        }
        tabFav.setOnClickListener {
            if (historyFavOnly) return@setOnClickListener
            historyFavOnly = true
            renderHistory()
        }
        bindAction(btnHistoryHome, "去首页翻译", R.raw.prompt_nav_home) { showPage(0) }
    }

    private fun renderHistory() {
        val scale = Prefs.fontScale(this)
        val palette = Theme.palette(this)
        val contrast = palette.highContrast
        val accent = palette.accent
        val titleColor = if (contrast) Color.BLACK else palette.title
        val textColor = if (contrast) Color.BLACK else palette.text
        val muted = if (contrast) Color.parseColor("#222222") else palette.muted
        val cardBg = if (contrast) Color.WHITE else palette.card
        val border = if (contrast) Color.BLACK else palette.border
        val divider = if (contrast) Color.parseColor("#BBBBBB") else palette.divider
        val scrollY = historyScroll.scrollY

        tvHistoryTitle.setTextColor(titleColor)
        tvHistoryTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f * scale)

        tvCountAll.text = history.size.toString()
        tvCountFav.text = history.count { it.favorite }.toString()
        listOf(tvCountAll, tvCountFav).forEach {
            it.background = Theme.rect(this, palette.selectedBg, 999)
            it.setTextColor(accent)
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(12f * scale, 14f))
        }
        styleHistoryTab(tabAll, tvTabAll, ivTabAllIcon, underlineAll, !historyFavOnly, scale)
        styleHistoryTab(tabFav, tvTabFav, ivTabFavIcon, underlineFav, historyFavOnly, scale)

        val list = if (historyFavOnly) history.filter { it.favorite } else history.toList()
        val empty = list.isEmpty()
        historyEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        historyContainer.visibility = if (empty) View.GONE else View.VISIBLE
        historyHintRow.visibility = if (empty) View.VISIBLE else View.GONE
        tvHistoryHint.setTextColor(muted)
        tvHistoryHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
        findViewById<ImageView>(R.id.iv_history_hint_star).imageTintList =
            ColorStateList.valueOf(accent)

        if (empty) {
            tvHistoryEmptyTitle.text = disp(if (historyFavOnly) "还没有收藏记录" else "还没有翻译记录")
            tvHistoryEmptyTitle.setTextColor(textColor)
            tvHistoryEmptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23f * scale)
            tvHistoryEmptyDesc.text = disp(
                if (historyFavOnly) "点亮记录旁的星标，收藏的记录会保存在这里。"
                else "翻译成功后，原文和译文会保存在这里。"
            )
            tvHistoryEmptyDesc.setTextColor(muted)
            tvHistoryEmptyDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
            findViewById<TextView>(R.id.tv_history_home_label).apply {
                text = disp("去首页翻译")
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
            }
            btnHistoryHome.background = Theme.rect(this, accent, 10)
            findViewById<View>(R.id.paper_back).background =
                Theme.rectStroke(this, palette.illustrationLight, border, 1, 8)
            findViewById<View>(R.id.paper_mid).background =
                Theme.rectStroke(this, palette.selectedBg, border, 1, 8)
            findViewById<View>(R.id.paper_front).background =
                Theme.rectStroke(this, cardBg, border, 1, 8)
            findViewById<ImageView>(R.id.iv_history_clip).imageTintList =
                ColorStateList.valueOf(accent)
            ivHistoryArt.setImageResource(
                if (homeMode == "civic") R.drawable.ic_steamer else R.drawable.ic_qilou_deco
            )
        } else {
            historyContainer.removeAllViews()
            val timeFormat = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
            for (entry in list) {
                val item = layoutInflater.inflate(R.layout.item_history, historyContainer, false)
                item.background = Theme.rectStroke(this, cardBg, border, 1, 6)
                item.findViewById<TextView>(R.id.tv_history_meta).apply {
                    text = "${disp(entry.direction)} · ${timeFormat.format(Date(entry.time))}"
                    setTextColor(muted)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
                }
                item.findViewById<View>(R.id.history_item_divider).setBackgroundColor(divider)
                val source = item.findViewById<TextView>(R.id.tv_history_source)
                val translated = item.findViewById<TextView>(R.id.tv_history_translated)
                source.text = disp(entry.source)
                translated.text = disp(entry.translated)
                source.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
                translated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
                source.setTextColor(muted)
                translated.setTextColor(textColor)

                val star = item.findViewById<TextView>(R.id.btn_star)
                star.text = if (entry.favorite) disp("★ 已收藏") else disp("☆ 收藏")
                star.setTextColor(accent)
                star.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
                val favoriteLabel = if (entry.favorite) "取消收藏" else "收藏"
                val favoritePrompt =
                    if (entry.favorite) R.raw.prompt_unfavorite else R.raw.prompt_favorite
                bindAction(star, favoriteLabel, favoritePrompt) { toggleFavorite(entry.id) }
                val delete = item.findViewById<TextView>(R.id.btn_delete)
                delete.setTextColor(muted)
                delete.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
                bindAction(delete, "删除", R.raw.prompt_delete) { deleteHistory(entry.id) }
                historyContainer.addView(item)
            }
        }
        historyScroll.post { historyScroll.scrollTo(0, scrollY) }
    }

    private fun styleHistoryTab(
        tab: View,
        label: TextView,
        icon: ImageView,
        underline: View,
        selected: Boolean,
        scale: Float,
    ) {
        val palette = Theme.palette(this)
        label.text = disp(if (tab === tabAll) "全部记录" else "已收藏")
        label.setTextColor(if (selected) palette.accent else palette.muted)
        label.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(15f * scale, 19f))
        icon.imageTintList = ColorStateList.valueOf(if (selected) palette.accent else palette.muted)
        underline.visibility = if (selected) View.VISIBLE else View.INVISIBLE
        underline.setBackgroundColor(palette.accent)
        tab.isSelected = selected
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

    /** 展示用繁简转换：原始数据不动，仅按当前偏好渲染。 */
    private fun disp(text: String): String = ChineseConvert.apply(text, Prefs.script(this))

    /** 进入翻译页的初始方向：预设固定方向，或记住上次。 */
    private fun resolveInitialDirection(): String = when (Prefs.defaultDirection(this)) {
        "yue2zh" -> "yue2zh"
        "zh2yue" -> "zh2yue"
        else -> Prefs.lastDirection(this) ?: "zh2yue"
    }

    private fun selectProfileTab(index: Int) {
        currentTab = index
        contentDisplay.visibility = if (index == 0) View.VISIBLE else View.GONE
        contentRecord.visibility = if (index == 1) View.VISIBLE else View.GONE
        renderProfile()
    }

    private fun renderProfile() {
        val palette = Theme.palette(this)
        renderProfileLabels()
        applyProfileColors(palette)
        renderFontOptions()
        renderScriptOptions()
        renderRateOptions()
        renderRecordOptions()
        renderDirectionOptions()
        renderSwitchTints(palette)
        refreshProfilePreview()
    }

    private fun renderProfileLabels() {
        profileTvBrand.text = disp("咩都通")
        findViewById<TextView>(R.id.profile_header_title).text = disp("我的设置")
        findViewById<TextView>(R.id.profile_header_sub1).text = disp("自动保存")
        findViewById<TextView>(R.id.profile_header_sub2).text = disp("重开后仍保留")
        tabTextDisplay.text = disp("显示与朗读")
        tabTextRecord.text = disp("录音与翻译")
        findViewById<TextView>(R.id.row_font_title).text = disp("字号")
        findViewById<TextView>(R.id.row_script_title).text = disp("显示文字")
        findViewById<TextView>(R.id.row_contrast_title).text = disp("高对比度")
        findViewById<TextView>(R.id.row_contrast_desc).text = disp("白底黑字，方便阅读")
        findViewById<TextView>(R.id.row_rate_title).text = disp("朗读语速")
        findViewById<TextView>(R.id.row_autoread_title).text = disp("译文自动朗读")
        findViewById<TextView>(R.id.row_autoread_desc).text =
            disp("翻译完成后自动播放一次；关闭后仍可手动重播。")
        findViewById<TextView>(R.id.row_record_title).text = disp("录音方式")
        findViewById<TextView>(R.id.tv_record_hold_title).text = disp("按住说话")
        findViewById<TextView>(R.id.tv_record_hold_desc).text = disp("松手即翻译")
        findViewById<TextView>(R.id.tv_record_tap_title).text = disp("点按录音")
        findViewById<TextView>(R.id.tv_record_tap_desc).text = disp("点一下开始，再点一下结束")
        findViewById<TextView>(R.id.row_vibrate_title).text = disp("录音振动提醒")
        findViewById<TextView>(R.id.row_vibrate_desc).text = disp("开启时跟随系统设置")
        findViewById<TextView>(R.id.row_jyutping_title).text = disp("粤语拼音")
        findViewById<TextView>(R.id.row_jyutping_desc).text = disp("在粤语文字下显示粤拼")
        findViewById<TextView>(R.id.row_direction_title).text = disp("预设翻译方向")
        findViewById<TextView>(R.id.row_direction_desc).text =
            disp("决定下次进入翻译页的初始方向，首页仍可临时切换。")
        findViewById<TextView>(R.id.opt_dir_yue2zh).text = disp("粤语 → 普通话")
        findViewById<TextView>(R.id.opt_dir_zh2yue).text = disp("普通话 → 粤语")
        findViewById<TextView>(R.id.opt_dir_last).text = disp("记住上次选择")
        findViewById<TextView>(R.id.row_face_title).text = disp("面对面模式")
        findViewById<TextView>(R.id.tv_face_desc).text =
            disp("在首页右上角开启。上半屏文字旋转 180°，让对面的人也能正向阅读。")
        findViewById<TextView>(R.id.tv_phone_top).text = disp("你好")
        findViewById<TextView>(R.id.tv_phone_bottom).text = disp("你好")
    }

    private fun applyProfileColors(palette: ThemePalette) {
        profileTvBrand.setTextColor(palette.title)
        findViewById<TextView>(R.id.profile_header_title).setTextColor(palette.title)
        findViewById<TextView>(R.id.profile_header_sub1).setTextColor(palette.muted)
        findViewById<TextView>(R.id.profile_header_sub2).setTextColor(palette.muted)

        fun styleTab(tab: TextView, icon: ImageView, underline: View, selected: Boolean) {
            tab.setTextColor(if (selected) palette.accent else palette.muted)
            tab.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            icon.imageTintList = ColorStateList.valueOf(if (selected) palette.accent else palette.muted)
            underline.visibility = if (selected) View.VISIBLE else View.INVISIBLE
            underline.background = Theme.underline(this, palette.accent)
        }
        styleTab(tabTextDisplay, tabIconDisplay, tabUnderlineDisplay, currentTab == 0)
        styleTab(tabTextRecord, tabIconRecord, tabUnderlineRecord, currentTab == 1)

        // 各设置项标题 / 说明统一着色
        intArrayOf(
            R.id.row_font_title, R.id.row_script_title, R.id.row_contrast_title,
            R.id.row_rate_title, R.id.row_autoread_title, R.id.row_record_title,
            R.id.row_vibrate_title, R.id.row_jyutping_title, R.id.row_direction_title,
            R.id.row_face_title,
        ).forEach { findViewById<TextView>(it).setTextColor(palette.text) }
        intArrayOf(
            R.id.row_contrast_desc, R.id.row_autoread_desc, R.id.tv_record_hold_desc,
            R.id.tv_record_tap_desc, R.id.row_vibrate_desc, R.id.row_jyutping_desc,
            R.id.row_direction_desc, R.id.tv_face_desc, R.id.tv_font_value, R.id.tv_rate_value,
        ).forEach { findViewById<TextView>(it).setTextColor(palette.muted) }

        // 预览卡插画保持本色，高对比度只影响文字
        ivPreview.imageTintList = null
        findViewById<TextView>(R.id.tv_phone_top).setTextColor(palette.accent)
        findViewById<TextView>(R.id.tv_phone_bottom).setTextColor(palette.text)
    }

    private fun refreshProfilePreview() {
        val palette = Theme.palette(this)
        val scale = Prefs.fontScale(this)
        val civic = homeMode == "civic"
        val (yue, jp) = if (civic) {
            "飲咗茶未呀？" to "jam2 zo2 caa4 mei6 aa3?"
        } else {
            "早晨，街坊！" to "zou2 san4, gaai1 fong1!"
        }
        tvPreviewYue.text = disp(yue)
        tvPreviewYue.setTextColor(palette.text)
        tvPreviewYue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        if (Prefs.showJyutping(this)) {
            tvPreviewJyutping.text = jp
            tvPreviewJyutping.visibility = View.VISIBLE
            tvPreviewJyutping.setTextColor(palette.accent)
        } else {
            tvPreviewJyutping.text = ""
            tvPreviewJyutping.visibility = View.GONE
        }
        ivPreview.setImageResource(
            if (civic) R.drawable.preview_steamer_art else R.drawable.preview_qilou_art
        )
        ivPreview.contentDescription = if (civic) "广式早茶蒸笼插画" else "西关骑楼插画"
        ivPreview.imageTintList = null
        ivPreview.scaleType = ImageView.ScaleType.CENTER_CROP
    }

    private fun styleSegment(tv: TextView, selected: Boolean, palette: ThemePalette) {
        tv.background = if (selected) Theme.rect(this, palette.accent, 10) else null
        tv.setTextColor(if (selected) Color.WHITE else palette.text)
        tv.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0, 0, if (selected) R.drawable.ic_check_white else 0, 0
        )
        tv.compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
    }

    private fun renderFontOptions() {
        val palette = Theme.palette(this)
        val scale = Prefs.fontScale(this)
        val selected = when {
            scale < 0.95f -> R.id.opt_font_small
            scale > 1.1f -> R.id.opt_font_large
            else -> R.id.opt_font_normal
        }
        intArrayOf(R.id.opt_font_small, R.id.opt_font_normal, R.id.opt_font_large)
            .forEach { styleSegment(findViewById(it), it == selected, palette) }
        val label = when (selected) {
            R.id.opt_font_small -> "小"
            R.id.opt_font_large -> "大"
            else -> "标准"
        }
        findViewById<TextView>(R.id.tv_font_value).text = disp(label)
    }

    private fun renderScriptOptions() {
        val palette = Theme.palette(this)
        val simp = Prefs.script(this) == "simplified"
        styleSegment(findViewById(R.id.opt_script_simplified), simp, palette)
        styleSegment(findViewById(R.id.opt_script_traditional), !simp, palette)
    }

    private fun renderRateOptions() {
        val palette = Theme.palette(this)
        val rate = Prefs.speechRate(this)
        val selected = when {
            rate < 0.9f -> R.id.opt_rate_slow
            rate > 1.1f -> R.id.opt_rate_fast
            else -> R.id.opt_rate_normal
        }
        intArrayOf(R.id.opt_rate_slow, R.id.opt_rate_normal, R.id.opt_rate_fast)
            .forEach { styleSegment(findViewById(it), it == selected, palette) }
        val valueLabel = when (selected) {
            R.id.opt_rate_slow -> "0.8×"
            R.id.opt_rate_fast -> "1.25×"
            else -> "1.0×"
        }
        findViewById<TextView>(R.id.tv_rate_value).text = valueLabel
    }

    private fun styleRecordCard(
        card: View, icon: ImageView, dot: ImageView,
        title: TextView, desc: TextView, selected: Boolean, palette: ThemePalette,
    ) {
        card.background = if (selected) {
            // 高对比度下用白底黑框，避免黑底黑图标看不清
            if (palette.highContrast) {
                Theme.rectStroke(this, Color.WHITE, Color.BLACK, 3, 14)
            } else {
                Theme.rectStroke(this, palette.selectedBg, palette.accent, 2, 14)
            }
        } else {
            Theme.rectStroke(this, palette.surface, palette.border, 1, 14)
        }
        val contentColor = if (palette.highContrast) Color.BLACK else palette.accent
        icon.imageTintList = ColorStateList.valueOf(if (selected) contentColor else palette.muted)
        dot.visibility = if (selected) View.VISIBLE else View.INVISIBLE
        dot.imageTintList = ColorStateList.valueOf(contentColor)
        title.setTextColor(if (selected) contentColor else palette.text)
        desc.setTextColor(palette.muted)
    }

    private fun renderRecordOptions() {
        val palette = Theme.palette(this)
        val hold = Prefs.recordMode(this) == "hold"
        styleRecordCard(
            findViewById(R.id.opt_record_hold), findViewById(R.id.iv_record_hold),
            findViewById(R.id.iv_record_hold_dot), findViewById(R.id.tv_record_hold_title),
            findViewById(R.id.tv_record_hold_desc), hold, palette,
        )
        styleRecordCard(
            findViewById(R.id.opt_record_tap), findViewById(R.id.iv_record_tap),
            findViewById(R.id.iv_record_tap_dot), findViewById(R.id.tv_record_tap_title),
            findViewById(R.id.tv_record_tap_desc), !hold, palette,
        )
        applyRecordCardLayout()
    }

    /** 窄屏或大字号时两张录音方式卡改为上下排列，避免文字被挤压。 */
    private fun applyRecordCardLayout() {
        val stack = resources.configuration.fontScale >= 1.3f ||
            resources.configuration.screenWidthDp < 360
        val container = findViewById<LinearLayout>(R.id.record_cards_container)
        container.orientation = if (stack) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        intArrayOf(R.id.opt_record_hold, R.id.opt_record_tap).forEach { id ->
            val v = findViewById<View>(id)
            val lp = v.layoutParams as LinearLayout.LayoutParams
            if (stack) {
                lp.width = LinearLayout.LayoutParams.MATCH_PARENT
                lp.weight = 0f
            } else {
                lp.width = 0
                lp.weight = 1f
            }
            v.layoutParams = lp
        }
        val tapLp = findViewById<View>(R.id.opt_record_tap).layoutParams as LinearLayout.LayoutParams
        tapLp.marginStart = if (stack) 0 else dp(10)
        tapLp.topMargin = if (stack) dp(10) else 0
        findViewById<View>(R.id.opt_record_tap).layoutParams = tapLp
    }

    private fun renderDirectionOptions() {
        val palette = Theme.palette(this)
        val value = Prefs.defaultDirection(this)
        val map = mapOf(
            R.id.opt_dir_yue2zh to "yue2zh",
            R.id.opt_dir_zh2yue to "zh2yue",
            R.id.opt_dir_last to "last",
        )
        map.forEach { (id, dir) ->
            val tv = findViewById<TextView>(id)
            val selected = value == dir
            tv.setTextColor(if (selected) palette.accent else palette.text)
            tv.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            tv.setCompoundDrawablesRelativeWithIntrinsicBounds(
                0, 0, if (selected) R.drawable.ic_check_white else 0, 0
            )
            tv.compoundDrawableTintList = ColorStateList.valueOf(palette.accent)
        }
    }

    private fun renderSwitchTints(palette: ThemePalette) {
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val thumbColors = intArrayOf(palette.accent, Color.WHITE)
        // 高对比度下未选中轨道用浅灰，避免深灰像“已开启”
        val offTrack = if (palette.highContrast) Color.parseColor("#BBBBBB") else palette.muted
        val trackColors = intArrayOf(palette.accent, offTrack)
        val thumbList = ColorStateList(states, thumbColors)
        val trackList = ColorStateList(states, trackColors)
        intArrayOf(
            R.id.switch_contrast, R.id.switch_autoread, R.id.switch_vibrate, R.id.switch_jyutping
        ).forEach {
            val sw = findViewById<Switch>(it)
            sw.thumbTintList = thumbList
            sw.trackTintList = trackList
        }
    }

    /** 首页两个录音按钮的文案随录音方式变化（仅在非录音态刷新，避免打断录音中提示）。 */
    private fun refreshHomeRecordLabels() {
        if (recording) return
        findViewById<TextView>(R.id.btn_hold_yue).text = recordLabel(R.id.btn_hold_yue)
        findViewById<TextView>(R.id.btn_hold_zh).text = recordLabel(R.id.btn_hold_zh)
        findViewById<TextView>(R.id.tv_translation_hint).text = if (Prefs.recordMode(this) == "hold") {
            disp("按住开始录音，松开翻译并播放。")
        } else {
            disp("点一下开始录音，再点一下结束并翻译。")
        }
        findViewById<TextView>(R.id.tv_home_status).text = disp(
            if (homeMode == "learn") {
                if (Prefs.recordMode(this) == "hold") {
                    "按住「说普通话」或「说粤语」，松手翻成粤语并播放。"
                } else {
                    "点「说普通话」或「说粤语」开始，结束后翻成粤语并播放。"
                }
            } else {
                "选好方向后按对应按钮说话，松手或再点一下即翻译。"
            }
        )
        val palette = Theme.palette(this)
        findViewById<TextView>(R.id.tv_translation_hint).setTextColor(palette.muted)
        findViewById<TextView>(R.id.tv_home_status).setTextColor(palette.muted)
        updateLearnBar()
    }

    private fun initSettings() {
        bindingSettings = true
        switchContrast.isChecked = Prefs.highContrast(this)
        switchAutoread.isChecked = Prefs.autoRead(this)
        switchVibrate.isChecked = Prefs.recordVibration(this)
        switchJyutping.isChecked = Prefs.showJyutping(this)
        bindingSettings = false

        tabDisplay.setOnClickListener { selectProfileTab(0) }
        tabRecord.setOnClickListener { selectProfileTab(1) }

        // 字号：沿用已有档位 0.9 / 1.0 / 1.2，老用户已保存的值直接读出
        mapOf(R.id.opt_font_small to 0.9f, R.id.opt_font_normal to 1f, R.id.opt_font_large to 1.2f)
            .forEach { (id, value) ->
                findViewById<TextView>(id).setOnClickListener {
                    Prefs.setFontScale(this, value)
                    renderFontOptions()
                    applyTypography()
                    refreshProfilePreview()
                }
            }

        // 显示文字：默认繁體；切换即时重渲染，原始数据不动
        findViewById<TextView>(R.id.opt_script_simplified).setOnClickListener {
            Prefs.setScript(this, "simplified")
            renderScriptOptions()
            applyTheme()
        }
        findViewById<TextView>(R.id.opt_script_traditional).setOnClickListener {
            Prefs.setScript(this, "traditional")
            renderScriptOptions()
            applyTheme()
        }

        // 朗读语速：沿用 0.8 / 1.0 / 1.25，下次播放生效
        mapOf(R.id.opt_rate_slow to 0.8f, R.id.opt_rate_normal to 1f, R.id.opt_rate_fast to 1.25f)
            .forEach { (id, value) ->
                findViewById<TextView>(id).setOnClickListener {
                    Prefs.setSpeechRate(this, value)
                    player.setRate(value)
                    renderRateOptions()
                }
            }

        switchAutoread.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            Prefs.setAutoRead(this, checked)
        }
        switchVibrate.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            Prefs.setRecordVibration(this, checked)
        }
        switchJyutping.setOnCheckedChangeListener { _, checked ->
            if (bindingSettings) return@setOnCheckedChangeListener
            Prefs.setShowJyutping(this, checked)
            refreshProfilePreview()
            if (daily != null) renderDaily()
        }

        // 录音方式：切换后首页按钮文案与真实手势同步
        findViewById<View>(R.id.opt_record_hold).setOnClickListener {
            Prefs.setRecordMode(this, "hold")
            renderRecordOptions()
            refreshHomeRecordLabels()
        }
        findViewById<View>(R.id.opt_record_tap).setOnClickListener {
            Prefs.setRecordMode(this, "tap")
            renderRecordOptions()
            refreshHomeRecordLabels()
        }

        // 预设翻译方向
        mapOf(
            R.id.opt_dir_yue2zh to "yue2zh",
            R.id.opt_dir_zh2yue to "zh2yue",
            R.id.opt_dir_last to "last",
        ).forEach { (id, value) ->
            findViewById<TextView>(id).setOnClickListener {
                Prefs.setDefaultDirection(this, value)
                renderDirectionOptions()
            }
        }

        selectProfileTab(0)
        refreshHomeRecordLabels()
    }

    private fun applyTypography() {
        clearPendingAction()
        val scale = Prefs.fontScale(this)
        tvSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        tvTranslated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        tvFaceSource.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        tvFaceTranslated.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f * scale)
        tvHomeTimer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        findViewById<TextView>(R.id.tv_brand).setTextSize(
            TypedValue.COMPLEX_UNIT_SP, minOf(24f * scale, 26f)
        )
        modeCivic.setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(13f * scale, 16f))
        modeLearn.setTextSize(TypedValue.COMPLEX_UNIT_SP, minOf(13f * scale, 16f))
        findViewById<TextView>(R.id.btn_help).setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        findViewById<TextView>(R.id.tv_translation_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        findViewById<TextView>(R.id.tv_translation_hint).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        switchFace.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        findViewById<TextView>(R.id.tv_learn_banner_location).setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
        findViewById<TextView>(R.id.tv_learn_banner_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f * scale)
        findViewById<TextView>(R.id.tv_learn_banner_sub).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        findViewById<TextView>(R.id.tv_learn_banner_tag).setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * scale)
        tvLearnHoldTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
        tvLearnHoldSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        tvLearnHoldTitleYue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f * scale)
        tvLearnHoldSubYue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        tvDailyDate.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f * scale)
        btnDailyPlay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        findViewById<TextView>(R.id.tv_daily_header).setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        findViewById<TextView>(R.id.tv_daily_mandarin_label).setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f * scale)
        findViewById<TextView>(R.id.tv_challenge_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        findViewById<TextView>(R.id.tv_daily_progress).setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        findViewById<TextView>(R.id.tv_challenge_action).setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        findViewById<TextView>(R.id.tv_glossary_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        findViewById<TextView>(R.id.tv_social_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
        findViewById<TextView>(R.id.tv_culture_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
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
        // 「我的」页预览与标题随字号变化
        profileTvBrand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f * scale)
        profileModeCivic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        profileModeLearn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f * scale)
        findViewById<TextView>(R.id.profile_header_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f * scale)
        tabTextDisplay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
        tabTextRecord.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
        refreshProfilePreview()
        renderDaily()
        renderPhrases()
        renderHistory()
    }

    private fun applyTheme() {
        val palette = Theme.palette(this)
        findViewById<View>(R.id.main_root).setBackgroundColor(palette.background)
        findViewById<View>(R.id.bottom_nav).setBackgroundColor(palette.surface)
        appHeader.setBackgroundColor(palette.surface)
        findViewById<View>(R.id.header_divider).setBackgroundColor(palette.divider)
        window.statusBarColor = palette.surface
        var uiFlags = window.decorView.systemUiVisibility or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.navigationBarColor = palette.background
            uiFlags = uiFlags or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
        window.decorView.systemUiVisibility = uiFlags
        val strong = palette.text
        val muted = palette.muted
        val accent = palette.accent

        tvSource.setTextColor(muted)
        tvFaceSource.setTextColor(muted)
        tvTranslated.setTextColor(strong)
        tvFaceTranslated.setTextColor(strong)
        tvHomeStatus.setTextColor(muted)
        tvPlayStatus.setTextColor(muted)
        tvLatency.setTextColor(muted)

        // 首页标题 / 方向文案随主题与繁简即时刷新
        findViewById<TextView>(R.id.tv_brand).apply { text = disp("咩都通"); setTextColor(palette.title) }
        findViewById<TextView>(R.id.tv_translation_title).apply { text = disp("语音翻译"); setTextColor(palette.title) }
        findViewById<TextView>(R.id.tv_direction_yue).apply { text = disp("粤语 → 普通话"); setTextColor(strong) }
        findViewById<TextView>(R.id.tv_direction_zh).apply { text = disp("普通话 → 粤语"); setTextColor(strong) }
        findViewById<TextView>(R.id.tv_direction_yue_hint).apply { text = disp("我讲粤语，你听普通话"); setTextColor(muted) }
        findViewById<TextView>(R.id.tv_direction_zh_hint).apply { text = disp("你讲普通话，我听粤语"); setTextColor(muted) }
        findViewById<TextView>(R.id.tv_life_title).apply { text = disp("生活帮手"); setTextColor(palette.title) }
        findViewById<TextView>(R.id.btn_help).text = disp("需要帮助")
        switchFace.text = disp("面对面")
        switchFace.setTextColor(muted)
        findViewById<TextView>(R.id.btn_more).apply {
            text = disp("需要选择已有录音或输入文字？点这里")
            setTextColor(accent)
        }
        // 粤学首页固定文案：展示层繁简转换与主题色同步
        findViewById<TextView>(R.id.tv_learn_banner_location).apply {
            text = disp("广州 · 西关骑楼"); setTextColor(accent)
        }
        findViewById<TextView>(R.id.tv_learn_banner_title).apply {
            text = disp("粤学模式"); setTextColor(palette.title)
        }
        findViewById<TextView>(R.id.tv_learn_banner_sub).apply {
            text = disp("每日一句，边听边学。"); setTextColor(strong)
        }
        findViewById<TextView>(R.id.tv_learn_banner_tag).apply {
            text = disp("西关乡音"); setTextColor(muted)
        }
        findViewById<TextView>(R.id.tv_daily_header).apply {
            text = disp("每日一句"); setTextColor(accent)
        }
        findViewById<TextView>(R.id.tv_daily_mandarin_label).apply {
            text = disp("普通话"); setTextColor(muted)
        }
        findViewById<TextView>(R.id.tv_challenge_title).apply {
            text = disp("听音挑战"); setTextColor(palette.title)
        }
        findViewById<TextView>(R.id.tv_challenge_action).apply {
            text = disp("开始练习"); setTextColor(accent)
        }
        findViewById<TextView>(R.id.tv_glossary_title).apply {
            text = disp("粤语梗百科"); setTextColor(strong)
        }
        findViewById<TextView>(R.id.tv_social_title).apply {
            text = disp("粤语社交翻译官"); setTextColor(strong)
        }
        findViewById<TextView>(R.id.tv_culture_title).apply {
            text = disp("广府文化与粤语"); setTextColor(strong)
        }
        // 场景卡标题在展示层做繁简转换，原始数据不动
        sceneTitles.forEach { it.text = disp(it.text.toString()); it.setTextColor(strong) }

        if (!recording) {
            intArrayOf(R.id.btn_hold_yue, R.id.btn_hold_zh).forEach {
                findViewById<Button>(it).apply {
                    setTextColor(strong)
                    compoundDrawableTintList = ColorStateList.valueOf(accent)
                }
            }
            refreshHomeRecordLabels()
        }
        tvHomeTimer.setTextColor(accent)
        if (daily != null) renderDaily()
        renderPhrases()
        renderHistory()
        renderProfile()
        showPage(currentPage)
        updatePlaybackUi()
        applyMode()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showToast(message: String) {
        Toast.makeText(this, Lang.tr(this, message), Toast.LENGTH_SHORT).show()
    }

    override fun onResume() {
        super.onResume()
        // 在生活帮手场景页切换过模式后，回到首页立即同步品牌主题与场景区。
        val savedMode = Prefs.mode(this)
        if (savedMode != homeMode) {
            homeMode = savedMode
            applyMode()
            applyTheme()
            refreshProfilePreview()
        }
        applyDisplayPrefs()
        if (homeMode == "learn" && ::tvDailyYue.isInitialized) renderDaily()
    }

    /** 语言 / 字号在「我的」或其他页面改过后，回到首页立即生效。 */
    private fun applyDisplayPrefs() {
        renderFontOptions()
        renderScriptOptions()
        renderRateOptions()
        renderRecordOptions()
        renderDirectionOptions()
        refreshHomeRecordLabels()
        learnBannerImageBox.layoutParams.height =
            (resources.displayMetrics.widthPixels / 1.9f).toInt()
        applyTheme()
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
        const val EXTRA_PAGE = "page_index"
        private const val REQUEST_MIC = 3001
        private const val MAX_RECORD_MS = 30_000L
    }
}
