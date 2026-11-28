package com.jwahn.englishspeaking.ui.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Mic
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwahn.englishspeaking.data.db.LongSentences
import com.jwahn.englishspeaking.data.llm.Prompts
import com.jwahn.englishspeaking.domain.BuildUp
import com.jwahn.englishspeaking.domain.Scramble
import com.jwahn.englishspeaking.domain.Sentences
import com.jwahn.englishspeaking.domain.SpeechScore
import com.jwahn.englishspeaking.domain.Srs
import com.jwahn.englishspeaking.domain.Xp
import com.jwahn.englishspeaking.domain.JsonText
import com.jwahn.englishspeaking.domain.objs
import com.jwahn.englishspeaking.domain.str
import com.jwahn.englishspeaking.speech.rememberSpeechInput
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.Celebrate
import com.jwahn.englishspeaking.ui.common.ComboBar
import com.jwahn.englishspeaking.ui.common.EmptyState
import com.jwahn.englishspeaking.ui.common.ErrorCard
import com.jwahn.englishspeaking.ui.common.Loading
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.PatternText
import com.jwahn.englishspeaking.ui.common.Screen
import com.jwahn.englishspeaking.ui.common.SectionTitle
import com.jwahn.englishspeaking.ui.common.rememberFeedback
import com.jwahn.englishspeaking.ui.theme.Green
import com.jwahn.englishspeaking.ui.theme.Red
import com.jwahn.englishspeaking.ui.vocab.SpokenResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** 연습 화면끼리 넘겨주는 문장 목록 (영어, 한국어) */
object PracticeQueue {
    var items: List<Pair<String, String>> = emptyList()
}

private const val PASS = 70

// ------------------------------------------------------------------ 연습 탭

