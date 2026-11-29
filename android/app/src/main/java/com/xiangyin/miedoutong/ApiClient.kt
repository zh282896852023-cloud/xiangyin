package com.xiangyin.miedoutong

import android.os.SystemClock
import android.util.Log
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL

data class PipelineResult(
    val asrText: String,
    val translatedText: String,
    val audioUrl: String,
)

data class NoticeResult(
    val spokenText: String,
    val audioUrl: String,
)

data class SocialStyle(
    val text: String,
    val jyutping: String,
    val audioUrl: String,
)

data class SocialStylesResult(
    val friend: SocialStyle,
    val formal: SocialStyle,
)

/** 与现有 Flask 后端通信：POST /api/pipeline、POST /api/translate。 */
object ApiClient {

    private val baseUrl: String = BuildConfig.APP_BASE_URL.trimEnd('/')

    class ApiException(message: String) : Exception(message)

    fun pipeline(
        file: File,
        fileName: String,
        sourceLang: String,
        targetLang: String,
        requestId: String,
        onAsr: (String) -> Unit = {},
        onTranslation: (String, String) -> Unit = { _, _ -> },
    ): PipelineResult {
        val startedAt = SystemClock.elapsedRealtime()
        val boundary = "----miedoutong" + System.currentTimeMillis()
        val connection = (URL("$baseUrl/api/pipeline").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/x-ndjson")
            setRequestProperty("X-Request-Id", requestId)
        }
        try {
            val uploadStartedAt = SystemClock.elapsedRealtime()
            connection.outputStream.use { out ->
                writeField(out, boundary, "source_lang", sourceLang)
                writeField(out, boundary, "target_lang", targetLang)
                writeFile(out, boundary, "audio", fileName, file)
                out.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            val uploadMs = SystemClock.elapsedRealtime() - uploadStartedAt
            val waitStartedAt = SystemClock.elapsedRealtime()
            val status = connection.responseCode
            val responseWaitMs = SystemClock.elapsedRealtime() - waitStartedAt
            val readStartedAt = SystemClock.elapsedRealtime()
            var result: PipelineResult? = null
            var finalJson: JSONObject? = null
            val streaming = status in 200..299 && connection.contentType.orEmpty().contains("application/x-ndjson")

            if (streaming) {
                connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) continue
                        val event = parseJson(line, status)
                        if (!event.optBoolean("ok")) throw ApiException(errorMessage(event, status))
                        when (event.optString("type")) {
                            "asr" -> onAsr(event.optString("asr_text"))
                            "translation" -> onTranslation(
                                event.optString("asr_text"),
                                event.optString("translated_text"),
                            )
                            "result" -> {
                                val audioUrl = event.optString("audio_url")
                                if (audioUrl.isBlank()) {
                                    throw ApiException("服务没有返回译文音频地址，请重试。")
                                }
                                result = PipelineResult(
                                    asrText = event.optString("asr_text"),
                                    translatedText = event.optString("translated_text"),
                                    audioUrl = absoluteUrl(audioUrl),
                                )
                                finalJson = event
                            }
                        }
                    }
                }
            } else {
                val json = parseJson(readBody(connection, status), status)
                if (status !in 200..299 || !json.optBoolean("ok")) {
                    throw ApiException(errorMessage(json, status))
                }
                val audioUrl = json.optString("audio_url")
                if (audioUrl.isBlank()) {
                    throw ApiException("服务没有返回译文音频地址，请重试。")
                }
                onAsr(json.optString("asr_text"))
                onTranslation(json.optString("asr_text"), json.optString("translated_text"))
                result = PipelineResult(
                    asrText = json.optString("asr_text"),
                    translatedText = json.optString("translated_text"),
                    audioUrl = absoluteUrl(audioUrl),
                )
                finalJson = json
            }
            val responseReadMs = SystemClock.elapsedRealtime() - readStartedAt
            val json = finalJson ?: throw ApiException("服务没有返回完整处理结果，请重试。")
            val pipelineResult = result ?: throw ApiException("服务没有返回完整处理结果，请重试。")
            Log.i(
                "TranslationPerf",
                "phase=network request_id=$requestId direction=$sourceLang-$targetLang " +
                    "audio_bytes=${file.length()} upload_ms=$uploadMs response_wait_ms=$responseWaitMs " +
                    "response_read_ms=$responseReadMs streaming=$streaming " +
                    "client_total_ms=${SystemClock.elapsedRealtime() - startedAt} " +
                    "server=${json.optJSONObject("timing_ms")} services=${json.optJSONObject("service_timing_ms")}",
            )
            return pipelineResult
        } catch (e: SocketTimeoutException) {
            throw ApiException("等待服务响应超时。请确认电脑上的 Flask 仍在运行，然后重新按住按钮说一句。")
        } catch (e: IOException) {
            throw ApiException("无法连接电脑上的服务。请确认 Flask 已启动，并已在电脑终端执行 adb reverse tcp:5003 tcp:5003，然后重新按住按钮说一句。")
        } finally {
            connection.disconnect()
        }
    }

    fun translate(text: String, sourceLang: String, targetLang: String): String {
        val connection = (URL("$baseUrl/api/translate").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val payload = JSONObject()
                .put("text", text)
                .put("source_lang", sourceLang)
                .put("target_lang", targetLang)
                .toString()
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val json = parseJson(readBody(connection, status), status)
            if (status !in 200..299 || !json.optBoolean("ok")) {
                throw ApiException(errorMessage(json, status))
            }
            val result = json.optString("text")
            if (result.isBlank()) {
                throw ApiException("服务没有返回译文，请重试。")
            }
            return result
        } catch (e: SocketTimeoutException) {
            throw ApiException("等待服务响应超时，请稍后重试。")
        } catch (e: IOException) {
            throw ApiException("无法连接电脑上的服务。请确认 Flask 已启动，并在电脑终端执行 adb reverse tcp:5003 tcp:5003。")
        } finally {
            connection.disconnect()
        }
    }

    /** 通知文字 → 粤语口语稿 + 粤语音频；图片与文字都不落库。 */
    fun noticeSpeak(text: String): NoticeResult {
        val connection = (URL("$baseUrl/api/notice-speak").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val payload = JSONObject().put("text", text).toString()
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val json = parseJson(readBody(connection, status), status)
            if (status !in 200..299 || !json.optBoolean("ok")) {
                throw ApiException(errorMessage(json, status))
            }
            val spoken = json.optString("spoken_text")
            val audioUrl = json.optString("audio_url")
            if (spoken.isBlank() || audioUrl.isBlank()) {
                throw ApiException("服务没有返回粤语播报，请重试。")
            }
            return NoticeResult(spoken, absoluteUrl(audioUrl))
        } catch (e: SocketTimeoutException) {
            throw ApiException("生成粤语播报超时。请确认电脑上的 Flask 仍在运行，然后重试。")
        } catch (e: IOException) {
            throw ApiException("无法连接电脑上的服务。请确认 Flask 已启动，并在电脑终端执行 adb reverse tcp:5003 tcp:5003。")
        } finally {
            connection.disconnect()
        }
    }

    /** 普通话录音识别，仅返回文字，由社交翻译页继续生成两种语气。 */
    fun transcribe(file: File, fileName: String, language: String = "zh"): String {
        val boundary = "----miedoutong" + System.currentTimeMillis()
        val connection = (URL("$baseUrl/api/asr").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 120_000
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }
        try {
            connection.outputStream.use { out ->
                writeField(out, boundary, "language", language)
                writeFile(out, boundary, "audio", fileName, file)
                out.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            }
            val status = connection.responseCode
            val json = parseJson(readBody(connection, status), status)
            if (status !in 200..299 || !json.optBoolean("ok")) {
                throw ApiException(errorMessage(json, status))
            }
            val text = json.optString("text").trim()
            if (text.isBlank()) throw ApiException("没有识别到清晰人声，请靠近麦克风重试。")
            return text
        } catch (e: SocketTimeoutException) {
            throw ApiException("语音识别超时，请稍后重试。")
        } catch (e: IOException) {
            throw ApiException("无法连接电脑上的识别服务。请确认 Flask 已启动，并执行 adb reverse tcp:5003 tcp:5003。")
        } finally {
            connection.disconnect()
        }
    }

    /** 普通话文字生成朋友聊天、礼貌正式两种粤语及粤拼、音频。 */
    fun socialStyles(text: String): SocialStylesResult {
        val connection = (URL("$baseUrl/api/cantonese-styles").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 180_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            val payload = JSONObject().put("text", text).toString()
            connection.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val json = parseJson(readBody(connection, status), status)
            if (status !in 200..299 || !json.optBoolean("ok")) {
                throw ApiException(errorMessage(json, status))
            }
            return SocialStylesResult(
                friend = parseSocialStyle(json.getJSONObject("friend"), "朋友聊天"),
                formal = parseSocialStyle(json.getJSONObject("formal"), "礼貌正式"),
            )
        } catch (e: SocketTimeoutException) {
            throw ApiException("生成两种语气超时，请稍后重试。")
        } catch (e: IOException) {
            throw ApiException("无法连接电脑上的服务。请确认 Flask 已启动，并执行 adb reverse tcp:5003 tcp:5003。")
        } finally {
            connection.disconnect()
        }
    }

    private fun parseSocialStyle(json: JSONObject, label: String): SocialStyle {
        val text = json.optString("text").trim()
        val jyutping = json.optString("jyutping").trim()
        val audioUrl = json.optString("audio_url").trim()
        if (text.isBlank() || jyutping.isBlank() || audioUrl.isBlank()) {
            throw ApiException("服务返回的${label}结果不完整，请重试。")
        }
        return SocialStyle(text, jyutping, absoluteUrl(audioUrl))
    }

    private fun absoluteUrl(path: String): String =
        if (path.startsWith("http://") || path.startsWith("https://")) path else baseUrl + path

    private fun readBody(connection: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun parseJson(body: String, status: Int): JSONObject = try {
        JSONObject(body)
    } catch (e: Exception) {
        throw ApiException("服务返回内容无法解析（HTTP $status）")
    }

    private fun errorMessage(json: JSONObject, status: Int): String {
        val message = json.optString("error")
        if (message.isNotBlank()) return message
        return when (status) {
            400 -> "请求内容不完整（HTTP 400）"
            404 -> "电脑上的服务没有这个接口（HTTP 404）"
            413 -> "录音文件超过 10MB 限制（HTTP 413）"
            502 -> "电脑上的服务处理失败（HTTP 502），请重试"
            else -> "转换失败（HTTP $status）"
        }
    }

    private fun writeField(out: OutputStream, boundary: String, name: String, value: String) {
        val head = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"$name\"\r\n\r\n" +
            "$value\r\n"
        out.write(head.toByteArray(Charsets.UTF_8))
    }

    private fun writeFile(out: OutputStream, boundary: String, name: String, fileName: String, file: File) {
        val head = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"$name\"; filename=\"$fileName\"\r\n" +
            "Content-Type: ${mimeType(fileName)}\r\n\r\n"
        out.write(head.toByteArray(Charsets.UTF_8))
        file.inputStream().use { it.copyTo(out) }
        out.write("\r\n".toByteArray(Charsets.UTF_8))
    }

    private fun mimeType(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "wav" -> "audio/wav"
        "mp3" -> "audio/mpeg"
        "m4a", "mp4" -> "audio/mp4"
        "aac" -> "audio/aac"
        "ogg" -> "audio/ogg"
        "amr" -> "audio/amr"
        "flac" -> "audio/flac"
        "opus" -> "audio/opus"
        "webm" -> "audio/webm"
        else -> "application/octet-stream"
    }
}
