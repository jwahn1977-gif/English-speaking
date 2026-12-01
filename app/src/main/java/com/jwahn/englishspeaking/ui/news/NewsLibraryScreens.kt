package com.jwahn.englishspeaking.ui.news

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RssFeed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jwahn.englishspeaking.data.db.NewsDownloadEntity
import com.jwahn.englishspeaking.data.db.NewsLessonEntity
import com.jwahn.englishspeaking.data.news.NewsItem
import com.jwahn.englishspeaking.domain.Sentences
import com.jwahn.englishspeaking.ui.Nav
import com.jwahn.englishspeaking.ui.common.EmptyState
import com.jwahn.englishspeaking.ui.common.ErrorCard
import com.jwahn.englishspeaking.ui.common.Loading
import com.jwahn.englishspeaking.ui.common.LocalContainer
import com.jwahn.englishspeaking.ui.common.Screen
import com.jwahn.englishspeaking.ui.common.SectionTitle
import com.jwahn.englishspeaking.ui.common.appViewModel
import com.jwahn.englishspeaking.ui.common.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val DAY = 24L * 60 * 60 * 1000
private fun pending(d: NewsDownloadEntity?) = d != null && (d.status == "QUEUED" || d.status == "RUNNING")

/** 뉴스 탭: 최신 뉴스 · 즐겨찾기 · 최근 들은 기사 · 받은 기사(미리 받기 관리) */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewsScreen(nav: Nav) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val vm = appViewModel { NewsViewModel(it) }
    val st by vm.state.collectAsState()
    val feeds by c.db.news().feeds().collectAsState(initial = emptyList())
    val lessons by c.db.news().allLessons().collectAsState(initial = emptyList())
    val downloads by c.db.news().downloads().collectAsState(initial = emptyList())
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val saved = remember(lessons) { lessons.groupBy { it.url }.mapValues { (_, v) -> v.maxBy { it.lastOpenedAt } } }
    val dl = remember(downloads) { downloads.associateBy { it.url } }
    var selecting by rememberSaveable { mutableStateOf(false) }
    val selected = remember { mutableStateListOf<String>() }
    var mode by rememberSaveable { mutableStateOf(if (s.isBeginner) "EASY" else "ORIGINAL") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun download(items: List<NewsItem>) {
        scope.launch {
            val n = c.newsLibrary.enqueue(items, mode, withAudio = true)
            if (n > 0) c.startNewsDownloads()
            toast(context, if (n > 0) "기사 ${n}개를 받기 시작했어요. '⬇️ 받은 기사'에서 진행 상황을 볼 수 있어요." else "이미 받았거나 받는 중인 기사예요.", long = true)
        }
    }
    fun open(n: NewsItem) { saved[n.link]?.let { nav.newsLesson(it.id) } ?: nav.newsPrepare(n.link, n.title) }

    Screen(
        "뉴스 듣기",
        actions = {
            IconButton(onClick = nav::newsPaste) { Icon(Icons.Default.ContentPaste, "직접 붙여넣기") }
            IconButton(onClick = nav::feeds) { Icon(Icons.Default.RssFeed, "뉴스 피드 관리") }
            IconButton(onClick = { vm.load(st.selected, force = true) }) { Icon(Icons.Default.Refresh, "새로고침") }
        },
    ) { mod ->
        Column(mod) {
            NowPlayingBar(onOpen = { nav.openPlaying(it) })
            val favCount = lessons.count { it.favorite }
            ScrollableTabRow(selectedTabIndex = tab, edgePadding = 8.dp) {
                Tab(tab == 0, { tab = 0 }, text = { Text("📰 최신 뉴스") })
                Tab(tab == 1, { tab = 1 }, text = { Text("⭐ 즐겨찾기" + if (favCount > 0) " $favCount" else "") })
                Tab(tab == 2, { tab = 2 }, text = { Text("🕘 최근") })
                Tab(tab == 3, { tab = 3 }, text = { Text("⬇️ 받은 기사 ${lessons.size}") })
            }
            DownloadBanner(downloads, onOpen = { tab = 3 })
            when (tab) {
                0 -> {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(st.selected == 0L, { vm.load(0) }, { Text("전체") })
                        feeds.filter { it.enabled }.forEach { f -> FilterChip(st.selected == f.id, { vm.load(f.id) }, { Text(f.name) }) }
                    }
                    LazyColumn(Modifier.weight(1f).padding(horizontal = 16.dp)) {
                        item {
                            if (!selecting) {
                                Text("한 번 들은 기사는 저장돼서 바로 열려요. 미리 받아 두면 기다리지 않고, 인터넷 없이도 들을 수 있어요.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                                    OutlinedButton(onClick = { selecting = true; selected.clear() }) { Text("☑️ 골라서 받기") }
                                    val fresh = st.items.filter { saved[it.link] == null && !pending(dl[it.link]) }
                                    FilledTonalButton(enabled = fresh.isNotEmpty(), onClick = { download(fresh.take(5)) }) {
                                        Text("⬇️ 새 기사 ${minOf(5, fresh.size)}개 받기")
                                    }
                                }
                            } else {
                                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer), modifier = Modifier.padding(vertical = 6.dp)) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("받을 기사를 골라 주세요 · ${selected.size}개 선택", fontWeight = FontWeight.Bold)
                                        if (s.anyConnected) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(mode == "ORIGINAL", { mode = "ORIGINAL" }, { Text("원문 그대로") })
                                            FilterChip(mode == "EASY", { mode = "EASY" }, { Text("쉬운 영어") })
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(enabled = selected.isNotEmpty(), onClick = {
                                                download(st.items.filter { it.link in selected }); selecting = false; selected.clear()
                                            }) { Text("⬇️ ${selected.size}개 받기") }
                                            TextButton(onClick = { selected.clear(); selected.addAll(st.items.filter { saved[it.link] == null }.map { it.link }) }) { Text("모두") }
                                            TextButton(onClick = { selecting = false; selected.clear() }) { Text("취소") }
                                        }
                                    }
                                }
                            }
                            if (st.loading) Loading("뉴스 불러오는 중…")
                            st.error?.let { ErrorCard(it, onRetry = { vm.load(st.selected, true) }) }
                        }
                        items(st.items, key = { it.link }) { n ->
                            val l = saved[n.link]
                            val d = dl[n.link]
                            fun toggle() { if (n.link in selected) selected.remove(n.link) else selected.add(n.link) }
                            Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).combinedClickable(
                                onClickLabel = if (l != null) "바로 듣기" else "이 기사 듣기",
                                onClick = { if (selecting) toggle() else open(n) },
                                onLongClick = { selecting = true; toggle() },
                            )) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (selecting) Checkbox(checked = n.link in selected, onCheckedChange = { toggle() })
                                    Column(Modifier.weight(1f).padding(14.dp)) {
                                        Text(n.title, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                        if (n.description.isNotBlank()) Text(n.description, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        Text("${n.feed} · ${n.pubDate}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        StatusLine(l, d)
                                    }
                                }
                            }
                        }
                        item { Spacer(Modifier.height(24.dp)) }
                    }
                }
                1 -> LessonList(nav, lessons.filter { it.favorite }, "⭐", "즐겨찾기한 기사가 없어요", "기사 화면이나 목록에서 ☆를 누르면 여기에 모여요.")
                2 -> LessonList(nav, lessons.filter { it.lastOpenedAt > 0 }.sortedByDescending { it.lastOpenedAt }, "🕘", "아직 들은 기사가 없어요", "최신 뉴스에서 기사를 골라 보세요.")
                else -> DownloadsTab(nav, lessons, downloads)
            }
        }
    }
}

