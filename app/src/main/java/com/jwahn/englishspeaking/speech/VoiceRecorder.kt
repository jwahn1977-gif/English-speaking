package com.jwahn.englishspeaking.speech

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/** 내 목소리 녹음 → 원어민 음성과 번갈아 들어 비교하기 */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null
    private val file = File(context.cacheDir, "my_voice.m4a")

    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording
    private val _playing = MutableStateFlow(false)
    val playing: StateFlow<Boolean> = _playing

    /** 어떤 문장을 녹음했는지 (문장이 바뀌면 예전 녹음은 쓰지 않는다) */
    var recordedFor: String? = null
        private set

    fun hasRecording(text: String) = recordedFor == text && file.exists() && file.length() > 0

    /** 녹음 시작. 실패하면 false (권한 없음, 다른 앱이 마이크 사용 중 등) */
    fun start(text: String): Boolean {
        stopPlaying()
        release()
        file.delete()
        return runCatching {
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(96_000)
            r.setOutputFile(file.path)
            r.prepare()
            r.start()
            recorder = r
            recordedFor = text
            _recording.value = true
        }.onFailure { release() }.isSuccess
    }

    fun stop() {
        val r = recorder ?: return
        runCatching { r.stop() }.onFailure { file.delete(); recordedFor = null }
        release()
    }

    private fun release() {
        runCatching { recorder?.release() }
        recorder = null
        _recording.value = false
    }

    fun play(onDone: () -> Unit = {}) {
        stopPlaying()
        if (!file.exists()) { onDone(); return }
        runCatching {
            player = MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                setDataSource(file.path)
                prepare()
                setOnCompletionListener { stopPlaying(); onDone() }
                setOnErrorListener { _, _, _ -> stopPlaying(); onDone(); true }
                _playing.value = true
                start()
            }
        }.onFailure { stopPlaying(); onDone() }
    }

    fun stopPlaying() {
        player?.let { p -> runCatching { if (p.isPlaying) p.stop() }; runCatching { p.release() } }
        player = null
        _playing.value = false
    }

    fun close() {
        stop()
        stopPlaying()
    }
}
