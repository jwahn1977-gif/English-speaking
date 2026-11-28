package com.jwahn.englishspeaking.ui.practice

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwahn.englishspeaking.Notifications
import com.jwahn.englishspeaking.data.db.FieldContent
import com.jwahn.englishspeaking.data.db.LongSentences
import com.jwahn.englishspeaking.domain.Dictation
import com.jwahn.englishspeaking.domain.ListenQuiz
import com.jwahn.englishspeaking.domain.Xp
import com.jwahn.englishspeaking.news.NewsPlayer
import com.jwahn.englishspeaking.speech.VoiceMix
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.Celebrate
import com.jwahn.englishspeaking.ui.common.ComboBar
import com.jwahn.englishspeaking.ui.common.EmptyState
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.Screen
import com.jwahn.englishspeaking.ui.common.SpeakIcon
import com.jwahn.englishspeaking.ui.common.rememberFeedback
import com.jwahn.englishspeaking.ui.common.scoreColor
import com.jwahn.englishspeaking.ui.theme.Green
import com.jwahn.englishspeaking.ui.theme.Red
import kotlinx.coroutines.delay

private val Orange = Color(0xFFE08A00)

@Composable
fun ListeningScreen(nav: Nav, mode: String, startIndex: Int) {
    when (mode) {
        "continuous" -> ContinuousListenScreen(nav, startIndex)
        "dictation" -> DictationScreen(nav, startIndex)
        "meaning" -> MeaningQuizScreen(nav, startIndex)
        else -> BlankQuizScreen(nav, startIndex)
    }
}

/** 억양 섞기를 켰을 때 이 문장을 읽는 목소리 */
private fun mixLabel(i: Int): String {
    val v = VoiceMix.at(i)
    return "${v.accent!!.flag} ${v.accent.label} · ${v.gender!!.emoji} ${v.gender.label}"
}

// ------------------------------------------------------------------ 연속 듣기