@Composable
fun PracticeHubScreen(nav: Nav) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val todayXp by c.settings.todayXp.collectAsState()
    Screen("연습") { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("⭐", fontSize = 32.sp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text("오늘 +$todayXp XP", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text("누적 ${s.xpTotal} XP · 연습 레벨 ${Xp.level(s.xpTotal)}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(progress = { Xp.progressInLevel(s.xpTotal) }, modifier = Modifier.fillMaxWidth())
                }
            }
            SectionTitle("말하기 연습")
            HubCard("🧱", "긴 문장 쌓기", "긴 문장을 끝에서부터 조금씩 늘려 가며 따라 말해요. 어려운 문장도 술술!") { nav.longList() }
            HubCard("🎧", "자동 쉐도잉", "듣고 → 바로 따라 말하기가 자동으로 이어져요. 손을 안 대도 돼요.") { nav.longList(auto = true) }
            HubCard("⚡", "패턴 드릴", "한국어를 보고 패턴으로 빠르게 영어 문장 만들기. 연속 정답 콤보에 도전!") { nav.drill() }
            SectionTitle("말하지 않고 연습")
            HubCard("🧩", "문장 블록 맞추기", "단어 블록을 눌러 순서대로 문장을 완성해요. 지하철에서도 OK") { nav.scramble() }
            SectionTitle("모음")
            HubCard("📒", "패턴 모음", "저장한 패턴 보기 · AI로 패턴 만들기") { nav.patternLibrary() }
            HubCard("🔁", "패턴 말하기 복습", "잊을 때쯤 다시 나오는 패턴 복습") { nav.patternReview() }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun HubCard(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable(onClickLabel = "$title 시작", onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 32.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", fontSize = 24.sp)
        }
    }
}

// ------------------------------------------------------------------ 긴 문장 목록

@Composable
fun LongListScreen(nav: Nav, auto: Boolean) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableIntStateOf(if (s.isBeginner) 0 else 1) }
    var aiTopic by rememberSaveable { mutableStateOf("") }
    var aiItems by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val newsItems by produceState<List<Pair<String, String>>>(emptyList()) {
        // 들었던 뉴스에서 12단어 이상 문장
        val lessons = c.db.news().recentLessonsOnce()
        value = lessons.flatMap { l ->
            JsonText.parseObject(l.json)?.objs("sentences").orEmpty().map { it.str("en") to it.str("ko") }
        }.filter { it.first.split(" ").size >= 12 }.distinctBy { it.first }.take(40)
    }
    val tabs = listOf("쉬움", "보통", "어려움", "뉴스", "AI로 만들기")
    val list: List<Pair<String, String>> = when (tab) {
        0, 1, 2 -> LongSentences.all.filter { it.level == tab + 1 }.map { it.en to it.ko }
        3 -> newsItems
        else -> aiItems
    }

    Screen(if (auto) "자동 쉐도잉" else "긴 문장 쌓기", onBack = nav::back) { mod ->
        LazyColumn(mod.padding(horizontal = 16.dp)) {
            item {
                Text(
                    if (auto) "문장을 고르면 듣기 → 따라 말하기가 자동으로 이어져요. 끝부분부터 조금씩 늘려 가요."
                    else "문장을 고르면 끝부분부터 조금씩 늘려 가며 따라 말해요. 70점 이상이면 다음 단계로!",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEachIndexed { i, t -> FilterChip(tab == i, { tab = i }, { Text(t) }) }
                }
                if (tab == 3 && list.isEmpty()) Text("뉴스 듣기에서 기사를 들으면 긴 문장이 여기에 모여요.", Modifier.padding(8.dp))
                if (tab == 4) {
                    OutlinedTextField(aiTopic, { aiTopic = it }, label = { Text("주제 (예: 회의, 여행, 아이 학교)") }, modifier = Modifier.fillMaxWidth())
                    Button(
                        enabled = aiTopic.isNotBlank() && !loading && s.anyConnected,
                        onClick = {
                            loading = true; error = null
                            scope.launch {
                                runCatching {
                                    c.llm.quickJson(Prompts.longSentences(aiTopic, s.levelPromptShort()), 2500)
                                }.onSuccess { o -> aiItems = o.objs("sentences").map { it.str("en") to it.str("ko") }.filter { it.first.isNotBlank() } }
                                    .onFailure { error = it.message }
                                loading = false
                            }
                        },
                        modifier = Modifier.padding(vertical = 8.dp),
                    ) { Text("긴 문장 5개 만들기") }
                    if (!s.anyConnected) Text("AI 연결(설정 → Gemini 무료 키)이 필요해요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    if (loading) Loading()
                    error?.let { ErrorCard(it, onSettings = nav::settings) }
                }
            }
            itemsIndexed(list) { i, (en, ko) ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClickLabel = "이 문장 연습") {
                    PracticeQueue.items = list
                    nav.longPractice(i, auto)
                }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(en, fontWeight = FontWeight.SemiBold)
                        if (ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${en.split(" ").size}단어 · ${BuildUp.steps(en).size}단계", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

private fun com.jwahn.englishspeaking.data.settings.AppSettings.levelPromptShort() = when (learner) {
    com.jwahn.englishspeaking.data.settings.Learner.KIDS -> "child, very easy"
    com.jwahn.englishspeaking.data.settings.Learner.STARTER, com.jwahn.englishspeaking.data.settings.Learner.BASIC -> "beginner (A2)"
    com.jwahn.englishspeaking.data.settings.Learner.INTERMEDIATE -> "intermediate (B1-B2)"
    com.jwahn.englishspeaking.data.settings.Learner.ADVANCED -> "advanced (C1)"
}

// ------------------------------------------------------------------ 긴 문장 쌓기 / 자동 쉐도잉

@Composable
fun LongPracticeScreen(nav: Nav, startIndex: Int, autoStart: Boolean) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val items = remember { PracticeQueue.items }
    if (items.isEmpty()) { Screen("긴 문장 쌓기", onBack = nav::back) { EmptyState("🧱", "문장이 없어요", "목록에서 문장을 골라 주세요.", it) }; return }
    var idx by rememberSaveable { mutableIntStateOf(startIndex.coerceIn(0, items.lastIndex)) }
    var step by rememberSaveable(idx) { mutableIntStateOf(0) }
    var auto by rememberSaveable { mutableStateOf(autoStart) }
    var spoken by remember { mutableStateOf<String?>(null) }
    var finished by remember(idx) { mutableStateOf(false) }
    var combo by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    val fb = rememberFeedback()
    val (en, ko) = items[idx]
    val steps = remember(en) { BuildUp.steps(en) }
    val target = steps[step.coerceAtMost(steps.lastIndex)]
    val speech = rememberSpeechInput { spoken = it }

    fun advance() {
        spoken = null
        if (step < steps.lastIndex) step++ else {
            finished = true
            val gain = 20
            sessionXp += gain; c.settings.addXp(gain)
        }
    }

    // 단계마다: 들려주고, 자동 쉐도잉이면 바로 마이크
    LaunchedEffect(idx, step, finished) {
        if (finished) return@LaunchedEffect
        spoken = null
        if (!s.silentMode) c.tts.speakAndWait(target, s.ttsRate)
        if (auto) speech("en-US", target)
    }
    // 말한 결과 채점
    LaunchedEffect(spoken) {
        val said = spoken ?: return@LaunchedEffect
        val score = SpeechScore.score(target, said)
        c.repo.recordActivity(sentences = 1)
        if (score >= PASS) {
            fb.correct(); combo++
            val gain = Xp.forCorrect(5, combo); sessionXp += gain; c.settings.addXp(gain)
            delay(1100); advance()
        } else { fb.wrong(); combo = 0 }
    }

    Screen(if (auto) "자동 쉐도잉" else "긴 문장 쌓기", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("문장 ${idx + 1}/${items.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { if (finished) 1f else step / steps.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            if (ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            if (finished) {
                Celebrate("🎉", "완벽해요! 긴 문장 완성", en, key = idx)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { step = 0; finished = false }) { Text("다시 하기") }
                    Button(onClick = { if (idx < items.lastIndex) idx++ else nav.back() }) { Text(if (idx < items.lastIndex) "다음 문장 ›" else "끝내기") }
                }
                return@Column
            }
            Text("단계 ${step + 1} / ${steps.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            // 새로 붙은 부분을 강조
            val prev = if (step > 0) steps[step - 1] else ""
            val newPart = target.removeSuffix(prev).trimEnd()
            Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), elevation = CardDefaults.cardElevation(3.dp)) {
                Text(
                    buildAnnotatedString {
                        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)) { append(newPart) }
                        if (prev.isNotBlank()) { append(" "); append(prev) }
                    },
                    fontSize = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(20.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { c.tts.speak(target) }) { Icon(Icons.AutoMirrored.Filled.VolumeUp, null); Spacer(Modifier.width(4.dp)); Text("듣기") }
                FilledTonalButton(onClick = { c.tts.speak(target, 0.7f) }) { Text("🐢 천천히") }
            }
            Button(
                onClick = { c.tts.stop(); spoken = null; speech("en-US", target) },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).heightIn(min = 60.dp),
            ) { Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp)); Text("따라 말하기", fontSize = 18.sp) }
            spoken?.let { SpokenResult(target, it) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("자동 쉐도잉", Modifier.weight(1f))
                Switch(checked = auto, onCheckedChange = { auto = it })
            }
            TextButton(onClick = { combo = 0; advance() }) { Text("다음 단계로 넘어가기 ›") }
        }
    }
}

