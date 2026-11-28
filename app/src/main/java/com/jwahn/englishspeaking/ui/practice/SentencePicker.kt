package com.jwahn.englishspeaking.ui.practice

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.jwahn.englishspeaking.AppContainer
import com.jwahn.englishspeaking.data.db.FieldContent
import com.jwahn.englishspeaking.data.db.LongSentences
import com.jwahn.englishspeaking.data.llm.Prompts
import com.jwahn.englishspeaking.data.settings.AppSettings
import com.jwahn.englishspeaking.domain.BuildUp
import com.jwahn.englishspeaking.domain.JsonText
import com.jwahn.englishspeaking.domain.objs
import com.jwahn.englishspeaking.domain.str
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.ErrorCard
import com.jwahn.englishspeaking.ui.common.Loading
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.Screen
import kotlinx.coroutines.launch

/** 문장 목록을 고른 뒤 무엇을 할지 */
enum class Purpose(val key: String, val emoji: String, val title: String, val help: String) {
    LONG("long", "🧱", "긴 문장 쌓기", "문장을 고르면 끝부분부터 조금씩 늘려 가며 따라 말해요. 70점 이상이면 다음 단계로!"),
    SHADOW("shadow", "🎧", "쉐도잉 트레이너", "문장마다 ① 듣기 → ② 보면서 따라 말하기 → ③ 안 보고 따라 말하기 3단계로 연습해요."),
    CONTINUOUS("continuous", "👂", "연속 듣기", "고른 목록을 이어서 들어요. 화면이 꺼져도 계속 재생되고, 따라 말할 틈도 줄 수 있어요."),
    DICTATION("dictation", "✍️", "받아쓰기", "듣고 들리는 대로 써 보세요. 틀린 단어와 빠뜨린 단어를 색으로 알려 줘요."),
    MEANING("meaning", "🤔", "듣고 뜻 고르기", "영어 문장을 듣고 알맞은 한국어 뜻을 골라요. 글자는 안 보여요."),
    BLANK("blank", "🔤", "빈칸 듣기", "문장을 듣고 빈칸에 들어갈 단어를 골라요.");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key } ?: LONG
    }
}

/** 고른 목록으로 연습 시작 */
fun startPractice(nav: Nav, purpose: Purpose, items: List<Pair<String, String>>, index: Int = 0, title: String = "") {
    if (items.isEmpty()) return
    PracticeQueue.items = items
    PracticeQueue.title = title
    val i = index.coerceIn(0, items.lastIndex)
    when (purpose) {
        Purpose.LONG -> nav.longPractice(i, false)
        Purpose.SHADOW -> nav.shadow(i)
        else -> nav.listen(purpose.key, i)
    }
}

/** AI로 연습 문장 5개 만들기 (분야를 주면 그 분야 현장 문장) */
suspend fun generateSentences(c: AppContainer, s: AppSettings, field: FieldContent.Field?, topic: String): List<Pair<String, String>> {
    val prompt = if (field != null) Prompts.fieldSentences(field.topicEn + (if (topic.isNotBlank()) ". Focus: $topic" else ""), s.levelPromptShort())
    else Prompts.longSentences(topic, s.levelPromptShort())
    return c.llm.quickJson(prompt, 2500).objs("sentences").map { it.str("en") to it.str("ko") }.filter { it.first.isNotBlank() }
}

/** 분야 문장 = 내장 문장 + AI로 더 만든 문장 */
fun fieldSentences(c: AppContainer, f: FieldContent.Field): List<Pair<String, String>> =
    (f.sentences + c.sentences.get(f.id)).distinctBy { it.first }

