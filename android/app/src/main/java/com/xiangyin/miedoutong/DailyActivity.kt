package com.xiangyin.miedoutong

import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar

/** 每日学习闭环：保留当天每日一句，挑战按题库逐题推进，一个自然日只记一次打卡。 */
class DailyActivity : ModeActivity() {

    private lateinit var sentence: DailySentence
    private lateinit var tvProgress: TextView
    private lateinit var tvYue: TextView
    private lateinit var tvJyutping: TextView
    private lateinit var tvMandarin: TextView
    private lateinit var tvScene: TextView
    private lateinit var tvListenStatus: TextView
    private lateinit var tvChallengeHint: TextView
    private lateinit var tvFeedback: TextView
    private lateinit var challengeContent: LinearLayout
    private lateinit var btnPlay: Button
    private lateinit var btnStart: Button
    private lateinit var optionButtons: List<Button>

    private val player = AudioPlayer()
    private var quizQueue: List<QuizQuestion> = emptyList()
    private var questionIndex = 0
    private var currentQuestion: QuizQuestion? = null
    private var challengeStarted = false
    private var listened = false
    private var answered = false
    private var finished = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_daily)
        BackButton.bind(this, BackButton.Destination.UP, "返回")

        val index = Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % LocalContent.dailySentences.size
        sentence = LocalContent.dailySentences[index]
        player.speechRate = Prefs.speechRate(this)
        bindViews()
        bindContent()
        applySettings()
        renderProgress()

        bindAction(findViewById(R.id.btn_back), "返回", R.raw.prompt_back) { finish() }
        bindAction(btnPlay, "听粤语或重听", R.raw.prompt_play_yue) {
            if (challengeStarted) playChallengeAudio() else playStudyAudio()
        }
        bindAction(btnStart, "开始、继续或重新开始挑战", R.raw.prompt_daily_challenge) { onPrimaryAction() }
        val optionPrompts = listOf(R.raw.prompt_option_a, R.raw.prompt_option_b, R.raw.prompt_option_c)
        optionButtons.forEachIndexed { index, button ->
            bindAction(button, "选择答案 ${'A' + index}", optionPrompts[index]) { answer(index) }
        }
    }

    private fun bindViews() {
        tvProgress = findViewById(R.id.tv_learning_progress)
        tvYue = findViewById(R.id.tv_daily_yue)
        tvJyutping = findViewById(R.id.tv_daily_jyutping)
        tvMandarin = findViewById(R.id.tv_daily_mandarin)
        tvScene = findViewById(R.id.tv_daily_scene)
        tvListenStatus = findViewById(R.id.tv_listen_status)
        tvChallengeHint = findViewById(R.id.tv_challenge_hint)
        tvFeedback = findViewById(R.id.tv_answer_feedback)
        challengeContent = findViewById(R.id.challenge_content)
        btnPlay = findViewById(R.id.btn_daily_play)
        btnStart = findViewById(R.id.btn_start_challenge)
        optionButtons = listOf(
            findViewById(R.id.btn_option_1),
            findViewById(R.id.btn_option_2),
            findViewById(R.id.btn_option_3),
        )
    }

    private fun bindContent() {
        tvYue.text = sentence.cantonese
        tvJyutping.text = sentence.jyutping
        tvJyutping.visibility = if (Prefs.showJyutping(this)) View.VISIBLE else View.GONE
        tvMandarin.text = "普通话释义：${sentence.mandarin}"
        tvScene.text = "使用场景：${sentence.scene}"
        setOptionsEnabled(false)
    }

    private fun applySettings() {
        val scale = Prefs.fontScale(this)
        tvYue.setTextSize(TypedValue.COMPLEX_UNIT_SP, 27f * scale)
        tvJyutping.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        tvMandarin.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f * scale)
        tvScene.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f * scale)
        tvProgress.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f * scale)
        tvListenStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        tvChallengeHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f * scale)
        tvFeedback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale)
        optionButtons.forEach { it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f * scale) }

        if (Prefs.highContrast(this)) {
            tvYue.setTextColor(Color.BLACK)
            tvMandarin.setTextColor(Color.parseColor("#222222"))
            tvScene.setTextColor(Color.BLACK)
            tvListenStatus.setTextColor(Color.parseColor("#222222"))
            tvChallengeHint.setTextColor(Color.parseColor("#222222"))
        }
    }

    private fun playStudyAudio() {
        tvListenStatus.text = "正在播放学习音频……"
        player.playRaw(
            this,
            sentence.audio,
            onError = { message -> tvListenStatus.text = message },
            onComplete = {
                tvListenStatus.text = "学习播放结束。开始挑战后还需完整听一遍并答对题目。"
            },
            onStarted = { tvListenStatus.text = "正在播放学习音频，请完整听完。" },
        )
    }

    private fun onPrimaryAction() {
        when {
            !challengeStarted -> startChallenge()
            answered && !finished -> loadQuestion(questionIndex + 1)
            else -> startChallenge()
        }
    }

    /** 当天句子排第一，其余题目按题库顺序轮换，保证每次不同。 */
    private fun buildQuizQueue(): List<QuizQuestion> {
        val bank = LocalContent.quizQuestions
        if (bank.isEmpty()) return emptyList()
        val start = bank.indexOfFirst { it.cantonese == sentence.cantonese }.takeIf { it >= 0 } ?: 0
        return List(bank.size) { offset -> bank[(start + offset) % bank.size] }
    }

    private fun startChallenge() {
        quizQueue = buildQuizQueue()
        if (quizQueue.isEmpty()) {
            tvListenStatus.text = "题库暂时为空，请稍后再试。"
            return
        }
        questionIndex = 0
        finished = false
        loadQuestion(0)
    }

    private fun loadQuestion(index: Int) {
        if (index !in quizQueue.indices) return
        player.stop()
        questionIndex = index
        val question = quizQueue[index]
        currentQuestion = question
        tvYue.text = question.cantonese
        tvJyutping.text = question.jyutping
        challengeStarted = true
        listened = false
        answered = false
        tvMandarin.visibility = View.GONE
        tvScene.visibility = View.GONE
        tvFeedback.text = ""
        challengeContent.visibility = View.VISIBLE
        question.options.forEachIndexed { optionIndex, option ->
            optionButtons[optionIndex].text = "${'A' + optionIndex}. $option"
        }
        setOptionsEnabled(false)
        btnStart.text = "重新开始挑战"
        btnPlay.text = "听粤语"
        tvChallengeHint.text =
            "第 ${index + 1} / ${quizQueue.size} 题。完整听完后，从三个选项中选择意思。"
        renderProgress()
        playChallengeAudio()
    }

    private fun playChallengeAudio() {
        val question = currentQuestion ?: return
        setOptionsEnabled(false)
        btnPlay.text = if (answered) "重听粤语" else "重听挑战音频"
        tvListenStatus.text = "正在准备挑战音频……"
        player.playRaw(
            this,
            question.audio,
            onError = { message ->
                tvListenStatus.text = message
                if (listened && !answered) {
                    setOptionsEnabled(true)
                    tvChallengeHint.text = "刚才已完整听过，可以直接选择，也可以重听。"
                }
            },
            onComplete = {
                listened = true
                if (answered) {
                    tvListenStatus.text = "重听结束，释义和解释已展开。"
                } else {
                    tvListenStatus.text = "已完整听完，请选择这句粤语的意思。"
                    tvChallengeHint.text = "答错可以重听再选；答对后看解释，再点「继续练习」。"
                    setOptionsEnabled(true)
                }
            },
            onStarted = {
                tvListenStatus.text = if (answered) "正在重听粤语……" else "正在播放，请完整听完再作答。"
            },
        )
    }

    private fun answer(selected: Int) {
        val question = currentQuestion ?: return
        if (!challengeStarted || !listened || answered) return
        if (selected != question.answer) {
            tvFeedback.text = "还不太对。可以点「听粤语」重听，再选一次。"
            tvChallengeHint.text = "别着急，再听听关键词，其他选项仍可继续选择。"
            return
        }

        answered = true
        setOptionsEnabled(false)
        tvMandarin.visibility = View.VISIBLE
        tvScene.visibility = View.VISIBLE
        tvMandarin.text = "粤语原句：${question.cantonese}\n普通话释义：${question.meaning}"
        tvScene.text = "解释：${question.explanation}"
        tvFeedback.text = "答对了！"
        btnPlay.text = "重听粤语"

        val hasMore = questionIndex + 1 < quizQueue.size
        finished = !hasMore
        if (hasMore) {
            btnStart.text = "继续练习"
            tvChallengeHint.text = "第 ${questionIndex + 1} / ${quizQueue.size} 题已完成。"
        } else {
            btnStart.text = "重新开始"
            tvChallengeHint.text = "全部 ${quizQueue.size} 题已完成。"
        }
        checkIn(hasMore)
    }

    private fun checkIn(hasMore: Boolean) {
        val wasCompleted = LearningStore.progress(this).completedToday
        val progress = LearningStore.completeToday(this)
        renderProgress()
        val nextHint = if (hasMore) {
            "点「继续练习」做下一题。"
        } else {
            "本题库 ${quizQueue.size} 题已全部练完，可以点「重新开始」再练一轮。"
        }
        tvListenStatus.text = if (wasCompleted) {
            "今天已经打过卡，本次练习不重复累计。$nextHint"
        } else {
            "今日学习完成，已自动打卡！连续 ${progress.streakDays} 天，累计 ${progress.totalDays} 天。$nextHint"
        }
    }

    private fun setOptionsEnabled(enabled: Boolean) {
        optionButtons.forEach { button ->
            button.isEnabled = enabled
            button.alpha = if (enabled) 1f else 0.55f
        }
    }

    private fun renderProgress() {
        val progress = LearningStore.progress(this)
        val quiz = if (challengeStarted && quizQueue.isNotEmpty()) {
            " · 第 ${minOf(questionIndex + 1, quizQueue.size)} / ${quizQueue.size} 题"
        } else {
            ""
        }
        val today = if (progress.completedToday) " · 今日已打卡" else " · 今日待完成"
        tvProgress.text = "连续 ${progress.streakDays} 天 · 累计 ${progress.totalDays} 天$quiz$today"
    }

    override fun onResume() {
        super.onResume()
        if (::tvJyutping.isInitialized) {
            tvJyutping.visibility = if (Prefs.showJyutping(this)) View.VISIBLE else View.GONE
        }
    }

    override fun onStop() {
        if (player.isPlayingNow()) {
            player.stop()
            if (challengeStarted && !answered) {
                setOptionsEnabled(listened)
                tvListenStatus.text = if (listened) {
                    "播放已停止，可以继续作答或重听。"
                } else {
                    "本次没有完整听完，请返回页面后重新播放。"
                }
            }
        }
        super.onStop()
    }

    override fun onModeChanged(mode: String) {
        BackButton.bind(this, BackButton.Destination.UP, "返回")
    }

    override fun onDestroy() {
        player.stop()
        super.onDestroy()
    }
}