/** 목록 카드 아래 상태 줄: 저장됨 / 받는 중 / 대기 / 실패 */
@Composable
private fun StatusLine(l: NewsLessonEntity?, d: NewsDownloadEntity?) {
    val c = LocalContainer.current
    val text = when {
        d?.status == "RUNNING" -> "⬇️ 받는 중 ${d.progress}%"
        d?.status == "QUEUED" -> "🕓 받기 대기 중"
        l != null -> "✅ 저장됨 · 바로 듣기" + (if (c.newsLibrary.audioComplete(l)) " · 🔊 음성까지" else "") + (if (l.favorite) " · ⭐" else "")
        d?.status == "FAILED" -> "⚠️ 받기 실패 · 눌러서 직접 준비"
        else -> return
    }
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
        color = if (d?.status == "FAILED" && l == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary,
        modifier = Modifier.padding(top = 4.dp))
    if (d?.status == "RUNNING") LinearProgressIndicator(progress = { d.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}

/** 받는 중일 때 탭 아래에 보이는 막대 */
@Composable
private fun DownloadBanner(downloads: List<NewsDownloadEntity>, onOpen: () -> Unit) {
    val left = downloads.filter { pending(it) }
    if (left.isEmpty()) return
    val now = downloads.firstOrNull { it.status == "RUNNING" }
    Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).clickable(onClickLabel = "받기 진행 상황 보기", onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text("⬇️ 미리 받는 중 · 남은 기사 ${left.size}개", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            now?.let {
                Text(it.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                LinearProgressIndicator(progress = { it.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun LessonList(nav: Nav, list: List<NewsLessonEntity>, emoji: String, empty: String, emptySub: String) {
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        if (list.isEmpty()) item { EmptyState(emoji, empty, emptySub) }
        items(list, key = { it.id }) { l -> LessonRow(l, onOpen = { nav.newsLesson(l.id) }) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** 저장된 기사 한 줄: 제목 · 방식 · 들은 위치 · 음성 저장 여부 · 즐겨찾기 · 삭제 */
@Composable
private fun LessonRow(l: NewsLessonEntity, onOpen: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    var confirm by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable(onClickLabel = "바로 듣기", onClick = onOpen)) {
        Row(Modifier.padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(l.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(
                    if (l.mode == "EASY") "쉬운 영어" else "원문",
                    l.feed.ifBlank { null },
                    SimpleDateFormat("M/d HH:mm", Locale.KOREA).format(Date(l.createdAt)),
                    if (l.sentenceCount > 0) "${l.sentenceCount}문장" else null,
                ).joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                val extra = listOfNotNull(
                    if (l.lastOpenedAt == 0L) "🆕 아직 안 들음" else if (l.lastPosition > 0) "▶ ${l.lastPosition + 1}번째 문장까지 들음" else null,
                    when {
                        c.newsLibrary.audioComplete(l) -> "🔊 음성 저장됨"
                        l.audioReady > 0 && l.audioVoice == c.tts.cloud?.voiceId() -> "🔊 음성 ${l.audioReady}/${l.sentenceCount}"
                        else -> null
                    },
                )
                if (extra.isNotEmpty()) Text(extra.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
            IconButton(onClick = { scope.launch { c.db.news().setFavorite(l.id, !l.favorite) } }) {
                Icon(if (l.favorite) Icons.Default.Star else Icons.Default.StarBorder, if (l.favorite) "즐겨찾기 빼기" else "즐겨찾기",
                    tint = if (l.favorite) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { confirm = true }) { Icon(Icons.Default.Delete, "삭제") }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("기사 삭제") },
        text = { Text("'${l.title}'을(를) 지울까요? 다시 들으려면 새로 준비해야 해요.") },
        confirmButton = { TextButton(onClick = { confirm = false; scope.launch { c.db.news().deleteLesson(l.id); c.db.news().deleteDownload(l.url) } }) { Text("삭제") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("취소") } },
    )
}

/** 받은 기사: 진행 상황 · 음성 미리 받기 · 자동 받기 · 정리 · 전체 목록 */
@Composable
private fun DownloadsTab(nav: Nav, lessons: List<NewsLessonEntity>, downloads: List<NewsDownloadEntity>) {
    val c = LocalContainer.current
    val s by c.settings.state.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val cloudOn = c.tts.cloud?.enabled() == true
    val voiceMb by produceState(0L, lessons, downloads) { value = withContext(Dispatchers.IO) { (c.tts.cloud?.cacheSizeBytes() ?: 0L) / (1024 * 1024) } }
    val needAudio = if (cloudOn) lessons.filter { !c.newsLibrary.audioComplete(it) } else emptyList()
    LazyColumn(Modifier.padding(horizontal = 16.dp)) {
        item {
            Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(14.dp)) {
                    Text("받은 기사 ${lessons.size}개 · ⭐ ${lessons.count { it.favorite }}개", fontWeight = FontWeight.Bold)
                    if (cloudOn) {
                        Text("AI 성우 음성까지 받아 두면 기다림 없이, 인터넷 없이 바로 들을 수 있어요. 저장된 음성 ${voiceMb}MB",
                            style = MaterialTheme.typography.bodySmall)
                        if (needAudio.isNotEmpty()) FilledTonalButton(onClick = {
                            scope.launch {
                                val n = c.newsLibrary.enqueueAudio(needAudio)
                                if (n > 0) c.startNewsDownloads()
                                toast(context, "기사 ${n}개의 음성을 받기 시작했어요.")
                            }
                        }, modifier = Modifier.padding(top = 6.dp)) { Text("🔊 음성 미리 받기 (${needAudio.size}개)") }
                    } else Text("📱 휴대폰 음성을 쓰고 있어서 음성은 받지 않아도 바로 재생돼요. (더 자연스러운 AI 성우: 설정 → 보기·듣기 → 성우 고르기)",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
            if (downloads.isNotEmpty()) {
                SectionTitle("받기 진행 상황")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (downloads.any { it.status == "FAILED" }) OutlinedButton(onClick = {
                        scope.launch { if (c.db.news().retryFailed() > 0) c.startNewsDownloads() }
                    }) { Text("실패한 것 다시 받기") }
                    if (downloads.any { pending(it) && it.status == "QUEUED" }) TextButton(onClick = { scope.launch { c.db.news().clearPendingDownloads() } }) { Text("대기 취소") }
                    if (downloads.any { it.status == "DONE" }) TextButton(onClick = { scope.launch { c.db.news().clearFinishedDownloads() } }) { Text("완료 목록 지우기") }
                }
            }
        }
        items(downloads, key = { "d" + it.url }) { d -> DownloadRow(d, onOpen = { if (d.lessonId > 0) nav.newsLesson(d.lessonId) }) }
        item {
            SectionTitle("⏰ 매일 새 기사 자동으로 받기")
            Text("와이파이에 연결되고 배터리가 넉넉할 때 하루 한 번, 새 기사를 미리 받아 둬요." +
                if (s.anyConnected) " (기사마다 AI를 한 번씩 써요)" else "",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                listOf(0 to "끔", 3 to "3개", 5 to "5개", 10 to "10개").forEach { (n, label) ->
                    FilterChip(s.newsAutoCount == n, { c.settings.update { it.copy(newsAutoCount = n) } }, { Text(label) })
                }
            }
            TextButton(onClick = {
                scope.launch {
                    val n = c.db.news().deleteOldLessons(System.currentTimeMillis() - 30 * DAY)
                    c.db.news().clearOrphanDownloads()
                    toast(context, if (n > 0) "기사 ${n}개를 지웠어요." else "지울 기사가 없어요.")
                }
            }) { Text("🧹 즐겨찾기 빼고 30일 지난 기사 지우기") }
            SectionTitle("받은 기사 전체")
            if (lessons.isEmpty()) EmptyState("⬇️", "받은 기사가 없어요", "최신 뉴스에서 '골라서 받기'나 '새 기사 받기'를 눌러 보세요.")
        }
        items(lessons, key = { it.id }) { l -> LessonRow(l, onOpen = { nav.newsLesson(l.id) }) }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DownloadRow(d: NewsDownloadEntity, onOpen: () -> Unit) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    Card(Modifier.fillMaxWidth().padding(vertical = 3.dp).clickable(enabled = d.lessonId > 0, onClickLabel = "바로 듣기", onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Text(when (d.status) {
                    "RUNNING" -> "⬇️ 받는 중 ${d.progress}%"; "QUEUED" -> "🕓 대기 중"; "DONE" -> "✅ 완료"
                    else -> if (d.lessonId > 0) "⚠️ 기사는 저장됨 · 음성 일부만 받음" else "⚠️ 실패"
                },
                    style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                Text(d.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (d.status == "FAILED" && d.error.isNotBlank()) Text(d.error, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 3)
                if (d.status == "RUNNING") LinearProgressIndicator(progress = { d.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 4.dp, end = 8.dp))
            }
            if (d.status == "FAILED") TextButton(onClick = {
                scope.launch { c.db.news().putDownload(d.copy(status = "QUEUED", error = "", progress = 0)); c.startNewsDownloads() }
            }) { Text("다시") }
            if (d.status != "RUNNING") IconButton(onClick = { scope.launch { c.db.news().deleteDownload(d.url) } }) { Icon(Icons.Default.Close, "목록에서 빼기") }
        }
    }
}

/** 기사 본문을 가져와 듣기용 레슨으로 만든다. 이미 만든 기사면 바로 연다. url이 비어 있으면 직접 붙여넣기 모드 */
@Composable
fun NewsPrepareScreen(nav: Nav, url: String, title: String) {
    val c = LocalContainer.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val settings by c.settings.state.collectAsState()
    val paste = url.isBlank()
    var text by rememberSaveable { mutableStateOf("") }
    var fetching by remember { mutableStateOf(!paste) }
    var error by remember { mutableStateOf<String?>(null) }
    // 초보는 쉬운 영어로 다시 쓴 기사가 기본
    var mode by rememberSaveable { mutableStateOf(if (settings.isBeginner) "EASY" else "ORIGINAL") }
    var building by remember { mutableStateOf(false) }
    val downloads by c.db.news().downloads().collectAsState(initial = emptyList())
    val dl = downloads.firstOrNull { it.url == url && !paste }

    LaunchedEffect(url) {
        if (paste) return@LaunchedEffect
        // 한 번 만든 기사는 다시 준비하지 않고 바로 연다
        c.newsLibrary.savedLessonId(url)?.let { nav.newsLesson(it, replace = true); return@LaunchedEffect }
        runCatching { c.news.fetchArticleText(url) }
            .onSuccess { text = it }
            .onFailure { error = it.message }
        fetching = false
    }
    // 뒤에서 받고 있던 기사면 끝나는 대로 연다
    LaunchedEffect(dl?.status) {
        if (dl?.status == "DONE" && dl.lessonId > 0 && c.db.news().lesson(dl.lessonId) != null) nav.newsLesson(dl.lessonId, replace = true)
    }

    Screen(if (paste) "기사 붙여넣기" else "뉴스 듣기 준비", onBack = nav::back) { mod ->
        Column(mod.verticalScroll(rememberScrollState()).padding(16.dp)) {
            if (!paste) Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (pending(dl)) Card(Modifier.fillMaxWidth().padding(vertical = 8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(12.dp)) {
                    Text("⬇️ 이 기사를 뒤에서 받고 있어요 (${dl!!.progress}%). 끝나면 바로 열려요.", fontWeight = FontWeight.SemiBold)
                    LinearProgressIndicator(progress = { dl.progress / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
            if (fetching) Loading("기사 본문 가져오는 중…")
            error?.let { ErrorCard(it) }
            if (paste || error != null) {
                OutlinedTextField(
                    text, { text = it }, label = { Text("영어 기사·글을 붙여넣으세요") },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), minLines = 6, maxLines = 14,
                )
            } else if (text.isNotBlank()) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.padding(vertical = 8.dp)) {
                    Text(text.take(700) + if (text.length > 700) " …" else "", Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
                }
                Text("약 ${Sentences.split(text).size}문장", style = MaterialTheme.typography.labelSmall)
            }

            SectionTitle("듣기 방식")
            ModeRow("ORIGINAL", mode, "원문 그대로", "실제 기사 문장을 그대로 듣기 (앞부분 최대 20문장) + 한국어 해석") { mode = it }
            ModeRow("EASY", mode, "쉬운 영어로 바꿔 듣기", "내 수준에 맞게 AI가 다시 쓴 기사 (AI 연결 필요)") { mode = it }
            if (!settings.anyConnected) Text(
                "AI가 연결되어 있지 않아 해석·단어·패턴 없이 원문만 읽어 줘요.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(12.dp))
            Button(
                enabled = text.length > 50 && !building && !fetching && !pending(dl),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    building = true; error = null
                    scope.launch {
                        val key = url.ifBlank { "paste:" + text.take(80).hashCode() }
                        runCatching { c.newsLibrary.prepare(key, title, "", mode, text) }
                            .onSuccess { id -> nav.newsLesson(id, replace = true) }
                            .onFailure { error = it.message }
                        building = false
                    }
                },
            ) { Text(if (building) "준비 중…" else "듣기 시작") }
            if (!paste && !pending(dl)) OutlinedButton(
                enabled = !building, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                onClick = {
                    scope.launch {
                        if (c.newsLibrary.enqueue(listOf(NewsItem("", title, url, "", "")), mode, withAudio = true) > 0) c.startNewsDownloads()
                        toast(context, "뒤에서 받아 둘게요. 뉴스 탭 '⬇️ 받은 기사'에서 바로 들을 수 있어요.", long = true)
                        nav.back()
                    }
                },
            ) { Text("⬇️ 나중에 들을게요 (뒤에서 받아 두기)") }
            if (building) Loading("문장을 나누고 해석하는 중… (기사 길이에 따라 30초 정도). 한 번 만들면 저장돼서 다음부터는 바로 열려요.")
        }
    }
}
