package com.jwahn.englishspeaking.news

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 문장을 끝까지 읽고 돌아오는 음성 출력 (실제로는 TTS, 테스트에서는 가짜) */
fun interface Speaker {
    suspend fun speak(text: String, rate: Float)

    /** 몇 번째 문장인지 알려 주며 읽기 (여러 나라 억양 섞기용). 기본은 그냥 읽기 */
    suspend fun speakAt(text: String, rate: Float, index: Int, mixAccents: Boolean) = speak(text, rate)

    /** 곧 읽을 문장 음성을 미리 준비 (AI 성우 음성 받아 두기). 기본은 아무것도 안 함 */
    fun prepare(text: String, index: Int, mixAccents: Boolean) {}
}

data class PlayerState(
    val lessonId: Long = 0,
    val title: String = "",
    val sentences: List<String> = emptyList(),
    val index: Int = 0,
    val playing: Boolean = false,
    val rate: Float = 1.0f,
    val repeat: Int = 1,
    /** 문장마다 다른 나라 억양으로 */
    val mixAccents: Boolean = false,
    /** 문장이 끝나면 따라 말할 시간만큼 쉬기 */
    val speakPause: Boolean = false,
) {
    val active: Boolean get() = lessonId != 0L && sentences.isNotEmpty()
    val current: String get() = sentences.getOrElse(index) { "" }
}

/**
 * 뉴스 듣기 플레이어. 화면과 분리되어 앱 전체에 하나만 존재하므로
 * 화면을 나가거나 폰 화면이 꺼져도(포그라운드 서비스와 함께) 계속 재생된다.
 */
class NewsPlayer(
    private val scope: CoroutineScope,
    private val speaker: Speaker,
    private val stopSpeech: () -> Unit,
    private val onSentenceDone: suspend (lessonId: Long, index: Int) -> Unit = { _, _ -> },
    private val gapMs: Long = 400,
    private val repeatGapMs: Long = 700,
) {
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state

    /** 재생 시작/정지 때 서비스를 켜고 끄기 위한 콜백 */
    var onPlayingChanged: (Boolean) -> Unit = {}

    private var job: Job? = null

    fun load(lessonId: Long, title: String, sentences: List<String>, startIndex: Int, rate: Float) {
        if (_state.value.lessonId == lessonId && _state.value.sentences == sentences) return
        pause()
        _state.value = PlayerState(
            lessonId = lessonId, title = title, sentences = sentences,
            index = startIndex.coerceIn(0, (sentences.size - 1).coerceAtLeast(0)), rate = rate,
            repeat = _state.value.repeat,
            speakPause = _state.value.speakPause,
        )
        prepareAhead()
    }

    /** 지금 문장과 다음 몇 문장의 음성을 미리 받아, 재생 버튼을 누르면 바로 나오게 한다 */
    private fun prepareAhead(count: Int = PREFETCH_AHEAD) {
        val s = _state.value
        if (!s.active) return
        for (i in s.index until (s.index + count).coerceAtMost(s.sentences.size)) {
            runCatching { speaker.prepare(s.sentences[i], i, s.mixAccents) }
        }
    }

    fun play() {
        val s = _state.value
        if (!s.active || job?.isActive == true) return
        setPlaying(true)
        job = scope.launch {
            while (true) {
                val st = _state.value
                val text = st.current
                prepareAhead()
                repeat(st.repeat) { r ->
                    speaker.speakAt(text, st.rate, st.index, st.mixAccents)
                    if (r < st.repeat - 1) delay(repeatGapMs)
                    if (_state.value.speakPause) delay(pauseFor(text, st.rate))
                }
                onSentenceDone(st.lessonId, st.index)
                delay(gapMs)
                val now = _state.value
                if (now.index >= now.sentences.lastIndex) {
                    _state.update { it.copy(playing = false) }
                    onPlayingChanged(false)
                    break
                }
                _state.update { it.copy(index = it.index + 1) }
            }
        }
    }

    fun pause() {
        job?.cancel()
        job = null
        stopSpeech()
        if (_state.value.playing) setPlaying(false)
    }

    fun toggle() = if (_state.value.playing) pause() else play()

    /** 특정 문장으로 이동. 재생 중이었다면 그 문장부터 다시 읽는다 */
    fun seek(index: Int, autoplay: Boolean = _state.value.playing) {
        val s = _state.value
        if (!s.active) return
        val wasPlaying = job?.isActive == true
        job?.cancel(); job = null
        stopSpeech()
        _state.update { it.copy(index = index.coerceIn(0, it.sentences.lastIndex)) }
        if (!autoplay) prepareAhead()
        if (autoplay) play() else if (wasPlaying) setPlaying(false)
    }

    fun next() = seek(_state.value.index + 1)
    fun prev() = seek(_state.value.index - 1)

    fun setRate(rate: Float) = _state.update { it.copy(rate = rate) }
    fun setRepeat(n: Int) = _state.update { it.copy(repeat = n.coerceIn(1, 5)) }
    fun setMixAccents(on: Boolean) { _state.update { it.copy(mixAccents = on) }; prepareAhead() }
    fun setSpeakPause(on: Boolean) = _state.update { it.copy(speakPause = on) }

    /** 따라 말하기에 필요한 시간: 단어당 약 0.45초 (속도가 느리면 더 길게) */
    fun pauseFor(text: String, rate: Float): Long =
        (text.split(Regex("\\s+")).count { it.isNotBlank() } * 450L / rate.coerceIn(0.5f, 2f)).toLong() + 600L

    /** 완전히 종료 (알림의 '닫기') */
    fun close() {
        pause()
        _state.value = PlayerState(repeat = _state.value.repeat)
    }

    companion object {
        /** 연습 탭 '연속 듣기'에 쓰는 가짜 기사 번호 (뉴스 기사는 1부터) */
        const val PRACTICE_ID = -1L

        /** 미리 받아 둘 문장 수 (지금 문장 포함) */
        const val PREFETCH_AHEAD = 3
    }

    private fun setPlaying(p: Boolean) {
        _state.update { it.copy(playing = p) }
        onPlayingChanged(p)
    }
}
