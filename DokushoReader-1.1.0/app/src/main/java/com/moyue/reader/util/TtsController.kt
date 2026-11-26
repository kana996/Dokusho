package com.moyue.reader.util

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/**
 * 使用系统 TTS 朗读纯文本。应用本身仍然没有网络权限；
 * 语音是否离线取决于手机里安装的 TTS 引擎和语音包。
 */
class TtsController(context: Context) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private var engine: TextToSpeech? = null
    private var ready = false
    private var failed = false
    private var pending: Request? = null
    private var generation = 0
    private var lastUtteranceId: String? = null
    private var onDone: (() -> Unit)? = null
    private var onError: ((String) -> Unit)? = null

    private data class Request(
        val text: String,
        val onDone: () -> Unit,
        val onError: (String) -> Unit,
    )

    init {
        engine = TextToSpeech(context.applicationContext) { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    val tts = engine ?: return@post
                    ready = true
                    tts.setSpeechRate(0.95f)
                    tts.setPitch(1.0f)
                    tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit

                        override fun onDone(utteranceId: String?) {
                            mainHandler.post {
                                if (utteranceId != null && utteranceId == lastUtteranceId) {
                                    lastUtteranceId = null
                                    val callback = onDone
                                    onDone = null
                                    onError = null
                                    callback?.invoke()
                                }
                            }
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            reportError("系统朗读失败")
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            reportError("系统朗读失败（错误码 $errorCode）")
                        }
                    })
                    pending?.let { request ->
                        pending = null
                        speakNow(request)
                    }
                } else {
                    failed = true
                    val request = pending
                    pending = null
                    request?.onError?.invoke("系统 TTS 初始化失败")
                }
            }
        }
    }

    fun speak(text: String, onDone: () -> Unit, onError: (String) -> Unit) {
        val clean = text.replace(Regex("\\s+"), " ").trim()
        if (clean.isBlank()) {
            onError("这里没有可朗读的文字")
            return
        }
        val request = Request(clean, onDone, onError)
        when {
            failed -> onError("系统 TTS 初始化失败")
            ready -> speakNow(request)
            else -> pending = request
        }
    }

    fun stop() {
        generation++
        lastUtteranceId = null
        onDone = null
        onError = null
        pending = null
        runCatching { engine?.stop() }
    }

    fun shutdown() {
        stop()
        runCatching { engine?.shutdown() }
        engine = null
        ready = false
    }

    private fun speakNow(request: Request) {
        val tts = engine ?: run {
            request.onError("系统 TTS 不可用")
            return
        }
        tts.stop()
        val requestGeneration = ++generation
        val chunks = splitText(request.text)
        if (chunks.isEmpty()) {
            request.onError("这里没有可朗读的文字")
            return
        }
        val preferred = if (request.text.any { it.code in 0x4E00..0x9FFF }) {
            Locale.SIMPLIFIED_CHINESE
        } else {
            Locale.ENGLISH
        }
        val languageResult = tts.setLanguage(preferred)
        if (languageResult == TextToSpeech.LANG_MISSING_DATA ||
            languageResult == TextToSpeech.LANG_NOT_SUPPORTED
        ) {
            tts.setLanguage(Locale.getDefault())
        }
        onDone = request.onDone
        onError = request.onError
        val ids = chunks.indices.map { "dokusho-$requestGeneration-$it" }
        lastUtteranceId = ids.lastOrNull()
        chunks.forEachIndexed { index, chunk ->
            val mode = if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val result = tts.speak(chunk, mode, null, ids[index])
            if (result == TextToSpeech.ERROR) {
                reportError("系统朗读启动失败")
                return
            }
        }
    }

    private fun reportError(message: String) {
        runCatching { engine?.stop() }
        mainHandler.post {
            lastUtteranceId = null
            val callback = onError
            onDone = null
            onError = null
            callback?.invoke(message)
        }
    }

    private fun splitText(text: String): List<String> {
        val clean = text.trim()
        if (clean.length <= MAX_CHUNK) return listOf(clean)
        val chunks = mutableListOf<String>()
        var start = 0
        while (start < clean.length) {
            var end = minOf(start + MAX_CHUNK, clean.length)
            if (end < clean.length) {
                val punctuation = clean.lastIndexOfAny(
                    charArrayOf('。', '！', '？', '；', '.', '!', '?', ';', '\n', '，', ','),
                    end,
                )
                if (punctuation > start + 500) end = punctuation + 1
            }
            val chunk = clean.substring(start, end).trim()
            if (chunk.isNotBlank()) chunks.add(chunk)
            start = end
        }
        return chunks
    }

    companion object {
        private const val MAX_CHUNK = 2800
    }
}