@Composable
fun SentencePickerScreen(nav: Nav, purposeKey: String, initialTab: String) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val version by c.sentences.version.collectAsState()
    val scope = rememberCoroutineScope()
    val purpose = Purpose.of(purposeKey)
    val defaultTab = initialTab.ifBlank { FieldContent.forGoal(s.goal)?.id ?: if (s.isBeginner) "L1" else "L2" }
    var tab by rememberSaveable { mutableStateOf(defaultTab) }
    var aiTopic by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val minWords = if (purpose == Purpose.LONG) 12 else 5
    val newsItems by produceState<List<Pair<String, String>>>(emptyList(), minWords) {
        // 들었던 뉴스의 문장
        value = c.db.news().recentLessonsOnce().flatMap { l ->
            JsonText.parseObject(l.json)?.objs("sentences").orEmpty().map { it.str("en") to it.str("ko") }
        }.filter { it.first.split(" ").size >= minWords }.distinctBy { it.first }.take(60)
    }
    val patternItems by produceState<List<Pair<String, String>>>(emptyList()) {
        value = c.db.patterns().allExamples().filter { it.ko.isNotBlank() }.map { it.en to it.ko }.distinctBy { it.first }
    }
    val tabs = listOf("L1" to "쉬움", "L2" to "보통", "L3" to "어려움") +
        FieldContent.all.map { it.id to "${it.emoji} ${it.label}" } +
        listOf("NEWS" to "📰 뉴스", "PATTERN" to "🧩 패턴 예문", "AI" to "✨ AI로 만들기")
    val field = FieldContent.byId(tab)
    val list: List<Pair<String, String>> = remember(tab, version, newsItems, patternItems) {
        when (tab) {
            "L1", "L2", "L3" -> LongSentences.all.filter { it.level == tab.last().digitToInt() }.map { it.en to it.ko }
            "NEWS" -> newsItems
            "PATTERN" -> patternItems
            "AI" -> c.sentences.get("AI")
            else -> field?.let { fieldSentences(c, it) }.orEmpty()
        }
    }
    val tabLabel = tabs.firstOrNull { it.first == tab }?.second.orEmpty()

    fun generate(key: String) {
        loading = true; error = null
        scope.launch {
            runCatching { generateSentences(c, s, FieldContent.byId(key), if (key == "AI") aiTopic else "") }
                .onSuccess { if (it.isEmpty()) error = "문장을 만들지 못했어요. 다시 눌러 주세요." else c.sentences.add(key, it) }
                .onFailure { error = it.message }
            loading = false
        }
    }

    Screen(purpose.title, onBack = nav::back) { mod ->
        LazyColumn(mod.padding(horizontal = 16.dp)) {
            item {
                Text(purpose.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    tabs.forEach { (k, t) -> FilterChip(tab == k, { tab = k; error = null }, { Text(t) }) }
                }
                if (tab == "NEWS" && list.isEmpty()) Text("뉴스 듣기에서 기사를 들으면 문장이 여기에 모여요.", Modifier.padding(8.dp))
                if (tab == "PATTERN" && list.isEmpty()) Text("패턴을 저장하면 예문이 여기에 모여요.", Modifier.padding(8.dp))
                if (tab == "AI") {
                    OutlinedTextField(aiTopic, { aiTopic = it }, label = { Text("주제 (예: 회의, 여행, 아이 학교)") }, modifier = Modifier.fillMaxWidth())
                    Button(enabled = aiTopic.isNotBlank() && !loading && s.anyConnected, onClick = { generate("AI") },
                        modifier = Modifier.padding(vertical = 8.dp)) { Text("문장 5개 만들기") }
                }
                if (field != null) {
                    Text("${field.desc} · 내장 문장 ${field.sentences.size}개" + (list.size - field.sentences.size).let { if (it > 0) " + AI 문장 ${it}개" else "" },
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    if (s.anyConnected) FilledTonalButton(enabled = !loading, onClick = { generate(field.id) }, modifier = Modifier.padding(vertical = 6.dp)) {
                        Text("✨ 이 분야 문장 AI로 5개 더 만들기")
                    }
                }
                if ((tab == "AI" || field != null) && !s.anyConnected)
                    Text("AI로 문장을 더 만들려면 AI 연결(설정 → Gemini 무료 키)이 필요해요.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                if (loading) Loading()
                error?.let { ErrorCard(it, onSettings = nav::settings) }
                if (list.isNotEmpty() && purpose != Purpose.LONG) {
                    Button(onClick = { startPractice(nav, purpose, list, 0, tabLabel) }, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                        Icon(Icons.Default.PlayArrow, null); Spacer(Modifier.width(4.dp))
                        Text("${purpose.emoji} 전체 ${list.size}문장으로 시작")
                    }
                }
            }
            itemsIndexed(list) { i, (en, ko) ->
                Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClickLabel = "이 문장부터 ${purpose.title}") {
                    startPractice(nav, purpose, list, i, tabLabel)
                }) {
                    Column(Modifier.padding(14.dp)) {
                        Text(en, fontWeight = FontWeight.SemiBold)
                        if (ko.isNotBlank()) Text(ko, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val words = en.split(" ").size
                        Text(if (purpose == Purpose.LONG) "${words}단어 · ${BuildUp.steps(en).size}단계" else "${words}단어",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}
