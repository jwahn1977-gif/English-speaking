package com.jwahn.englishspeaking.ui.field

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jwahn.englishspeaking.data.db.ChapterEntity
import com.jwahn.englishspeaking.data.db.FieldContent
import com.jwahn.englishspeaking.data.db.ScenarioEntity
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.EmptyState
import com.jwahn.englishspeaking.ui.common.ErrorCard
import com.jwahn.englishspeaking.ui.common.Loading
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.PatternText
import com.jwahn.englishspeaking.ui.common.Screen
import com.jwahn.englishspeaking.ui.common.SectionTitle
import com.jwahn.englishspeaking.ui.common.SpeakIcon
import com.jwahn.englishspeaking.ui.practice.Purpose
import com.jwahn.englishspeaking.ui.practice.fieldSentences
import com.jwahn.englishspeaking.ui.practice.generateSentences
import com.jwahn.englishspeaking.ui.practice.startPractice
import kotlinx.coroutines.launch

/** 분야별 학습: 분야 고르기 */
@Composable
fun FieldHubScreen(nav: Nav) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val mine = FieldContent.forGoal(s.goal)
    val fields = FieldContent.all.sortedBy { if (it == mine) 0 else 1 }
    Screen("분야별 학습", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Text("일하는 분야나 여행에 꼭 맞는 단어·현장 문장·패턴·AI 롤플레이를 모았어요. 쉐도잉과 듣기 훈련도 분야별로 할 수 있어요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp))
            fields.forEach { f ->
                Card(
                    Modifier.fillMaxWidth().padding(vertical = 5.dp).clickable(onClickLabel = "${f.label} 열기") { nav.field(f.id) },
                    colors = if (f == mine) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer) else CardDefaults.cardColors(),
                ) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(f.emoji, fontSize = 36.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(f.label + if (f == mine) "  ⭐ 내 목표" else "", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(f.desc, style = MaterialTheme.typography.bodySmall)
                            Text("단어 ${f.words().size} · 현장 문장 ${f.sentences.size} · 패턴 ${f.patterns.size} · 롤플레이 ${f.scenarios.size}",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text("›", fontSize = 24.sp)
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** 한 분야: 말하기 · 듣기 · 단어 · 롤플레이 · 현장 문장 · 패턴 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FieldScreen(nav: Nav, id: String) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val f = FieldContent.byId(id)
    if (f == null) { Screen("분야별 학습", onBack = nav::back) { EmptyState("🤔", "분야를 찾을 수 없어요", "", it) }; return }
    val version by c.sentences.version.collectAsState()
    val scope = rememberCoroutineScope()
    val chapter by produceState<ChapterEntity?>(null) { value = c.db.vocab().allChapters().firstOrNull { it.source == f.source } }
    val scenarios by produceState<List<ScenarioEntity>>(emptyList()) {
        value = c.db.tutor().allScenarios().filter { it.category == f.tutorCategory && it.builtin }
            .sortedBy { sc -> if (f.scenarios.any { it.title == sc.title }) 0 else 1 }
    }
    val sentences = remember(version) { fieldSentences(c, f) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var needConnect by remember { mutableStateOf(false) }
    val title = "${f.emoji} ${f.label}"
    fun go(p: Purpose, index: Int = 0) = startPractice(nav, p, sentences, index, title)

    Screen(f.label, onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f.emoji, fontSize = 40.sp)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(f.label, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                        Text(f.desc, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            SectionTitle("🗣️ 말하기")
            ActionCard("🎧", "현장 문장 쉐도잉", "${sentences.size}문장 · 듣기 → 보며 말하기 → 안 보고 말하기") { go(Purpose.SHADOW) }
            ActionCard("🧱", "긴 문장 쌓기", "긴 현장 문장을 끝에서부터 조금씩 늘려 말하기") { go(Purpose.LONG) }
            ActionCard("⚡", "분야 패턴 드릴", "${f.patterns.size}개 핵심 패턴으로 한국어 → 영어 바로 말하기") { nav.drill(f.patternCategory) }

            SectionTitle("👂 듣기 훈련")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { go(Purpose.CONTINUOUS) }) { Text("👂 연속 듣기") }
                FilledTonalButton(onClick = { go(Purpose.DICTATION) }) { Text("✍️ 받아쓰기") }
                FilledTonalButton(onClick = { go(Purpose.MEANING) }) { Text("🤔 뜻 고르기") }
                FilledTonalButton(onClick = { go(Purpose.BLANK) }) { Text("🔤 빈칸 듣기") }
            }

            SectionTitle("📚 전문 단어")
            chapter?.let { ch ->
                ActionCard("📚", "${f.label} 단어 ${f.words().size}개", "카드 학습 · 퀴즈 · 발음 채점 · 간격 반복 복습") { nav.chapter(ch.id) }
            } ?: Text("단어장을 준비하는 중이에요…", style = MaterialTheme.typography.bodySmall)

            SectionTitle("🤖 AI 롤플레이")
            scenarios.forEach { sc ->
                ActionCard(sc.emoji, sc.title, sc.missions.lines().filter { it.isNotBlank() }.joinToString(" · ")) {
                    if (s.anyConnected) nav.chat(sc.id) else needConnect = true
                }
            }
            if (!s.anyConnected) Text("AI 롤플레이는 AI 연결(설정 → Gemini 무료 키)이 필요해요. 단어·쉐도잉·듣기는 AI 없이도 돼요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle("💬 현장 문장")
            sentences.forEachIndexed { i, (en, ko) ->
                val ai = i >= f.sentences.size
                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(onClickLabel = "이 문장부터 쉐도잉") { go(Purpose.SHADOW, i) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text((if (ai) "✨ " else "") + en, fontWeight = FontWeight.SemiBold)
                            if (ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SpeakIcon(en)
                    }
                }
            }
            if (s.anyConnected) OutlinedButton(enabled = !loading, modifier = Modifier.padding(vertical = 6.dp), onClick = {
                loading = true; error = null
                scope.launch {
                    runCatching { generateSentences(c, s, f, "") }
                        .onSuccess { if (it.isEmpty()) error = "문장을 만들지 못했어요. 다시 눌러 주세요." else c.sentences.add(f.id, it) }
                        .onFailure { error = it.message }
                    loading = false
                }
            }) { Text("✨ AI로 현장 문장 5개 더 만들기") }
            if (loading) Loading()
            error?.let { ErrorCard(it, onSettings = nav::settings) }

            SectionTitle("🧩 핵심 패턴")
            f.patterns.forEach { p ->
                Card(Modifier.fillMaxWidth().padding(vertical = 3.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(12.dp)) {
                        PatternText(p.template)
                        Text(p.meaning, style = MaterialTheme.typography.bodySmall)
                        p.examples.firstOrNull()?.let { (en, ko) ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text(en, style = MaterialTheme.typography.bodyMedium)
                                    Text(ko, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                SpeakIcon(en)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    if (needConnect) AlertDialog(
        onDismissRequest = { needConnect = false },
        title = { Text("AI 연결이 필요해요") },
        text = { Text("AI와 롤플레이하려면 무료 Gemini 키를 한 번 연결해 주세요. (설정 → AI 연결 → 맨 위 파란 카드, 1분이면 돼요)") },
        confirmButton = { Button(onClick = { needConnect = false; nav.settings() }) { Text("무료로 연결하기") } },
        dismissButton = { TextButton(onClick = { needConnect = false }) { Text("닫기") } },
    )
}

@Composable
private fun ActionCard(emoji: String, title: String, sub: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClickLabel = "$title 시작", onClick = onClick)) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 28.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold)
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            Text("›", fontSize = 22.sp)
        }
    }
}
