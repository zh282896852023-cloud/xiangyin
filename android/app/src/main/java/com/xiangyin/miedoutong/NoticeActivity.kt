package com.xiangyin.miedoutong

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.FileProvider
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import java.io.File

/**
 * 拍照听通知：系统相机 → 端侧中文 OCR（图片不上传）→ 可修改文字 →
 * 后端 /api/notice-speak 生成粤语口语稿与粤语音频。
 */
class NoticeActivity : ModeActivity() {

    override val showModeBar: Boolean = false

    private lateinit var ivNotice: ImageView
    private lateinit var etNotice: EditText
    private lateinit var tvStatus: TextView
    private lateinit var btnSpeak: Button
    private lateinit var cardSpoken: View
    private lateinit var tvSpoken: TextView
    private lateinit var btnPause: Button
    private lateinit var tvPlayStatus: TextView
    private lateinit var btnViewOriginal: TextView
    private lateinit var tvOriginalView: TextView
    private lateinit var cardHighlights: View
    private lateinit var tvHighlights: TextView

    private lateinit var recognizer: TextRecognizer
    private val player = AudioPlayer()

    private var photoFile: File? = null
    private var originalText = ""
    private var audioUrl: String? = null
    private var generatedFromText: String? = null
    private var paused = false
    private var showingOriginal = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_notice)
        PageChrome.bindHeader(
            this,
            "通知",
            "拍照听通知",
            "拍照或选择图片，识别通知内容后听粤语。",
        )

        ivNotice = findViewById(R.id.iv_notice)
        etNotice = findViewById(R.id.et_notice)
        tvStatus = findViewById(R.id.tv_notice_status)
        btnSpeak = findViewById(R.id.btn_speak)
        cardSpoken = findViewById(R.id.card_spoken)
        tvSpoken = findViewById(R.id.tv_spoken)
        btnPause = findViewById(R.id.btn_pause)
        tvPlayStatus = findViewById(R.id.tv_notice_play_status)
        btnViewOriginal = findViewById(R.id.btn_view_original)
        tvOriginalView = findViewById(R.id.tv_original_view)
        cardHighlights = findViewById(R.id.card_highlights)
        tvHighlights = findViewById(R.id.tv_highlights)

        player.speechRate = Prefs.speechRate(this)
        recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())

        bindAction(findViewById(R.id.btn_back), "返回首页", R.raw.prompt_back) { finish() }
        bindAction(findViewById(R.id.btn_retake), "拍一张", R.raw.prompt_capture) { launchCamera() }
        bindAction(findViewById(R.id.btn_gallery), "从相册选", R.raw.prompt_gallery) { pickGallery() }
        bindAction(findViewById(R.id.btn_replay_audio), "重播", R.raw.prompt_replay) { playAudio() }
        bindAction(btnSpeak, "听粤语", R.raw.prompt_play_yue) { speakNotice() }
        bindAction(btnPause, "暂停或继续", R.raw.prompt_pause) {
            when {
                player.isPlayingNow() -> {
                    player.pause()
                    paused = true
                    btnPause.text = "继续"
                    tvPlayStatus.text = "已暂停。"
                }
                paused -> {
                    player.resume()
                    paused = false
                    btnPause.text = "暂停"
                    tvPlayStatus.text = "继续播放……"
                }
                else -> playAudio()
            }
        }
        bindAction(btnViewOriginal, "查看或收起原文", R.raw.prompt_original) {
            showingOriginal = !showingOriginal
            tvOriginalView.visibility = if (showingOriginal) View.VISIBLE else View.GONE
            btnViewOriginal.text = if (showingOriginal) "收起原文" else "查看原文"
            if (showingOriginal) {
                tvOriginalView.text = originalText.ifBlank {
                    etNotice.text.toString().ifBlank { "还没有识别到原文。" }
                }
            }
        }

        setupPinchZoom()
        setupTextWatcher()

        when {
            intent.getBooleanExtra(EXTRA_AUTO_CAPTURE, false) -> launchCamera()
            intent.getBooleanExtra(EXTRA_PICK_GALLERY, false) -> pickGallery()
            else -> tvStatus.text = "点「拍一张」或「从相册选」，两种方式使用同一识别流程。"
        }

        PageChrome.applyTextPreferences(this, findViewById(android.R.id.content))
    }

    private fun setupTextWatcher() {
        etNotice.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                val text = s?.toString()?.trim().orEmpty()
                cardHighlights.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
                tvHighlights.text =
                    ChineseConvert.apply(NoticeHighlights.format(text), Prefs.script(this@NoticeActivity))
                val generated = generatedFromText
                if (generated != null && generated != text) {
                    tvStatus.text = "原文已修改，请点「听粤语」重新生成；「重播」仍播放刚才那段声音。"
                }
            }
        })
    }

    private fun setupPinchZoom() {
        val detector = ScaleGestureDetector(
            this,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val density = resources.displayMetrics.scaledDensity
                    val currentSp = etNotice.textSize / density
                    val next = (currentSp * detector.scaleFactor).coerceIn(14f, 40f)
                    etNotice.setTextSize(TypedValue.COMPLEX_UNIT_SP, next)
                    return true
                }
            }
        )
        etNotice.setOnTouchListener { _, event ->
            detector.onTouchEvent(event)
            false
        }
    }

    private fun launchCamera() {
        val file = File(cacheDir, "notice_${System.currentTimeMillis()}.jpg")
        photoFile = file
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE).apply {
            putExtra(MediaStore.EXTRA_OUTPUT, uri)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, REQUEST_CAMERA)
        } catch (e: android.content.ActivityNotFoundException) {
            tvStatus.text = "没有找到系统相机，请用「从相册选」。"
        }
    }

    private fun pickGallery() {
        val intent = Intent(Intent.ACTION_GET_CONTENT).apply {
            type = "image/*"
            addCategory(Intent.CATEGORY_OPENABLE)
        }
        startActivityForResult(intent, REQUEST_GALLERY)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CAMERA) {
            if (resultCode != RESULT_OK) {
                tvStatus.text = "已取消拍照。"
                return
            }
            val file = photoFile
            if (file == null || !file.exists() || file.length() == 0L) {
                tvStatus.text = "没有拍到照片，请重拍。"
                return
            }
            processImage(file)
            return
        }
        if (requestCode == REQUEST_GALLERY) {
            if (resultCode != RESULT_OK) return
            val uri = data?.data ?: return
            val file = copyToCache(uri)
            if (file == null) {
                tvStatus.text = "这张图片读不出来，请换一张。"
                return
            }
            processImage(file)
        }
    }

    private fun copyToCache(uri: Uri): File? = try {
        val file = File(cacheDir, "picked_${System.currentTimeMillis()}.jpg")
        contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        if (file.exists() && file.length() > 0) file else null
    } catch (e: Exception) {
        null
    }

    private fun processImage(file: File) {
        val bitmap = loadBitmap(file)
        if (bitmap == null) {
            tvStatus.text = "图片读取失败，请重拍。"
            return
        }
        ivNotice.setImageBitmap(bitmap)
        ivNotice.visibility = View.VISIBLE
        player.stop()
        audioUrl = null
        generatedFromText = null
        originalText = ""
        etNotice.setText("")
        cardSpoken.visibility = View.GONE
        btnSpeak.isEnabled = false
        tvStatus.text = "正在本机识别文字……（图片不会上传）"

        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                val text = result.text.trim()
                if (text.isEmpty()) {
                    tvStatus.text = "没有识别到文字。可以重拍，或直接在下面手动输入。"
                } else {
                    etNotice.setText(text)
                    originalText = text
                    tvStatus.text = "识别完成。请对照原图修改错字和数字，再点「听粤语」。"
                }
                btnSpeak.isEnabled = true
            }
            .addOnFailureListener { error ->
                tvStatus.text = "本机识别失败：${error.message ?: "未知错误"}。可以直接输入文字，或重拍。"
                btnSpeak.isEnabled = true
            }
    }

    private fun loadBitmap(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) {
            sample *= 2
        }
        val bitmap = BitmapFactory.decodeFile(
            file.absolutePath,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null

        val orientation = try {
            ExifInterface(file.absolutePath)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun speakNotice() {
        val text = etNotice.text.toString().trim()
        if (text.isEmpty()) {
            tvStatus.text = "先识别或输入通知文字。"
            return
        }
        btnSpeak.isEnabled = false
        tvStatus.text = "正在把通知讲成粤语……"

        Thread {
            try {
                val result = ApiClient.noticeSpeak(text)
                runOnUiThread {
                    btnSpeak.isEnabled = true
                    audioUrl = result.audioUrl
                    generatedFromText = text
                    tvSpoken.text = result.spokenText
                    cardSpoken.visibility = View.VISIBLE
                    if (originalText.isBlank()) originalText = text
                    tvStatus.text = "粤语播报已生成。"
                    playAudio()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    btnSpeak.isEnabled = true
                    tvStatus.text = e.message ?: "生成粤语播报失败，请重试。"
                }
            }
        }.start()
    }

    private fun playAudio() {
        val url = audioUrl ?: return
        paused = false
        btnPause.text = "暂停"
        tvPlayStatus.text = "正在播放粤语播报……"
        player.playUrl(
            url,
            onError = { message -> tvPlayStatus.text = message },
            onComplete = {
                paused = false
                btnPause.text = "播放"
                tvPlayStatus.text = "播放结束，可点「重播」。"
            },
        )
    }

    override fun onDestroy() {
        recognizer.close()
        player.stop()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_AUTO_CAPTURE = "auto_capture"
        const val EXTRA_PICK_GALLERY = "pick_gallery"
        private const val REQUEST_CAMERA = 4001
        private const val REQUEST_GALLERY = 4002
    }
}
