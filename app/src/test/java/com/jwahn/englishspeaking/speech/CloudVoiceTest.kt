package com.jwahn.englishspeaking.speech

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.jwahn.englishspeaking.data.settings.Provider
import com.jwahn.englishspeaking.data.settings.SettingsStore
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudVoiceTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val requests = mutableListOf<Pair<String, String>>()

    private fun body(r: Request) = r.body?.let { b -> Buffer().also { b.writeTo(it) }.readUtf8() }.orEmpty()

    private fun client(handler: (Request) -> Response) = OkHttpClient.Builder().addInterceptor(Interceptor { chain ->
        requests += chain.request().url.toString() to body(chain.request())
        handler(chain.request())
    }).build()

    private fun ok(r: Request, bytes: ByteArray, type: String) = Response.Builder().request(r).protocol(Protocol.HTTP_1_1)
        .code(200).message("OK").body(bytes.toResponseBody(type.toMediaType())).build()

    @Test fun openai_voice_request_cache_and_model_fallback() = runBlocking {
        val settings = SettingsStore(ctx, "voicetest1")
        settings.update { it.copy(keys = it.keys + (Provider.OPENAI to "sk-test"), voiceEngine = "OPENAI", cloudVoice = "shimmer", voiceAccent = "GB") }
        val voice = CloudVoice(ctx, settings, client { r ->
            // 새 모델이 없다고 가정하고 예전 모델로 다시 시도하는지 확인
            if (body(r).contains(CloudVoice.OPENAI_MODEL))
                Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(404).message("NF")
                    .body("model not found".toResponseBody(null)).build()
            else ok(r, byteArrayOf(1, 2, 3), "audio/mpeg")
        })
        voice.clearCache()
        assertTrue(voice.enabled())
        val f1 = voice.fetch("Hello there.")
        assertEquals(3L, f1.length())
        assertTrue(f1.name.endsWith(".mp3"))
        assertEquals(2, requests.size)
        assertEquals("https://api.openai.com/v1/audio/speech", requests[0].first)
        assertTrue(requests[1].second.contains("\"voice\":\"shimmer\"") && requests[1].second.contains("\"input\":\"Hello there.\""))
        assertTrue(requests[0].second.contains("British"))
        assertTrue(requests[1].second.contains(CloudVoice.OPENAI_FALLBACK_MODEL))
        // 같은 문장은 저장된 파일을 다시 쓴다 (요청 없음)
        val f2 = voice.fetch("Hello there.")
        assertEquals(f1.path, f2.path)
        assertEquals(2, requests.size)
    }

    @Test fun gemini_voice_pcm_becomes_wav() = runBlocking {
        val settings = SettingsStore(ctx, "voicetest2")
        settings.update { it.copy(keys = it.keys + (Provider.GEMINI to "AIza-test"), voiceEngine = "AUTO", voiceGender = "MALE", cloudVoice = "Puck", voiceAccent = "AU") }
        val pcm = ByteArray(480) { (it % 7).toByte() }
        val data = Base64.encodeToString(pcm, Base64.NO_WRAP)
        val voice = CloudVoice(ctx, settings, client { r ->
            if (r.url.encodedPath.endsWith("/models")) return@client ok(r,
                """{"models":[{"name":"models/gemini-2.5-flash"},{"name":"models/gemini-9.9-flash-tts-preview"}]}""".toByteArray(), "application/json")
            ok(r, """{"candidates":[{"content":{"parts":[{"inlineData":{"mimeType":"audio/L16;codec=pcm;rate=24000","data":"$data"}}]}}]}""".toByteArray(), "application/json")
        })
        voice.clearCache()
        val f = voice.fetch("Good morning!")
        // 쓸 수 있는 음성 모델을 먼저 조회하고 그 모델로 만든다
        assertTrue(requests[0].first.contains("/v1beta/models?"))
        assertTrue(requests[1].first.contains("gemini-9.9-flash-tts-preview:generateContent"))
        assertTrue(requests[1].second.contains("\"voiceName\":\"Puck\"") && requests[1].second.contains("AUDIO"))
        // 기본: 지시문 없이 문장만 보낸다 (지시문까지 소리 내어 읽는 문제 방지)
        assertFalse(requests[1].second.contains("Australian"))
        assertTrue(requests[1].second.contains("Good morning!"))
        val bytes = f.readBytes()
        assertEquals("RIFF", String(bytes, 0, 4))
        assertEquals("WAVE", String(bytes, 8, 4))
        assertEquals(44 + pcm.size, bytes.size)

        // 설정에서 억양 지시를 켜면 지시문을 함께 보내고, 따로 저장한다
        settings.update { it.copy(voiceStyleHint = true) }
        assertFalse(voice.isCached("Good morning!"))
        voice.fetch("Good morning!")
        assertTrue(requests.last().second.contains("Australian"))
    }

    @Test fun device_voice_or_missing_key_is_not_cloud() {
        val settings = SettingsStore(ctx, "voicetest3")
        val voice = CloudVoice(ctx, settings, OkHttpClient())
        assertFalse(voice.enabled()) // 자동: Gemini 키가 없으면 휴대폰 음성
        settings.update { it.copy(voiceEngine = "OPENAI") }
        assertFalse(voice.enabled()) // 키가 없으면 휴대폰 음성
    }

    @Test fun elevenlabs_picks_voice_by_accent_and_gender() = runBlocking {
        val settings = SettingsStore(ctx, "voicetest4")
        settings.update { it.copy(voiceKeys = it.voiceKeys + ("ELEVENLABS" to "el-key"), voiceEngine = "ELEVENLABS", voiceAccent = "GB", voiceGender = "MALE") }
        val voice = CloudVoice(ctx, settings, client { r ->
            if (r.url.encodedPath == "/v2/voices") ok(r, """{"voices":[
                {"voice_id":"us-f","labels":{"accent":"american","gender":"female"}},
                {"voice_id":"gb-m","labels":{"accent":"british","gender":"male"}}]}""".toByteArray(), "application/json")
            else ok(r, byteArrayOf(9, 9), "audio/mpeg")
        })
        voice.clearCache()
        assertTrue(voice.enabled())
        val f = voice.fetch("Good evening.")
        assertTrue(f.name.endsWith(".mp3"))
        assertTrue(requests[1].first.startsWith("https://api.elevenlabs.io/v1/text-to-speech/gb-m"))
        assertTrue(requests[1].second.contains("\"text\":\"Good evening.\""))
    }

    @Test fun google_cloud_prefers_chirp_hd_voice() = runBlocking {
        val settings = SettingsStore(ctx, "voicetest5")
        settings.update { it.copy(voiceKeys = it.voiceKeys + ("GOOGLE_TTS" to "g-key"), voiceEngine = "GOOGLE_CLOUD", voiceAccent = "AU", voiceGender = "FEMALE") }
        val audio = Base64.encodeToString(byteArrayOf(1, 2, 3, 4), Base64.NO_WRAP)
        val voice = CloudVoice(ctx, settings, client { r ->
            if (r.url.encodedPath == "/v1/voices") ok(r, """{"voices":[
                {"name":"en-AU-Standard-A","ssmlGender":"FEMALE"},
                {"name":"en-AU-Chirp3-HD-Aoede","ssmlGender":"FEMALE"},
                {"name":"en-AU-Neural2-B","ssmlGender":"MALE"}]}""".toByteArray(), "application/json")
            else ok(r, """{"audioContent":"$audio"}""".toByteArray(), "application/json")
        })
        voice.clearCache()
        val f = voice.fetch("G'day!")
        assertEquals(4L, f.length())
        assertTrue(requests[0].first.contains("languageCode=en-AU"))
        assertTrue(requests[1].first.startsWith("https://texttospeech.googleapis.com/v1/text:synthesize"))
        assertTrue(requests[1].second.contains("en-AU-Chirp3-HD-Aoede"))
    }

    @Test fun azure_uses_region_and_falls_back_to_known_voice() = runBlocking {
        val settings = SettingsStore(ctx, "voicetest6")
        settings.update { it.copy(voiceKeys = it.voiceKeys + ("AZURE" to "az-key"), voiceEngine = "AZURE", azureRegion = "eastus", voiceAccent = "IN", voiceGender = "MALE") }
        val voice = CloudVoice(ctx, settings, client { r ->
            if (r.url.encodedPath.endsWith("/voices/list"))
                Response.Builder().request(r).protocol(Protocol.HTTP_1_1).code(500).message("x").body("".toResponseBody(null)).build()
            else ok(r, byteArrayOf(5, 5, 5), "audio/mpeg")
        })
        voice.clearCache()
        voice.fetch("Namaste & hello <friend>")
        assertEquals("https://eastus.tts.speech.microsoft.com/cognitiveservices/v1", requests[1].first)
        assertTrue(requests[1].second.contains("en-IN-PrabhatNeural"))
        assertTrue(requests[1].second.contains("&amp;") && requests[1].second.contains("&lt;friend&gt;"))
    }
}
