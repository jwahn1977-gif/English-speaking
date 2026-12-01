package com.jwahn.englishspeaking.news

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.jwahn.englishspeaking.data.db.AppDatabase
import com.jwahn.englishspeaking.data.llm.LlmClient
import com.jwahn.englishspeaking.data.news.NewsFetcher
import com.jwahn.englishspeaking.data.news.NewsItem
import com.jwahn.englishspeaking.data.settings.Provider
import com.jwahn.englishspeaking.data.settings.SettingsStore
import com.jwahn.englishspeaking.speech.CloudVoice
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.CopyOnWriteArrayList

/** 뉴스 보관함: 한 번 만든 기사 재사용, 여러 기사 미리 받기(대기열), 음성 미리 받기, 자동 받기 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NewsLibraryTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val calls = CopyOnWriteArrayList<String>()
    @Volatile private var ttsFails = false

    private val lessonJson = """{"title":"Park opens","title_ko":"공원 개장","summary_ko":"요약",
        "sentences":[{"en":"The city opened a park.","ko":"시가 공원을 열었다."},{"en":"Families came.","ko":"가족들이 왔다."}],
        "words":[],"patterns":[],"questions":[]}"""
    private val article = "<html><body><article><p>" + "The city opened a new park on Monday and many families came. ".repeat(4) + "</p></article></body></html>"
    private val rss = """<?xml version="1.0"?><rss version="2.0"><channel><title>T</title>
        <item><title>A</title><link>https://example.com/a</link><description>d</description><pubDate>p</pubDate></item>
        <item><title>B</title><link>https://example.com/b</link><description>d</description><pubDate>p</pubDate></item>
        <item><title>C</title><link>https://example.com/c</link><description>d</description><pubDate>p</pubDate></item>
        </channel></rss>"""

    private fun ok(r: Request, body: String, type: String) = Response.Builder().request(r).protocol(Protocol.HTTP_1_1)
        .code(200).message("OK").body(body.toResponseBody(type.toMediaType())).build()
    private fun fail(r: Request, code: Int) = Response.Builder().request(r).protocol(Protocol.HTTP_1_1)
        .code(code).message("x").body("err".toResponseBody(null)).build()

    private val http = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        val r = chain.request(); val url = r.url
        calls += url.host + url.encodedPath
        when {
            url.host == "api.anthropic.com" -> ok(r, buildJsonObject {
                put("stop_reason", "end_turn")
                put("content", buildJsonArray { addJsonObject { put("type", "text"); put("text", lessonJson) } })
            }.toString(), "application/json")
            url.host == "generativelanguage.googleapis.com" && url.encodedPath.endsWith("/models") ->
                ok(r, """{"models":[{"name":"models/gemini-9-flash-tts-preview"}]}""", "application/json")
            url.host == "generativelanguage.googleapis.com" -> if (ttsFails) fail(r, 429) else ok(r,
                """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"audio/L16;rate=24000","data":"${Base64.encodeToString(ByteArray(48), Base64.NO_WRAP)}"}}]}}]}""",
                "application/json")
            url.host == "feeds.test" -> ok(r, rss, "application/xml")
            url.encodedPath == "/broken" -> fail(r, 404)
            url.host == "example.com" -> ok(r, article, "text/html")
            else -> fail(r, 404)
        }
    }).build()

    private fun setup(name: String, voice: Boolean = true): Triple<AppDatabase, NewsLibrary, CloudVoice> {
        val settings = SettingsStore(ctx, name)
        settings.update {
            it.copy(keys = it.keys + (Provider.CLAUDE to "sk-ant-test") + (Provider.GEMINI to "AIza-test"),
                defaultProvider = Provider.CLAUDE, voiceEngine = if (voice) "GEMINI" else "DEVICE")
        }
        val db = AppDatabase.create(ctx, name)
        val cloud = CloudVoice(ctx, settings, http).also { it.clearCache() }
        val lib = NewsLibrary(db, NewsFetcher(http), LlmClient(settings, http), settings, { cloud }, retryDelayMs = 0)
        return Triple(db, lib, cloud)
    }

    private fun aiCalls() = calls.count { it.startsWith("api.anthropic.com") }

    @Test fun prepared_article_is_reused_without_new_ai_call() = runBlocking {
        val (db, lib, _) = setup("lib1", voice = false)
        val id = lib.prepare("https://example.com/a", "A", "BBC", "ORIGINAL")
        assertEquals(1, aiCalls())
        assertEquals(id, lib.prepare("https://example.com/a", "A", "BBC", "ORIGINAL"))
        assertEquals(1, aiCalls())
        assertEquals(id, lib.savedLessonId("https://example.com/a"))
        val l = db.news().lesson(id)!!
        assertEquals(2, l.sentenceCount); assertEquals("BBC", l.feed); assertEquals(0L, l.lastOpenedAt)
        db.close()
    }

    @Test fun batch_download_builds_lessons_and_audio_and_records_failures() = runBlocking {
        val (db, lib, cloud) = setup("lib2")
        val items = listOf(
            NewsItem("BBC", "A", "https://example.com/a", "", ""),
            NewsItem("BBC", "Broken", "https://example.com/broken", "", ""),
        )
        assertEquals(2, lib.enqueue(items, "ORIGINAL", withAudio = true))
        // 받는 중이면 다시 넣지 않는다
        assertEquals(0, lib.enqueue(items, "ORIGINAL", withAudio = true))
        lib.processQueue()
        val d = db.news().downloads().first().associateBy { it.url }
        assertEquals("DONE", d.getValue("https://example.com/a").status)
        assertEquals("FAILED", d.getValue("https://example.com/broken").status)
        assertTrue(d.getValue("https://example.com/broken").error.isNotBlank())
        // 기사 레슨 + 문장 음성 2개가 모두 저장됨 → 다음에는 인터넷 없이 바로
        val l = db.news().lesson(d.getValue("https://example.com/a").lessonId)!!
        assertTrue(lib.audioComplete(l))
        assertTrue(cloud.isCached("The city opened a park.") && cloud.isCached("Families came."))
        // 이미 다 받은 기사는 다시 넣지 않는다
        assertEquals(0, lib.enqueue(items.take(1), "ORIGINAL", withAudio = true))
        // 실패한 것 다시 받기
        assertEquals(1, db.news().retryFailed())
        assertEquals(1, db.news().pendingDownloadCount())
        db.close()
    }

    @Test fun audio_failure_keeps_lesson_and_can_resume() = runBlocking {
        val (db, lib, cloud) = setup("lib3")
        ttsFails = true
        lib.enqueue(listOf(NewsItem("BBC", "A", "https://example.com/a", "", "")), "ORIGINAL", withAudio = true)
        lib.processQueue()
        val d = db.news().download("https://example.com/a")!!
        assertEquals("FAILED", d.status)
        assertTrue(d.error, d.error.contains("0/2"))
        // 레슨은 저장돼 있어서 바로 들을 수 있다
        val l = db.news().lessonForUrl("https://example.com/a")!!
        assertFalse(lib.audioComplete(l))
        // 한도가 풀린 뒤 음성만 이어 받기 (AI는 다시 부르지 않음)
        ttsFails = false
        val before = aiCalls()
        assertEquals(1, lib.enqueueAudio(listOf(l)))
        lib.processQueue()
        assertEquals(before, aiCalls())
        assertTrue(lib.audioComplete(db.news().lesson(l.id)!!))
        assertTrue(cloud.isCached("Families came."))
        db.close()
    }

    @Test fun auto_download_picks_new_articles_only() = runBlocking {
        val (db, lib, _) = setup("lib4", voice = false)
        db.news().insertFeed(com.jwahn.englishspeaking.data.db.NewsFeedEntity(name = "Test", url = "https://feeds.test/rss"))
        lib.prepare("https://example.com/a", "A", "Test", "ORIGINAL")
        assertEquals(2, lib.enqueueLatest(2))
        val queued = db.news().downloads().first().map { it.url }
        assertEquals(listOf("https://example.com/b", "https://example.com/c"), queued)
        assertEquals(0, lib.enqueueLatest(0))
        lib.processQueue()
        assertEquals(0, db.news().pendingDownloadCount())
        assertNull(db.news().lessonForUrl("https://example.com/zzz"))
        assertEquals(3, db.news().allLessons().first().size)
        db.close()
    }
}
