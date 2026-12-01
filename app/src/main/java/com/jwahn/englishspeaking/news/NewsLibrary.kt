package com.jwahn.englishspeaking.news

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.jwahn.englishspeaking.App
import com.jwahn.englishspeaking.data.db.AppDatabase
import com.jwahn.englishspeaking.data.db.NewsDownloadEntity
import com.jwahn.englishspeaking.data.db.NewsLessonEntity
import com.jwahn.englishspeaking.data.llm.LlmClient
import com.jwahn.englishspeaking.data.llm.Prompts
import com.jwahn.englishspeaking.data.news.NewsException
import com.jwahn.englishspeaking.data.news.NewsFetcher
import com.jwahn.englishspeaking.data.news.NewsItem
import com.jwahn.englishspeaking.data.settings.SettingsStore
import com.jwahn.englishspeaking.data.settings.levelPrompt
import com.jwahn.englishspeaking.domain.JsonText
import com.jwahn.englishspeaking.domain.Sentences
import com.jwahn.englishspeaking.domain.objs
import com.jwahn.englishspeaking.domain.str
import com.jwahn.englishspeaking.speech.CloudVoice
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import java.util.concurrent.TimeUnit

/**
 * 뉴스 보관함: 기사 → 듣기 레슨 만들기(한 번 만들면 저장), 여러 기사 미리 받기(대기열), AI 성우 음성 미리 받기.
 * 화면과 백그라운드 작업이 같은 코드를 쓴다.
 */
