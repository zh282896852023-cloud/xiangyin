package com.xiangyin.miedoutong

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import java.io.File

/** 统一播放器：切换时先停掉上一段；支持语速；网络音频与本地音频共用。 */
class AudioPlayer {

    private var player: MediaPlayer? = null

    /** 1.0 为正常语速，由「我的」页面设置。 */
    var speechRate: Float = 1.0f

    fun stop() {
        player?.let { mp ->
            try {
                if (mp.isPlaying) mp.stop()
            } catch (_: IllegalStateException) {
            }
            try {
                mp.release()
            } catch (_: Exception) {
            }
        }
        player = null
    }

    fun playUrl(
        url: String,
        onError: (String) -> Unit,
        onComplete: (() -> Unit)? = null,
        onStarted: (() -> Unit)? = null,
    ) {
        stop()
        try {
            val mp = PlayerFactory.create()
            player = mp
            mp.setDataSource(url)
            mp.setOnPreparedListener {
                applyRate(it)
                it.start()
                onStarted?.invoke()
            }
            mp.setOnCompletionListener { onComplete?.invoke() }
            mp.setOnErrorListener { _, _, _ ->
                onError("音频播放失败，点重播可再试。")
                stop()
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            stop()
            onError("音频播放失败：${e.message ?: "未知错误"}")
        }
    }

    /** 播放 res/raw 下的固定短句；先复制到缓存，确保离线可播。 */
    fun playRaw(
        context: Context,
        resId: Int,
        onError: (String) -> Unit,
        onComplete: (() -> Unit)? = null,
        onStarted: (() -> Unit)? = null,
    ) {
        stop()
        try {
            val cacheDir = File(context.cacheDir, "bundled-audio").apply { mkdirs() }
            val target = File(cacheDir, "phrase_$resId.wav")
            if (!target.exists() || target.length() == 0L) {
                context.resources.openRawResource(resId).use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                }
            }
            val mp = PlayerFactory.create()
            player = mp
            mp.setDataSource(target.absolutePath)
            mp.setOnPreparedListener {
                applyRate(it)
                it.start()
                onStarted?.invoke()
            }
            mp.setOnCompletionListener { onComplete?.invoke() }
            mp.setOnErrorListener { _, _, _ ->
                onError("这条短句的音频缺失或无法播放。")
                stop()
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            stop()
            onError("这条短句的音频缺失或无法播放。")
        }
    }

    fun setRate(rate: Float) {
        speechRate = rate
        player?.let { applyRate(it) }
    }

    fun pause() {
        player?.let {
            try {
                if (it.isPlaying) it.pause()
            } catch (_: IllegalStateException) {
            }
        }
    }

    fun resume() {
        player?.let {
            try {
                it.start()
            } catch (_: IllegalStateException) {
            }
        }
    }

    fun isPlayingNow(): Boolean = try {
        player?.isPlaying == true
    } catch (_: IllegalStateException) {
        false
    }

    private fun applyRate(mp: MediaPlayer) {
        try {
            mp.playbackParams = mp.playbackParams.setSpeed(speechRate)
        } catch (_: Exception) {
            // 个别机型不支持变速，按原速播放
        }
    }

    private object PlayerFactory {
        fun create(): MediaPlayer {
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            return mp
        }
    }
}
