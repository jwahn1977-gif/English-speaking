package com.jwahn.englishspeaking.ui.news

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.jwahn.englishspeaking.AppContainer
import com.jwahn.englishspeaking.data.db.NewsFeedEntity
import com.jwahn.englishspeaking.data.db.NewsLessonEntity
import com.jwahn.englishspeaking.data.llm.Prompts
import com.jwahn.englishspeaking.data.news.NewsItem
import com.jwahn.englishspeaking.data.settings.levelPrompt
import com.jwahn.englishspeaking.domain.JsonText
import com.jwahn.englishspeaking.domain.Levels
import com.jwahn.englishspeaking.domain.Sentences
import com.jwahn.englishspeaking.domain.str
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.EmptyState
import com.jwahn.englishspeaking.ui.common.ErrorCard
import com.jwahn.englishspeaking.ui.common.Loading
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.Screen
import com.jwahn.englishspeaking.ui.common.SectionTitle
import com.jwahn.englishspeaking.ui.common.appViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class NewsUi(
    val selected: Long = 0, // 0 = 전체
    val items: List<NewsItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
)

class NewsViewModel(private val c: AppContainer) : ViewModel() {
    val state = MutableStateFlow(NewsUi())
    private val cache = mutableMapOf<Long, List<NewsItem>>()

    init { load(0) }

    fun load(feedId: Long, force: Boolean = false) {
        state.update { it.copy(selected = feedId, error = null) }
        if (!force) cache[feedId]?.let { cached -> state.update { it.copy(items = cached) }; return }
        state.update { it.copy(loading = true, items = emptyList()) }
        viewModelScope.launch {
            val feeds = c.db.news().feedsOnce().filter { it.enabled && (feedId == 0L || it.id == feedId) }
            val results = feeds.map { f -> async { runCatching { c.news.fetchFeed(f.name, f.url) } } }.awaitAll()
            val items = results.flatMap { it.getOrDefault(emptyList()) }
                .let { list -> if (feedId == 0L) interleave(feeds.map { f -> list.filter { it.feed == f.name } }) else list }
                .distinctBy { it.link } // 여러 피드에 같은 기사가 있을 수 있음
            val err = results.firstNotNullOfOrNull { it.exceptionOrNull() }?.message
            cache[feedId] = items
            state.update { it.copy(loading = false, items = items, error = if (items.isEmpty()) (err ?: "뉴스를 불러오지 못했어요.") else null) }
        }
    }

    private fun interleave(lists: List<List<NewsItem>>): List<NewsItem> {
        val out = mutableListOf<NewsItem>()
        val max = lists.maxOfOrNull { it.size } ?: 0
        for (i in 0 until max) lists.forEach { l -> l.getOrNull(i)?.let { out += it } }
        return out
    }
}

@Composable
internal fun ModeRow(value: String, selected: String, title: String, desc: String, onSelect: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onSelect(value) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected == value, onClick = { onSelect(value) })
        Column {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun FeedsScreen(nav: Nav) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val feeds by c.db.news().feeds().collectAsState(initial = emptyList())
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var testMsg by remember { mutableStateOf<String?>(null) }

    Screen("뉴스 피드 관리", onBack = nav::back) { mod ->
        LazyColumn(mod.padding(horizontal = 16.dp)) {
            item {
                Text("영어 뉴스 사이트의 RSS 주소를 추가할 수 있어요. 끄면 '전체'에서 빠져요.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(feeds, key = { it.id }) { f -> FeedRow(f, onToggle = { scope.launch { c.db.news().updateFeed(f.copy(enabled = it)) } },
                onDelete = { scope.launch { c.db.news().deleteFeed(f.id) } }) }
            item {
                SectionTitle("피드 추가")
                OutlinedTextField(name, { name = it }, label = { Text("이름 (예: CNN Top)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(url, { url = it.trim() }, label = { Text("RSS 주소 (https://…)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                    TextButton(enabled = url.startsWith("http"), onClick = {
                        testMsg = "확인 중…"
                        scope.launch {
                            testMsg = runCatching { c.news.fetchFeed(name, url) }
                                .fold({ "✅ 기사 ${it.size}개를 찾았어요" }, { "❌ ${it.message}" })
                        }
                    }) { Text("확인") }
                    Button(enabled = name.isNotBlank() && url.startsWith("http"), onClick = {
                        scope.launch { c.db.news().insertFeed(NewsFeedEntity(name = name.trim(), url = url)); name = ""; url = ""; testMsg = null }
                    }) { Text("추가") }
                }
                testMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun FeedRow(f: NewsFeedEntity, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(f.name, fontWeight = FontWeight.SemiBold)
                Text(f.url, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Switch(checked = f.enabled, onCheckedChange = onToggle)
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, "삭제") }
        }
    }
    Spacer(Modifier.width(1.dp))
}

/** 다른 화면에 있어도 지금 듣는 기사를 보여주고 바로 조작 */
@Composable
fun NowPlayingBar(onOpen: (Long) -> Unit) {
    val player = LocalContainer.current.newsPlayer
    val ps by player.state.collectAsState()
    if (!ps.active) return
    Card(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable(onClickLabel = "듣는 기사 열기") { onOpen(ps.lessonId) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text((if (ps.playing) "🎧 듣는 중 · " else "⏸ 일시정지 · ") + "${ps.index + 1}/${ps.sentences.size}",
                    style = MaterialTheme.typography.labelSmall)
                Text(ps.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = player::toggle) {
                Icon(if (ps.playing) Icons.Default.Pause else Icons.Default.PlayArrow, if (ps.playing) "일시정지" else "재생")
            }
            IconButton(onClick = player::close) { Icon(Icons.Default.Close, "듣기 종료") }
        }
    }
}