// ------------------------------------------------------------------ 패턴 드릴

private data class DrillItem(val patternId: Long, val template: String, val meaning: String, val en: String, val ko: String)

@Composable
fun PatternDrillScreen(nav: Nav) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val items by produceState<List<DrillItem>?>(null) {
        val now = System.currentTimeMillis()
        val patterns = c.db.patterns().allOnce().sortedBy { if (it.box == 0 || it.nextDue <= now) 0 else 1 }
        value = patterns.flatMap { p ->
            c.db.patterns().examplesOnce(p.id).filter { it.ko.isNotBlank() }.map { DrillItem(p.id, p.template, p.meaningKo, it.en, it.ko) }
        }.shuffled().distinctBy { it.patternId to it.en }.take(10)
    }
    var idx by remember { mutableIntStateOf(0) }
    var revealed by remember { mutableStateOf(false) }
    var showHint by remember { mutableStateOf(true) }
    var spoken by remember { mutableStateOf<String?>(null) }
    var combo by remember { mutableIntStateOf(0) }
    var bestCombo by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    val fb = rememberFeedback()
    val speech = rememberSpeechInput { spoken = it }

    fun mark(ok: Boolean, item: DrillItem) {
        if (ok) {
            fb.correct(); combo++; correct++; bestCombo = maxOf(bestCombo, combo)
            val gain = Xp.forCorrect(10, combo); sessionXp += gain; c.settings.addXp(gain)
        } else { fb.wrong(); combo = 0 }
        scope.launch {
            c.db.patterns().byId(item.patternId)?.let { p ->
                val r = Srs.answer(p.box, ok); c.db.patterns().update(p.copy(box = r.box, nextDue = r.nextDue))
            }
            c.repo.recordActivity(reviews = 1)
        }
    }

    LaunchedEffect(spoken) {
        val said = spoken ?: return@LaunchedEffect
        val list = items ?: return@LaunchedEffect
        val item = list[idx]
        val ok = SpeechScore.score(item.en, said) >= PASS
        c.repo.recordActivity(sentences = 1)
        revealed = true
        mark(ok, item)
        c.tts.speak(item.en)
    }

    Screen("패턴 드릴", onBack = nav::back) { mod ->
        val list = items ?: return@Screen
        if (list.isEmpty()) { EmptyState("🧩", "연습할 패턴이 없어요", "패턴을 저장하면 드릴로 연습할 수 있어요.", mod); return@Screen }
        if (idx >= list.size) {
            Column(mod.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Celebrate(if (correct == list.size) "🏆" else "🎉", "드릴 완료! ${list.size}문제 중 ${correct}개", "최고 ${bestCombo}연속 · +$sessionXp XP")
                Button(onClick = nav::back) { Text("끝내기") }
            }
            return@Screen
        }
        val item = list[idx]
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}/${list.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { idx / list.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            if (showHint) Card(Modifier.fillMaxWidth().padding(vertical = 6.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(12.dp)) {
                    Text("힌트 패턴", style = MaterialTheme.typography.labelSmall)
                    PatternText(item.template)
                    Text(item.meaning, style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = { showHint = !showHint }) { Text(if (showHint) "힌트 숨기기 (더 어렵게)" else "힌트 보기") }
            Text("이 문장을 영어로 말해 보세요", style = MaterialTheme.typography.labelLarge)
            Text(item.ko, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
            if (!revealed) {
                Button(onClick = { spoken = null; speech("en-US", item.ko) }, modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp)) {
                    Icon(Icons.Default.Mic, null); Spacer(Modifier.width(6.dp)); Text("영어로 말하기", fontSize = 18.sp)
                }
                TextButton(onClick = { revealed = true; c.tts.speak(item.en) }) { Text("정답 보기") }
            } else {
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(item.en, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        com.jwahn.englishspeaking.ui.common.SpeakIcon(item.en)
                    }
                }
                spoken?.let { SpokenResult(item.en, it) }
                if (spoken == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    // 말하지 않고 정답을 본 경우 스스로 채점
                    Button(onClick = { mark(true, item); revealed = false; idx++ },
                        colors = ButtonDefaults.buttonColors(containerColor = Green)) { Text("✓ 맞혔어요") }
                    Button(onClick = { mark(false, item); revealed = false; idx++ },
                        colors = ButtonDefaults.buttonColors(containerColor = Red)) { Text("✗ 틀렸어요") }
                } else Button(onClick = { revealed = false; spoken = null; idx++ }, modifier = Modifier.padding(top = 8.dp)) { Text("다음 ›") }
            }
        }
    }
}