class NewsLibrary(
    private val db: AppDatabase,
    private val news: NewsFetcher,
    private val llm: LlmClient,
    private val settings: SettingsStore,
    private val voice: () -> CloudVoice?,
    /** 음성 받기 실패 후 다시 시도하기 전 기다리는 시간 (테스트에서는 0) */
    private val retryDelayMs: Long = 15_000,
) {
    private val queueLock = Mutex()
    private val dao get() = db.news()

    /** 이미 만든 레슨이 있으면 그 id (모드 상관없이 가장 최근에 들은 것) */
    suspend fun savedLessonId(url: String): Long? = dao.lessonForUrl(url)?.id

    /**
     * 기사를 듣기 레슨으로 만든다. 같은 기사·같은 방식으로 만든 게 있으면 새로 만들지 않고 그 id를 돌려준다.
     * text가 null이면 기사 본문을 인터넷에서 가져온다.
     */
    suspend fun prepare(url: String, title: String, feed: String, mode: String, text: String? = null): Long {
        val s = settings.current
        val realMode = if (s.anyConnected) mode else "ORIGINAL"
        dao.lessonFor(url, mode)?.let { return it.id }
        dao.lessonFor(url, realMode)?.let { return it.id }
        val article = text ?: news.fetchArticleText(url)
        if (article.length < 50) throw NewsException("기사 본문이 너무 짧거나 가져오지 못했어요.")
        val json = if (s.anyConnected) {
            val level = s.levelPrompt(db.tutor().usedWordCountOnce())
            llm.quickJson(Prompts.newsLesson(article.take(7000), realMode, level), 7000).toString()
        } else {
            val sentences = Sentences.split(article).take(30)
            buildJsonObject {
                put("title", title.ifBlank { sentences.firstOrNull().orEmpty().take(80) })
                putJsonArray("sentences") { sentences.forEach { sn -> addJsonObject { put("en", sn); put("ko", "") } } }
            }.toString()
        }
        val parsed = JsonText.parseObject(json)
        val count = parsed?.objs("sentences")?.count { it.str("en").isNotBlank() } ?: 0
        if (count == 0) throw NewsException("문장을 만들지 못했어요. 잠시 뒤 다시 해 주세요.")
        val lessonTitle = title.ifBlank { parsed?.str("title").orEmpty().ifBlank { "붙여넣은 글" } }
        return dao.insertLesson(NewsLessonEntity(url = url, title = lessonTitle, mode = realMode, json = json, sentenceCount = count, feed = feed))
    }

    fun sentencesOf(l: NewsLessonEntity): List<String> =
        JsonText.parseObject(l.json)?.objs("sentences").orEmpty().map { it.str("en") }.filter { it.isNotBlank() }

    /** AI 성우를 쓰고 있으면 기사 문장 음성을 모두 미리 받는다. 반환: 받아 둔 문장 수 (휴대폰 음성이면 0) */
    suspend fun downloadAudio(lessonId: Long, onProgress: suspend (done: Int, total: Int) -> Unit = { _, _ -> }): Int {
        val cloud = voice()?.takeIf { it.enabled() } ?: return 0
        val l = dao.lesson(lessonId) ?: return 0
        val sentences = sentencesOf(l)
        var ready = 0
        var lastError: Throwable? = null
        for ((i, en) in sentences.withIndex()) {
            if (cloud.isCached(en)) { ready++; onProgress(i + 1, sentences.size); continue }
            // 한도·일시 오류면 잠깐 쉬고 한 번 더
            val ok = runCatching { cloud.fetch(en) }.recoverCatching { e ->
                if (e is CancellationException) throw e
                delay(retryDelayMs); cloud.fetch(en)
            }
            ok.onSuccess { ready++ }.onFailure { lastError = it }
            if (ok.isFailure) break
            onProgress(i + 1, sentences.size)
        }
        dao.setAudio(lessonId, ready, cloud.voiceId())
        lastError?.let { if (it is CancellationException) throw it; throw NewsException("음성을 ${ready}/${sentences.size}문장만 받았어요: ${it.message}") }
        return ready
    }

    /** 지금 성우로 이 기사의 음성이 모두 받아져 있는지 */
    fun audioComplete(l: NewsLessonEntity): Boolean {
        val cloud = voice()?.takeIf { it.enabled() } ?: return false
        return l.audioVoice == cloud.voiceId() && l.sentenceCount > 0 && l.audioReady >= l.sentenceCount
    }

    /** 미리 받기 대기열에 넣는다. 이미 받은 기사는 건너뛴다(음성만 없으면 음성만 받음). 반환: 새로 넣은 개수 */
    suspend fun enqueue(items: List<NewsItem>, mode: String, withAudio: Boolean): Int {
        var added = 0
        for (n in items) {
            val cur = dao.download(n.link)
            if (cur != null && (cur.status == "QUEUED" || cur.status == "RUNNING")) continue
            val saved = dao.lessonForUrl(n.link)
            if (saved != null && (!withAudio || voice()?.enabled() != true || audioComplete(saved))) continue
            dao.putDownload(NewsDownloadEntity(url = n.link, title = n.title, feed = n.feed, mode = saved?.mode ?: mode, withAudio = withAudio,
                addedAt = System.currentTimeMillis() + added))
            added++
        }
        return added
    }

    /** 저장된 기사들의 음성만 미리 받기 */
    suspend fun enqueueAudio(lessons: List<NewsLessonEntity>): Int =
        enqueue(lessons.map { NewsItem(it.feed, it.title, it.url, "", "") }, "ORIGINAL", withAudio = true)

    /** 대기열을 끝까지 처리한다. 동시에 두 곳에서 부르면 한 곳만 처리한다 */
    suspend fun processQueue() = queueLock.withLock {
        // 앱이 꺼지며 중간에 멈춘 것은 다시 대기로
        dao.requeueRunning()
        while (true) {
            val d = dao.nextDownload() ?: break
            runOne(d)
        }
    }

    private suspend fun runOne(d: NewsDownloadEntity) {
        dao.putDownload(d.copy(status = "RUNNING", error = "", progress = 0))
        try {
            val id = prepare(d.url, d.title, d.feed, d.mode)
            dao.putDownload(d.copy(status = "RUNNING", lessonId = id, progress = 10))
            if (d.withAudio) downloadAudio(id) { done, total -> dao.setDownloadProgress(d.url, 10 + done * 90 / total.coerceAtLeast(1)) }
            dao.putDownload(d.copy(status = "DONE", lessonId = id, progress = 100, error = ""))
        } catch (e: CancellationException) {
            dao.putDownload(d.copy(status = "QUEUED", progress = 0))
            throw e
        } catch (e: Exception) {
            val lessonId = dao.lessonForUrl(d.url)?.id ?: 0
            dao.putDownload(d.copy(status = "FAILED", lessonId = lessonId, error = e.message ?: "알 수 없는 오류"))
        }
    }

    /** 예전 버전에서 만든 기사의 문장 수 채우기 */
    suspend fun backfillCounts() {
        dao.lessonsWithoutCount().forEach { l -> dao.setSentenceCount(l.id, sentencesOf(l).size.coerceAtLeast(1)) }
    }

    /** 자동 받기: 켜 둔 피드의 새 기사 중 아직 안 받은 것 count개 */
    suspend fun enqueueLatest(count: Int): Int {
        if (count <= 0) return 0
        val feeds = dao.feedsOnce().filter { it.enabled }
        val lists = feeds.map { f -> runCatching { news.fetchFeed(f.name, f.url) }.getOrDefault(emptyList()) }
        val max = lists.maxOfOrNull { it.size } ?: 0
        val mixed = (0 until max).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }.distinctBy { it.link }
        val fresh = mixed.filter { dao.lessonForUrl(it.link) == null && dao.download(it.link) == null }.take(count)
        val s = settings.current
        return enqueue(fresh, if (s.isBeginner) "EASY" else "ORIGINAL", withAudio = true)
    }
}

/** 백그라운드 미리 받기 (앱을 닫아도 이어서 받는다) */
object NewsDownloads {
    private const val WORK = "news_download"
    private const val AUTO = "news_auto_download"

    fun start(context: Context) {
        runCatching {
            val req = OneTimeWorkRequestBuilder<NewsDownloadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, req)
        }
    }

    /** 매일 새 기사 자동 받기 (와이파이 + 배터리 충분할 때). count 0이면 끔 */
    fun scheduleAuto(context: Context, count: Int) {
        runCatching {
            val wm = WorkManager.getInstance(context)
            if (count <= 0) { wm.cancelUniqueWork(AUTO); return }
            val req = PeriodicWorkRequestBuilder<NewsAutoWorker>(1, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).setRequiresBatteryNotLow(true).build())
                .build()
            wm.enqueueUniquePeriodicWork(AUTO, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}

class NewsDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext as App).container.newsLibrary.processQueue()
        return Result.success()
    }
}

class NewsAutoWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val c = (applicationContext as App).container
        c.newsLibrary.enqueueLatest(c.settings.current.newsAutoCount)
        c.newsLibrary.processQueue()
        return Result.success()
    }
}
