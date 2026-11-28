package com.jwahn.englishspeaking.speech

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * 앱 안에서 바로 듣는 음성 인식. 말하는 동안 들린 단어를 실시간으로 보여 준다.
 * 시스템 음성 입력 창을 띄우지 않아서, 듣기 → 말하기를 손 대지 않고 이어 갈 수 있다.
 * 반드시 메인 스레드에서 쓴다.
 */
class LiveRecognizer(private val context: Context) {
    private var sr: SpeechRecognizer? = null
    private var onFinal: ((String?) -> Unit)? = null

    private val _partial = MutableStateFlow("")
    /** 지금까지 들린 말 */
    val partial: StateFlow<String> = _partial
    private val _listening = MutableStateFlow(false)
    val listening: StateFlow<Boolean> = _listening
    private val _level = MutableStateFlow(0f)
    /** 목소리 크기 0~1 */
    val level: StateFlow<Float> = _level

    /** minListenMs: 이 시간 동안은 조용해도 끝내지 않는다 (겹쳐 말하기용) */
    fun start(lang: String, minListenMs: Long = 0, onResult: (String?) -> Unit) {
        cancel()
        val r = sr ?: SpeechRecognizer.createSpeechRecognizer(context).also { sr = it }
        onFinal = onResult
        _partial.value = ""
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { _listening.value = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) { _level.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { _level.value = 0f }
            override fun onError(error: Int) {
                // 인식기가 바쁘거나 꼬였으면 다음에 새로 만든다
                if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
                    runCatching { sr?.destroy() }; sr = null
                }
                finish(null)
            }
            override fun onResults(results: Bundle?) {
                finish(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
            }
            override fun onPartialResults(partialResults: Bundle?) {
                partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    ?.takeIf { it.isNotBlank() }?.let { _partial.value = it }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
            if (minListenMs > 0) putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, minListenMs)
        }
        _listening.value = true
        runCatching { r.startListening(intent) }.onFailure { finish(null) }
    }

    private fun finish(text: String?) {
        _listening.value = false
        _level.value = 0f
        val cb = onFinal ?: return
        onFinal = null
        // 최종 결과가 비어도 중간에 들린 말이 있으면 그걸 쓴다
        cb(text?.takeIf { it.isNotBlank() } ?: _partial.value.takeIf { it.isNotBlank() })
    }

    /** 그만 듣고 지금까지 들은 걸로 결과를 낸다 */
    fun stop() { runCatching { sr?.stopListening() } }

    /** 결과 없이 취소 */
    fun cancel() {
        onFinal = null
        runCatching { sr?.cancel() }
        _listening.value = false
        _level.value = 0f
    }

    fun destroy() {
        cancel()
        runCatching { sr?.destroy() }
        sr = null
    }

    companion object {
        fun available(context: Context): Boolean = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    }
}

/** 화면에서 쓰는 말하기 입력. 앱 안 인식이 안 되면 시스템 음성 입력 창으로 대신한다. */
class SpeechController internal constructor(
    private val live: LiveRecognizer,
    private val startImpl: (lang: String, prompt: String?, minListenMs: Long) -> Unit,
) {
    val partial: StateFlow<String> get() = live.partial
    val listening: StateFlow<Boolean> get() = live.listening
    val level: StateFlow<Float> get() = live.level

    fun start(lang: String = "en-US", prompt: String? = null, minListenMs: Long = 0) = startImpl(lang, prompt, minListenMs)
    fun stop() = live.stop()
    fun cancel() = live.cancel()
}

/**
 * onResult(null) = 아무 말도 못 알아들음 (앱 안 인식일 때만).
 * 마이크 권한이 없으면 먼저 물어보고, 거절하면 시스템 음성 입력 창을 쓴다.
 */
@Composable
fun rememberLiveSpeech(onResult: (String?) -> Unit): SpeechController {
    val context = LocalContext.current
    val callback = rememberUpdatedState(onResult)
    val live = remember { LiveRecognizer(context) }
    DisposableEffect(live) { onDispose { live.destroy() } }
    val fallback = rememberSpeechInput { callback.value(it) }
    val pending = remember { arrayOfNulls<() -> Unit>(1) }
    val denied = remember { booleanArrayOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) denied[0] = true
        pending[0]?.invoke(); pending[0] = null
    }
    return remember(live) {
        SpeechController(live) { lang, prompt, minMs ->
            val canLive = LiveRecognizer.available(context)
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            when {
                !canLive -> fallback(lang, prompt)
                hasMic -> live.start(lang, minMs) { callback.value(it) }
                denied[0] -> fallback(lang, prompt)
                else -> {
                    pending[0] = {
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
                            live.start(lang, minMs) { callback.value(it) }
                        else fallback(lang, prompt)
                    }
                    permission.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }
}