// ------------------------------------------------------------------ 문장 블록 맞추기

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScrambleScreen(nav: Nav) {
    val c = LocalContainer.current
    val items by produceState<List<Pair<String, String>>?>(null) {
        val fromPatterns = c.db.patterns().allExamples().filter { it.ko.isNotBlank() }.map { it.en to it.ko }
        val fromLong = LongSentences.all.filter { it.level == 1 }.map { it.en to it.ko }
        val fromWords = c.db.vocab().allWords().filter { it.exampleEn.isNotBlank() && it.exampleKo.isNotBlank() }.map { it.exampleEn to it.exampleKo }
        value = (fromPatterns + fromLong + fromWords)
            .filter { it.first.split(" ").size in 3..12 }
            .distinctBy { it.first }.shuffled().take(8)
    }
    var idx by remember { mutableIntStateOf(0) }
    var picked by remember(idx) { mutableStateOf<List<Int>>(emptyList()) }
    var result by remember(idx) { mutableStateOf<Boolean?>(null) }
    var combo by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var sessionXp by remember { mutableIntStateOf(0) }
    val fb = rememberFeedback()

    Screen("문장 블록 맞추기", onBack = nav::back) { mod ->
        val list = items ?: return@Screen
        if (list.isEmpty()) { EmptyState("🧩", "문장이 없어요", "단어장이나 패턴을 공부하면 문장이 생겨요.", mod); return@Screen }
        if (idx >= list.size) {
            Column(mod.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Celebrate("🏅", "${list.size}문제 중 ${correct}개 정답!", "+$sessionXp XP")
                Button(onClick = nav::back) { Text("끝내기") }
            }
            return@Screen
        }
        val (en, ko) = list[idx]
        val tiles = remember(idx) { Scramble.tiles(en) }
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${idx + 1}/${list.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                ComboBar(combo, sessionXp)
            }
            LinearProgressIndicator(progress = { idx / list.size.toFloat() }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
            Text("뜻에 맞게 블록을 순서대로 눌러 보세요", style = MaterialTheme.typography.labelLarge)
            Text(ko, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
            // 고른 블록 (누르면 빠짐)
            Card(Modifier.fillMaxWidth().heightIn(min = 72.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                FlowRow(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    picked.forEach { i ->
                        FilledTonalButton(onClick = { if (result == null) picked = picked - i }) { Text(tiles[i]) }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            // 남은 블록
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tiles.indices.filter { it !in picked }.forEach { i ->
                    OutlinedButton(onClick = { if (result == null) picked = picked + i }) { Text(tiles[i], fontSize = 16.sp) }
                }
            }
            Spacer(Modifier.height(16.dp))
            when (result) {
                null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { picked = emptyList() }) { Text("다시") }
                    Button(enabled = picked.size == tiles.size, onClick = {
                        val ok = Scramble.isCorrect(picked.map { tiles[it] }, en)
                        result = ok
                        if (ok) { fb.correct(); combo++; correct++; val g = Xp.forCorrect(10, combo); sessionXp += g; c.settings.addXp(g) }
                        else { fb.wrong(); combo = 0 }
                        c.tts.speak(en)
                    }) { Text("확인") }
                }
                else -> {
                    Text(if (result == true) "✓ 정답!" else "✗ 아쉬워요. 정답:", color = if (result == true) Green else Red,
                        fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(en, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f, fill = false))
                        com.jwahn.englishspeaking.ui.common.SpeakIcon(en)
                    }
                    Button(onClick = { idx++ }, modifier = Modifier.padding(top = 8.dp)) { Text("다음 ›") }
                }
            }
        }
    }
}
