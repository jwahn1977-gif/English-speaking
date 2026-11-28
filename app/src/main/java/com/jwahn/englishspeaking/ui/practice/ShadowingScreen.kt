package com.jwahn.englishspeaking.ui.practice

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.jwahn.englishspeaking.domain.Dictation
import com.jwahn.englishspeaking.domain.Levels
import com.jwahn.englishspeaking.domain.SpeechScore
import com.jwahn.englishspeaking.domain.Xp
import com.jwahn.englishspeaking.speech.VoiceRecorder
import com.jwahn.englishspeaking.speech.rememberLiveSpeech
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.Celebrate
import com.jwahn.englishspeaking.ui.common.ComboBar
import com.jwahn.englishspeaking.ui.common.EmptyState
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.Screen
import com.jwahn.englishspeaking.ui.common.SectionTitle
import com.jwahn.englishspeaking.ui.common.rememberFeedback
import com.jwahn.englishspeaking.ui.common.scoreColor
import com.jwahn.englishspeaking.ui.vocab.SpokenResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val PASS = 70
private val RATES = listOf(0.7f, 0.85f, 1.0f, 1.15f)
/** 점점 빠르게: 단계마다 속도를 올린다 */
private val RAMP = listOf(0.8f, 0.95f, 1.1f)
private val STAGES = listOf("① 듣기", "② 보며 말하기", "③ 안 보고 말하기")

/** 말하는 데 걸릴 시간 어림 (겹쳐 말하기 때 마이크를 끄지 않을 최소 시간) */
private fun speakMs(text: String, rate: Float): Long =
    (text.split(" ").size * 420L / rate.coerceIn(0.5f, 2f)).toLong() + 1500L