@Composable
private fun ContinuousListenScreen(nav: Nav, startIndex: Int) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val player = c.newsPlayer
    val items = remember { PracticeQueue.items }
    LaunchedEffect(Unit) {
        // startIndex < 0: '지금 듣는 중' 바에서 들어온 경우 (그대로 이어 보기)
        if (startIndex >= 0 && items.isNotEmpty()) {
            PracticeQueue.listening = items
            player.load(NewsPlayer.PRACTICE_ID, "연속 듣기 · " + PracticeQueue.title.ifBlank { "연습 문장" }, items.map { it.first }, startIndex, s.ttsRate)
            player.seek(startIndex)
        }
    }
    val ps by player.state.collectAsState()
    Screen("연속 듣기", onBack = nav::back) { mod ->
        if (ps.lessonId != NewsPlayer.PRACTICE_ID || ps.sentences.isEmpty()) {
            EmptyState("👂", "듣는 목록이 없어요", "연습 탭 → 연속 듣기에서 목록을 골라 주세요.", mod); return@Screen
        }
        val ko = remember(ps.sentences) { PracticeQueue.listening.toMap() }
        var showEn by rememberSaveable { mutableStateOf(true) }
        var showKo by rememberSaveable { mutableStateOf(s.showKorean) }
        val listState = rememberLazyListState()
        val context = LocalContext.current
        val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { player.play() }
        fun startPlaying() {
            if (Notifications.needsPermission(context)) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else player.play()
        }
        LaunchedEffect(ps.index) { runCatching { listState.animateScrollToItem(ps.index + 1) } }
        Column(mod) {
            LazyColumn(Modifier.weight(1f).padding(horizontal = 12.dp), state = listState) {
                item {
                    Column(Modifier.padding(vertical = 8.dp)) {
                        Text(ps.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("화면을 꺼도 계속 들려요. 알림에서 멈추거나 넘길 수 있어요.", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                itemsIndexed(ps.sentences) { i, en ->
                    val current = i == ps.index
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            .background(if (current) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = "이 문장부터 듣기") { player.seek(i, autoplay = true) }
                            .padding(10.dp),
                    ) {
                        Row {
                            Text("${i + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(end = 8.dp, top = 2.dp))
                            Column(Modifier.weight(1f)) {
                                Text(if (showEn || current && !ps.playing) en else "🎧 · · ·", style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal)
                                val k = ko[en].orEmpty()
                                if (showKo && k.isNotBlank()) Text(k, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (current && ps.mixAccents) Text(mixLabel(i), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
                item { Spacer(Modifier.height(12.dp)) }
            }
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp)) {
                    LinearProgressIndicator(progress = { (ps.index + 1) / ps.sentences.size.toFloat() }, modifier = Modifier.fillMaxWidth())
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = player::prev) { Icon(Icons.Default.SkipPrevious, "이전 문장") }
                        FilledIconButton(onClick = { if (ps.playing) player.pause() else startPlaying() }, modifier = Modifier.size(56.dp)) {
                            Icon(if (ps.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (ps.playing) "일시정지" else "재생", Modifier.size(32.dp))
                        }
                        IconButton(onClick = player::next) { Icon(Icons.Default.SkipNext, "다음 문장") }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0.7f, 0.85f, 1.0f, 1.2f).forEach { r -> FilterChip(ps.rate == r, { player.setRate(r) }, { Text("${r}x") }) }
                        listOf(1, 2, 3).forEach { n -> FilterChip(ps.repeat == n, { player.setRepeat(n) }, { Text("${n}회 반복") }) }
                        FilterChip(ps.speakPause, { player.setSpeakPause(!ps.speakPause) }, { Text("🗣️ 따라 말할 틈") })
                        FilterChip(ps.mixAccents, { player.setMixAccents(!ps.mixAccents) }, { Text("🌏 억양 섞기") })
                        FilterChip(showEn, { showEn = !showEn }, { Text("영어 자막") })
                        FilterChip(showKo, { showKo = !showKo }, { Text("한국어") })
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 공통: 듣기 버튼 · 결과

/** 듣기 문제에서 문장을 읽어 주는 버튼 줄 (억양 섞기 포함) */
@Composable
private fun ListenButtons(en: String, index: Int, mix: Boolean, onMix: (Boolean) -> Unit, plays: Int, onPlay: (Float?) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = { onPlay(null) }, modifier = Modifier.heightIn(min = 52.dp)) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, null); Spacer(Modifier.width(4.dp)); Text(if (plays > 0) "다시 듣기" else "듣기")
        }
        FilledTonalButton(onClick = { onPlay(0.65f) }) { Text("🐢 천천히") }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
        FilterChip(mix, { onMix(!mix) }, { Text("🌏 억양 섞기") })
        if (mix) Text("  " + mixLabel(index), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        if (plays > 1) Text("  ${plays}번 들음", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (en.isBlank()) Spacer(Modifier.height(1.dp))
}

@Composable
private fun QuizDone(emoji: String, title: String, sub: String, onRestart: () -> Unit, onExit: () -> Unit) {
    Celebrate(emoji, title, sub)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onRestart) { Text("처음부터 다시") }
        Button(onClick = onExit) { Text("끝내기") }
    }
}

// ------------------------------------------------------------------ 받아쓰기

@Composable
private fun DictationScreen(nav: Nav, startIndex: Int) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val items = remember { PracticeQueue.items }
    if (items.isEmpty()) { Screen("받아쓰기", onBack = nav::back) { EmptyState("✍️", "문장이 없어요", "목록에서 문장을 골라 주세요.", it) }; return }
    var idx by rememberSaveable { mutableIntStateOf(startIndex.coerceIn(0, items.lastIndex)) }
    var typed by rememberSaveable(idx) { mutableStateOf("") }
    var result by remember(idx) { mutableStateOf<Dictation.Result?>(null) }
    var hint by remember(idx) { mutableStateOf(false) }
    var plays by remember(idx) { mutableIntStateOf(0) }
    var mix by rememberSaveable { mutableStateOf(false) }
    var combo by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    val scores = remember { mutableStateListOf<Int>() }
    var done by remember { mutableStateOf(false) }
    val fb = rememberFeedback()
    val (en, ko) = items[idx]
    fun play(rate: Float? = null) { plays++; c.tts.speak(en, rate ?: s.ttsRate, voice = if (mix) VoiceMix.at(idx) else null) }
    DisposableEffect(Unit) { c.newsPlayer.pause(); onDispose { c.tts.stop() } }
    LaunchedEffect(idx, done) { if (!done && !s.silentMode) { delay(400); play() } }

    fun check() {
        val r = Dictation.check(en, typed)
        result = r; scores += r.score
        if (r.score >= 90) { fb.correct(); combo++; val g = Xp.forCorrect(10, combo); sessionXp += g; c.settings.addXp(g) }
        else { fb.wrong(); combo = 0 }
    }
    LaunchedEffect(result) { if (result != null) c.repo.recordActivity(listened = 1) }

    Screen("받아쓰기", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (done) {
                val avg = if (scores.isEmpty()) 0 else scores.average().toInt()
                QuizDone(if (avg >= 90) "🏆" else "📝", "받아쓰기 끝! 평균 ${avg}점", "${scores.size}문장 · +$sessionXp XP",
                    onRestart = { idx = 0; scores.clear(); done = false }, onExit = nav::back)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}/${items.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { idx / items.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            Text("✍️ 듣고 들리는 대로 써 보세요", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("단어 ${en.split(" ").size}개 · 대소문자와 쉼표는 신경 쓰지 않아도 돼요", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            ListenButtons(en, idx, mix, { mix = it }, plays, ::play)
            val r = result
            if (r == null) {
                TextButton(onClick = { hint = !hint }) { Text(if (hint) "힌트 숨기기" else "💡 첫 글자 힌트") }
                if (hint) Text(Dictation.hint(en), fontSize = 18.sp, textAlign = TextAlign.Center)
                OutlinedTextField(
                    typed, { typed = it }, label = { Text("들은 문장") }, minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { typed = ""; check() }) { Text("모르겠어요 (정답 보기)") }
                    Button(enabled = typed.isNotBlank(), onClick = ::check) { Text("확인") }
                }
            } else {
                Text("${r.score}점", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = scoreColor(r.score), modifier = Modifier.padding(top = 8.dp))
                Text("맞힌 단어 ${r.correct}/${r.total}", style = MaterialTheme.typography.labelMedium)
                Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(Modifier.padding(14.dp)) {
                        Text("내가 쓴 것", style = MaterialTheme.typography.labelSmall)
                        Text(dictationText(r), fontSize = 19.sp)
                        Text("🟢 맞음 · 🟠 철자 조금 틀림 · 🔴 틀림 → 정답 · [빠뜨린 단어] · 회색 줄 = 필요 없는 단어",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(en, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                            if (ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodySmall)
                        }
                        SpeakIcon(en)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
                    OutlinedButton(onClick = { result = null; scores.removeAt(scores.lastIndex); typed = "" }) { Text("다시 쓰기") }
                    Button(onClick = { if (idx < items.lastIndex) idx++ else done = true }) { Text(if (idx < items.lastIndex) "다음 ›" else "결과 보기") }
                }
            }
        }
    }
}

/** 받아쓰기 결과를 색으로 */
private fun dictationText(r: Dictation.Result) = buildAnnotatedString {
    r.tokens.forEachIndexed { i, t ->
        if (i > 0) append(" ")
        when (t.mark) {
            Dictation.Mark.OK -> withStyle(SpanStyle(color = Green, fontWeight = FontWeight.SemiBold)) { append(t.shown) }
            Dictation.Mark.CLOSE -> {
                withStyle(SpanStyle(color = Orange)) { append(t.shown) }
                withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold)) { append("(${t.expected})") }
            }
            Dictation.Mark.WRONG -> {
                withStyle(SpanStyle(color = Red, textDecoration = TextDecoration.LineThrough)) { append(t.shown) }
                withStyle(SpanStyle(color = Green, fontWeight = FontWeight.Bold)) { append(" ${t.expected}") }
            }
            Dictation.Mark.MISSING -> withStyle(SpanStyle(color = Orange, fontWeight = FontWeight.Bold)) { append("[${t.shown}]") }
            Dictation.Mark.EXTRA -> withStyle(SpanStyle(color = Color.Gray, textDecoration = TextDecoration.LineThrough)) { append(t.shown) }
        }
    }
}

// ------------------------------------------------------------------ 듣고 뜻 고르기

@Composable
private fun MeaningQuizScreen(nav: Nav, startIndex: Int) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val items = remember { PracticeQueue.items.filter { it.second.isNotBlank() } }
    if (items.size < 2) { Screen("듣고 뜻 고르기", onBack = nav::back) { EmptyState("🤔", "뜻이 있는 문장이 부족해요", "한국어 뜻이 있는 목록을 골라 주세요.", it) }; return }
    val pool = remember {
        val own = items.map { it.second }
        if (own.size >= 4) own else own + LongSentences.all.map { it.ko } + FieldContent.all.flatMap { f -> f.sentences.map { it.second } }
    }
    var idx by rememberSaveable { mutableIntStateOf(startIndex.coerceIn(0, items.lastIndex)) }
    var picked by remember(idx) { mutableStateOf<Int?>(null) }
    var plays by remember(idx) { mutableIntStateOf(0) }
    var mix by rememberSaveable { mutableStateOf(false) }
    var correct by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val fb = rememberFeedback()
    val (en, ko) = items[idx]
    val choice = remember(idx) { ListenQuiz.meaning(ko, pool) }
    fun play(rate: Float? = null) { plays++; c.tts.speak(en, rate ?: s.ttsRate, voice = if (mix) VoiceMix.at(idx) else null) }
    DisposableEffect(Unit) { c.newsPlayer.pause(); onDispose { c.tts.stop() } }
    LaunchedEffect(idx, done) { if (!done && !s.silentMode) { delay(400); play() } }

    Screen("듣고 뜻 고르기", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (done) {
                QuizDone(if (correct == answered) "🏆" else "🎉", "${answered}문제 중 ${correct}개 정답!", "+$sessionXp XP",
                    onRestart = { idx = 0; correct = 0; answered = 0; done = false }, onExit = nav::back)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}/${items.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { idx / items.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            Text("🤔 잘 듣고 알맞은 뜻을 고르세요", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            ListenButtons(en, idx, mix, { mix = it }, plays, ::play)
            Spacer(Modifier.height(8.dp))
            choice.options.forEachIndexed { i, opt ->
                val p = picked
                val color = when {
                    p == null -> MaterialTheme.colorScheme.surfaceVariant
                    i == choice.answer -> Green.copy(alpha = 0.25f)
                    i == p -> Red.copy(alpha = 0.25f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(enabled = p == null, onClickLabel = "이 뜻 고르기") {
                        picked = i; answered++
                        if (i == choice.answer) { fb.correct(); correct++; combo++; val g = Xp.forCorrect(8, combo); sessionXp += g; c.settings.addXp(g) }
                        else { fb.wrong(); combo = 0 }
                    },
                    colors = CardDefaults.cardColors(containerColor = color),
                ) { Text(opt, Modifier.padding(14.dp), style = MaterialTheme.typography.bodyLarge) }
            }
            picked?.let { p ->
                LaunchedEffect(idx) { c.repo.recordActivity(listened = 1) }
                Text(if (p == choice.answer) "✓ 정답!" else "✗ 아쉬워요", color = if (p == choice.answer) Green else Red,
                    fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(en, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                    SpeakIcon(en)
                }
                Button(onClick = { if (idx < items.lastIndex) idx++ else done = true }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(if (idx < items.lastIndex) "다음 ›" else "결과 보기")
                }
            }
        }
    }
}

// ------------------------------------------------------------------ 빈칸 듣기

@Composable
private fun BlankQuizScreen(nav: Nav, startIndex: Int) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val items = remember { PracticeQueue.items }
    if (items.isEmpty()) { Screen("빈칸 듣기", onBack = nav::back) { EmptyState("🔤", "문장이 없어요", "목록에서 문장을 골라 주세요.", it) }; return }
    val pool = remember { items.map { it.first } + LongSentences.all.map { it.en } }
    var idx by rememberSaveable { mutableIntStateOf(startIndex.coerceIn(0, items.lastIndex)) }
    var picked by remember(idx) { mutableStateOf<String?>(null) }
    var plays by remember(idx) { mutableIntStateOf(0) }
    var mix by rememberSaveable { mutableStateOf(false) }
    var correct by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var combo by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val fb = rememberFeedback()
    val (en, ko) = items[idx]
    val blank = remember(idx) { ListenQuiz.blank(en, pool) }
    fun play(rate: Float? = null) { plays++; c.tts.speak(en, rate ?: s.ttsRate, voice = if (mix) VoiceMix.at(idx) else null) }
    DisposableEffect(Unit) { c.newsPlayer.pause(); onDispose { c.tts.stop() } }
    LaunchedEffect(idx, done) { if (!done && !s.silentMode) { delay(400); play() } }
    fun next() { if (idx < items.lastIndex) idx++ else done = true }

    Screen("빈칸 듣기", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (done) {
                QuizDone(if (correct == answered) "🏆" else "🎉", "${answered}문제 중 ${correct}개 정답!", "+$sessionXp XP",
                    onRestart = { idx = 0; correct = 0; answered = 0; done = false }, onExit = nav::back)
                return@Column
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}/${items.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { idx / items.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            Text("🔤 듣고 빈칸에 들어갈 단어를 고르세요", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            ListenButtons(en, idx, mix, { mix = it }, plays, ::play)
            if (blank == null) {
                Text(en, fontSize = 20.sp, modifier = Modifier.padding(16.dp))
                Button(onClick = ::next) { Text("다음 ›") }
                return@Column
            }
            val p = picked
            Card(Modifier.fillMaxWidth().padding(vertical = 10.dp), elevation = CardDefaults.cardElevation(3.dp)) {
                Text(
                    buildAnnotatedString {
                        append(blank.before)
                        if (blank.before.isNotEmpty()) append(" ")
                        withStyle(SpanStyle(color = when { p == null -> MaterialTheme.colorScheme.primary; p == blank.answer -> Green; else -> Red },
                            fontWeight = FontWeight.Bold, textDecoration = if (p == null) null else TextDecoration.Underline)) {
                            append(if (p == null) "_____" else blank.answer)
                        }
                        if (blank.after.firstOrNull()?.isLetterOrDigit() == true) append(" ")
                        append(blank.after)
                    },
                    fontSize = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(18.dp),
                )
            }
            blank.options.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    row.forEach { opt ->
                        val colors = when {
                            p == null -> ButtonDefaults.outlinedButtonColors()
                            opt == blank.answer -> ButtonDefaults.outlinedButtonColors(containerColor = Green.copy(alpha = 0.25f))
                            opt == p -> ButtonDefaults.outlinedButtonColors(containerColor = Red.copy(alpha = 0.25f))
                            else -> ButtonDefaults.outlinedButtonColors()
                        }
                        OutlinedButton(
                            onClick = {
                                if (p != null) return@OutlinedButton
                                picked = opt; answered++
                                if (opt == blank.answer) { fb.correct(); correct++; combo++; val g = Xp.forCorrect(8, combo); sessionXp += g; c.settings.addXp(g) }
                                else { fb.wrong(); combo = 0 }
                            },
                            colors = colors, modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                        ) { Text(opt, fontSize = 17.sp) }
                    }
                }
            }
            if (p != null) {
                LaunchedEffect(idx) { c.repo.recordActivity(listened = 1) }
                Text(if (p == blank.answer) "✓ 정답!" else "✗ 정답은 '${blank.answer}'", color = if (p == blank.answer) Green else Red,
                    fontWeight = FontWeight.Bold, fontSize = 20.sp, modifier = Modifier.padding(top = 8.dp))
                if (ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = ::next, modifier = Modifier.padding(top = 8.dp)) { Text(if (idx < items.lastIndex) "다음 ›" else "결과 보기") }
            }
        }
    }
}