/**
 * 쉐도잉 트레이너: 문장마다 ① 듣기 → ② 보면서 따라 말하기 → ③ 안 보고 따라 말하기.
 * 실시간 자막, 점점 빠르게, 겹쳐 말하기, 손 안 대고 자동 진행, 내 목소리 녹음 비교, 자주 놓친 단어 모음.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShadowingScreen(nav: Nav, startIndex: Int) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all = remember { PracticeQueue.items }
    if (all.isEmpty()) {
        Screen("쉐도잉 트레이너", onBack = nav::back) { EmptyState("🎧", "문장이 없어요", "목록에서 문장을 골라 주세요.", it) }
        return
    }
    var queue by remember { mutableStateOf(all) }
    var idx by rememberSaveable { mutableIntStateOf(startIndex.coerceIn(0, all.lastIndex)) }
    /** 0 듣기 · 1 보며 말하기 · 2 안 보고 말하기 · 3 이 문장 끝 */
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var run by remember { mutableIntStateOf(0) }
    var rate by rememberSaveable { mutableFloatStateOf(RATES.minBy { abs(it - s.ttsRate) }) }
    var ramp by rememberSaveable { mutableStateOf(false) }
    var overlap by rememberSaveable { mutableStateOf(false) }
    var auto by rememberSaveable { mutableStateOf(false) }
    var listenTimes by rememberSaveable { mutableIntStateOf(2) }
    var showKo by rememberSaveable { mutableStateOf(true) }
    var showOptions by rememberSaveable { mutableStateOf(false) }
    var peek by remember { mutableStateOf(false) }
    var hint by remember { mutableStateOf(false) }
    var spoken by remember { mutableStateOf<String?>(null) }
    var heardNothing by remember { mutableIntStateOf(0) }
    var fails by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    /** (문장 번호, 단계) → 점수. -1 = 스스로 채점 */
    val scores = remember { mutableStateMapOf<Pair<Int, Int>, Int>() }
    val weak = remember { mutableStateMapOf<String, Int>() }
    val fb = rememberFeedback()
    val recorder = remember { VoiceRecorder(context) }
    val recording by recorder.recording.collectAsState()
    val (en, ko) = queue[idx.coerceIn(0, queue.lastIndex)]
    fun rateFor(st: Int) = if (ramp) RAMP[st.coerceIn(0, 2)] else rate

    val speech = rememberLiveSpeech { said -> if (said == null) heardNothing++ else spoken = said }
    val partial by speech.partial.collectAsState()
    val listening by speech.listening.collectAsState()
    val level by speech.level.collectAsState()

    DisposableEffect(Unit) {
        c.newsPlayer.pause()
        onDispose { recorder.close(); speech.cancel(); c.tts.stop() }
    }

    fun resetTry() { spoken = null; peek = false; hint = false; fails = 0 }
    fun nextSentence() {
        resetTry()
        if (idx < queue.lastIndex) { idx++; stage = 0 } else done = true
    }
    fun passStage() {
        spoken = null; fails = 0
        if (stage < 2) stage++ else {
            val gain = 15; sessionXp += gain; c.settings.addXp(gain)
            stage = 3
        }
    }
    fun listenNow() {
        c.tts.stop(); recorder.stopPlaying(); spoken = null
        val r = rateFor(stage)
        speech.start("en-US", null, if (overlap) speakMs(en, r) else 0)
        // 겹쳐 말하기: 듣기 시작과 동시에 원어민 음성을 틀어 함께 말한다
        if (overlap && !s.silentMode) scope.launch { delay(350); c.tts.speakAndWait(en, r) }
    }

    // 단계마다 들려주고, 자동 진행이면 마이크까지
    LaunchedEffect(idx, stage, run, queue, done) {
        if (done) return@LaunchedEffect
        speech.cancel()
        val r = rateFor(stage)
        when (stage) {
            0 -> {
                if (!s.silentMode) repeat(listenTimes) { c.tts.speakAndWait(en, r); delay(450) }
                if (auto) stage = 1
            }
            1, 2 -> when {
                auto && overlap -> listenNow()
                auto -> { if (!s.silentMode) c.tts.speakAndWait(en, r); delay(150); listenNow() }
                !overlap && !s.silentMode -> c.tts.speakAndWait(en, r)
            }
            else -> if (auto) { delay(1600); nextSentence() }
        }
    }
    // 말한 결과 채점
    LaunchedEffect(spoken) {
        val said = spoken ?: return@LaunchedEffect
        if (stage !in 1..2) return@LaunchedEffect
        val score = SpeechScore.score(en, said)
        c.repo.recordActivity(sentences = 1)
        SpeechScore.wordHits(en, said).filter { !it.second }.flatMap { Levels.contentWords(it.first) }
            .forEach { w -> weak[w] = (weak[w] ?: 0) + 1 }
        val key = idx to stage
        scores[key] = maxOf(scores[key] ?: 0, score)
        if (score >= PASS) {
            fb.correct(); combo++
            val gain = Xp.forCorrect(5, combo); sessionXp += gain; c.settings.addXp(gain)
            delay(1300); passStage()
        } else {
            fb.wrong(); combo = 0; fails++
            if (auto) { delay(2200); if (fails >= 2) passStage() else run++ }
        }
    }
    // 아무 말도 못 알아들었을 때 (자동 진행이면 한 번 더)
    LaunchedEffect(heardNothing) {
        if (heardNothing == 0 || !auto || stage !in 1..2) return@LaunchedEffect
        delay(1200); fails++
        if (fails >= 2) passStage() else run++
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) { speech.cancel(); c.tts.stop(); if (!recorder.start(en)) Toast.makeText(context, "녹음을 시작할 수 없어요.", Toast.LENGTH_SHORT).show() }
        else Toast.makeText(context, "녹음하려면 마이크 권한이 필요해요.", Toast.LENGTH_SHORT).show()
    }
    fun startRecording() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO); return
        }
        speech.cancel(); c.tts.stop()
        if (!recorder.start(en)) Toast.makeText(context, "녹음을 시작할 수 없어요.", Toast.LENGTH_SHORT).show()
    }
    // 녹음은 최대 문장 길이의 두 배 (넉넉히)
    LaunchedEffect(recording) {
        if (recording) { delay((speakMs(en, 0.8f) * 2).coerceAtMost(20_000)); recorder.stop() }
    }

    Screen("쉐도잉 트레이너", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (done) {
                ShadowSummary(queue, scores, weak, sessionXp,
                    onWeakOnly = { weakList ->
                        queue = weakList; idx = 0; stage = 0; scores.clear(); done = false; resetTry()
                    },
                    onRestart = { idx = 0; stage = 0; scores.clear(); done = false; resetTry() },
                    onExit = nav::back)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("문장 ${idx + 1}/${queue.size}" + if (PracticeQueue.title.isNotBlank()) " · ${PracticeQueue.title}" else "",
                    style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { (idx + stage.coerceAtMost(3) / 3f) / queue.size }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            // 단계 표시
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                STAGES.forEachIndexed { i, label ->
                    FilterChip(selected = stage == i, onClick = { if (i <= stage || stage == 3) { stage = i; resetTry() } },
                        label = { Text(if (i < stage) "✓ ${label.drop(2)}" else label, fontSize = 12.sp, maxLines = 1) },
                        modifier = Modifier.weight(1f))
                }
            }
            Text("속도 ${"%.2f".format(rateFor(stage.coerceAtMost(2))).trimEnd('0').trimEnd('.')}배" +
                (if (ramp) " · 점점 빠르게" else "") + (if (overlap) " · 겹쳐 말하기" else "") + (if (auto) " · 자동 진행" else ""),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)

            // 문장 카드
            Card(Modifier.fillMaxWidth().padding(vertical = 10.dp), elevation = CardDefaults.cardElevation(3.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val hidden = stage == 2 && !peek && spoken == null
                    when {
                        hidden && hint -> Text(Dictation.hint(en), fontSize = 22.sp, textAlign = TextAlign.Center)
                        hidden -> Text("🙈 안 보고 따라 말해 보세요", fontSize = 20.sp, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> Text(en, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                    if (showKo && ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                    if (stage == 2 && spoken == null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        TextButton(onClick = { hint = !hint }) { Text(if (hint) "힌트 숨기기" else "💡 첫 글자 힌트") }
                        TextButton(onClick = { peek = !peek }) { Text(if (peek) "다시 가리기" else "👀 잠깐 보기") }
                    }
                }
            }

            // 실시간 자막
            if (listening) {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(12.dp)) {
                        Text("🎙️ 듣고 있어요… 말해 보세요", fontWeight = FontWeight.Bold)
                        LinearProgressIndicator(progress = { level }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                        Text(partial.ifBlank { "…" }, style = MaterialTheme.typography.bodyLarge)
                        TextButton(onClick = speech::stop) { Text("■ 다 말했어요") }
                    }
                }
            }
            if (heardNothing > 0 && spoken == null && !listening && stage in 1..2)
                Text("잘 안 들렸어요. 조금 더 크게, 마이크 가까이에서 말해 보세요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            spoken?.let { if (stage in 1..2) SpokenResult(en, it) }

            when (stage) {
                0 -> {
                    Text("먼저 잘 들어 보세요. 소리·끊어 읽기·강세를 따라 할 준비!", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                        FilledTonalButton(onClick = { c.tts.speak(en, rateFor(0)) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null); Spacer(Modifier.width(4.dp)); Text("다시 듣기") }
                        FilledTonalButton(onClick = { c.tts.speak(en, 0.65f) }) { Text("🐢 천천히") }
                    }
                    Button(onClick = { c.tts.stop(); passStage() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text("다음: 보면서 따라 말하기 ›", fontSize = 17.sp)
                    }
                }
                1, 2 -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        FilledTonalButton(onClick = { c.tts.speak(en, rateFor(stage)) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null); Spacer(Modifier.width(4.dp)); Text("듣기") }
                        FilledTonalButton(onClick = { c.tts.speak(en, 0.65f) }) { Text("🐢 천천히") }
                    }
                    Button(
                        onClick = { if (listening) speech.stop() else listenNow() },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 60.dp),
                    ) {
                        Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp))
                        Text(when { listening -> "■ 그만 듣기"; overlap -> "🎧 소리와 같이 말하기"; stage == 1 -> "보면서 따라 말하기"; else -> "안 보고 따라 말하기" }, fontSize = 18.sp)
                    }
                    // 마이크가 안 되거나 시끄러운 곳: 스스로 채점
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { scores[idx to stage] = scores[idx to stage] ?: -1; fb.correct(); combo++; passStage() }) { Text("😀 잘 따라 했어요") }
                        OutlinedButton(onClick = { resetTry(); run++ }) { Text("🔁 한 번 더") }
                    }
                    TextButton(onClick = { combo = 0; passStage() }) { Text("이 단계 건너뛰기 ›") }
                }
                else -> {
                    val sc = scores[idx to 2] ?: scores[idx to 1]
                    Celebrate("🎉", "이 문장 완료!", when { sc == null -> en; sc < 0 -> "스스로 확인 ✓"; else -> "안 보고 말하기 ${sc}점" }, key = idx)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { stage = 0; resetTry() }) { Text("이 문장 다시") }
                        Button(onClick = ::nextSentence) { Text(if (idx < queue.lastIndex) "다음 문장 ›" else "결과 보기") }
                    }
                }
            }

            // 내 목소리 녹음 비교
            if (stage >= 1) {
                SectionTitle("🎙️ 내 목소리와 비교")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (recording) Button(onClick = recorder::stop, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) { Text("⏹ 녹음 끝") }
                    else OutlinedButton(onClick = ::startRecording) { Text("⏺ 녹음하기") }
                    OutlinedButton(enabled = !recording && recorder.hasRecording(en), onClick = {
                        speech.cancel()
                        c.tts.speak(en, rateFor(stage.coerceAtMost(2))) { scope.launch { delay(300); recorder.play() } }
                    }) { Text("▶ 원어민 → 나") }
                }
                Text("녹음한 내 목소리를 원어민 음성 바로 뒤에 들려줘요. 억양과 끊어 읽기를 비교해 보세요.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // 연습 방법
            TextButton(onClick = { showOptions = !showOptions }, modifier = Modifier.padding(top = 8.dp)) {
                Text(if (showOptions) "⚙️ 연습 방법 접기" else "⚙️ 연습 방법 바꾸기 (속도·자동·겹쳐 말하기)")
            }
            if (showOptions) Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(Modifier.padding(12.dp)) {
                    Text("속도", fontWeight = FontWeight.SemiBold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RATES.forEach { r -> FilterChip(!ramp && rate == r, { rate = r; ramp = false }, { Text("${r}배") }) }
                    }
                    OptionSwitch("📈 점점 빠르게", "① 0.8배 → ② 0.95배 → ③ 1.1배", ramp) { ramp = it }
                    OptionSwitch("🙌 손 안 대고 자동 진행", "듣기 → 마이크가 저절로 켜지고, 통과하면 다음으로", auto) { auto = it; if (it) run++ }
                    OptionSwitch("🎧 겹쳐 말하기", "원어민 소리와 동시에 따라 말해요. 이어폰을 끼면 더 정확해요", overlap) { overlap = it }
                    OptionSwitch("한국어 뜻 보기", "", showKo) { showKo = it }
                    Text("① 듣기 횟수", fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(1, 2, 3).forEach { n -> FilterChip(listenTimes == n, { listenTimes = n }, { Text("${n}번") }) }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun OptionSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title)
            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShadowSummary(
    queue: List<Pair<String, String>>,
    scores: Map<Pair<Int, Int>, Int>,
    weak: Map<String, Int>,
    xp: Int,
    onWeakOnly: (List<Pair<String, String>>) -> Unit,
    onRestart: () -> Unit,
    onExit: () -> Unit,
) {
    val c = LocalContainer.current
    val final = queue.indices.associateWith { i -> scores[i to 2] ?: scores[i to 1] }
    val graded = final.values.filterNotNull().filter { it >= 0 }
    val avg = if (graded.isEmpty()) null else graded.average().toInt()
    val weakSentences = queue.filterIndexed { i, _ -> final[i]?.let { it in 0 until PASS } == true }
    Celebrate("🏅", "쉐도잉 완료!", "${queue.size}문장 · +$xp XP" + (avg?.let { " · 평균 ${it}점" } ?: ""))
    if (weak.isNotEmpty()) {
        SectionTitle("자주 놓친 단어 (눌러서 듣기)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            weak.entries.sortedByDescending { it.value }.take(12).forEach { (w, n) ->
                AssistChip(onClick = { c.tts.speak(w, 0.8f) }, label = { Text(if (n > 1) "$w ×$n" else w) })
            }
        }
    }
    SectionTitle("문장별 점수")
    queue.forEachIndexed { i, (en, _) ->
        val sc = final[i]
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(en, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2)
            Text(when { sc == null -> "–"; sc < 0 -> "✓"; else -> "${sc}점" }, fontWeight = FontWeight.Bold,
                color = if (sc != null && sc >= 0) scoreColor(sc) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    if (weakSentences.isNotEmpty()) Button(onClick = { onWeakOnly(weakSentences) }, modifier = Modifier.fillMaxWidth()) {
        Text("약한 문장만 다시 (${weakSentences.size})")
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
        OutlinedButton(onClick = onRestart) { Text("처음부터 다시") }
        Button(onClick = onExit) { Text("끝내기") }
    }
}
