package com.jwahn.englishspeaking.speech

import android.content.Context
import android.util.Base64
import com.jwahn.englishspeaking.data.settings.Provider
import com.jwahn.englishspeaking.data.settings.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.Locale

/** 성우 나라(억양) */
enum class Accent(val label: String, val flag: String, val locale: Locale, val promptName: String) {
    US("미국", "🇺🇸", Locale.US, "American"),
    GB("영국", "🇬🇧", Locale.UK, "British"),
    AU("호주", "🇦🇺", Locale("en", "AU"), "Australian"),
    IN("인도", "🇮🇳", Locale("en", "IN"), "Indian");

    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } ?: US }
}

enum class Gender(val label: String, val emoji: String) {
    FEMALE("여성", "👩"), MALE("남성", "👨");
    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } ?: FEMALE }
}

/** 읽어 주는 목소리 엔진과 성우 목록 (성우 id, 설명, 성별) */
enum class VoiceEngine(val label: String, val needs: Provider?, val voices: List<Triple<String, String, Gender>>) {
    DEVICE("휴대폰 음성", null, emptyList()),
    GEMINI(
        "Gemini 성우 (추천)", Provider.GEMINI,
        listOf(
            Triple("Kore", "또렷한", Gender.FEMALE), Triple("Aoede", "산뜻한", Gender.FEMALE),
            Triple("Leda", "젊은", Gender.FEMALE), Triple("Zephyr", "밝은", Gender.FEMALE),
            Triple("Puck", "경쾌한", Gender.MALE), Triple("Charon", "차분한", Gender.MALE),
            Triple("Orus", "단단한", Gender.MALE), Triple("Fenrir", "활기찬", Gender.MALE),
        ),
    ),
    OPENAI(
        "OpenAI 성우 (2027.1.6 종료 예정)", Provider.OPENAI,
        listOf(
            Triple("nova", "밝은", Gender.FEMALE), Triple("shimmer", "부드러운", Gender.FEMALE),
            Triple("coral", "따뜻한", Gender.FEMALE),
            Triple("onyx", "낮은", Gender.MALE), Triple("echo", "차분한", Gender.MALE), Triple("ash", "또렷한", Gender.MALE),
        ),
    );

    /** 그 성별의 기본 성우 (확인된 이름) */
    fun defaultVoice(g: Gender): String = when (this) {
        GEMINI -> if (g == Gender.FEMALE) "Kore" else "Puck"
        OPENAI -> if (g == Gender.FEMALE) "nova" else "onyx"
        DEVICE -> ""
    }

    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } ?: DEVICE }
}

/** 한 번 읽기에 쓸 성우 (나라·성별·성우 이름). 비우면 설정값 */
data class VoiceSpec(val accent: Accent? = null, val gender: Gender? = null, val voice: String? = null)

class VoiceException(message: String) : Exception(message)

/**
 * AI 성우 음성. 연결해 둔 Gemini(추천) 또는 OpenAI API 키를 쓴다.
 * 한 번 받은 음성은 폰에 저장해 다시 쓰므로, 같은 문장은 요금·인터넷 없이 바로 재생된다.
 */
class CloudVoice(context: Context, private val settings: SettingsStore, private val http: OkHttpClient) {

    private val dir = File(context.cacheDir, "voice").apply { mkdirs() }
    private val json = Json { ignoreUnknownKeys = true }

    /** 내 키로 쓸 수 있는 Gemini 음성 모델 (처음 한 번 조회해서 기억) */
    @Volatile private var geminiModel: String? = null

    companion object {
        const val OPENAI_MODEL = "gpt-4o-mini-tts"
        const val OPENAI_FALLBACK_MODEL = "tts-1"
        /** 모델 목록 조회가 안 될 때 차례로 시도하는 이름 */
        val GEMINI_TTS_FALLBACKS = listOf("gemini-3.1-flash-tts-preview", "gemini-2.5-flash-preview-tts")
        private const val MAX_CACHE_BYTES = 200L * 1024 * 1024

        /** Gemini가 주는 PCM(16bit, mono)을 재생 가능한 WAV로 감싼다 */
        fun pcmToWav(pcm: ByteArray, sampleRate: Int = 24000, channels: Int = 1, bits: Int = 16): ByteArray {
            val byteRate = sampleRate * channels * bits / 8
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray()); putInt(36 + pcm.size); put("WAVE".toByteArray())
                put("fmt ".toByteArray()); putInt(16); putShort(1); putShort(channels.toShort())
                putInt(sampleRate); putInt(byteRate); putShort((channels * bits / 8).toShort()); putShort(bits.toShort())
                put("data".toByteArray()); putInt(pcm.size)
            }.array()
            return header + pcm
        }

        fun cacheKey(engine: VoiceEngine, voice: String, accent: Accent, text: String): String =
            MessageDigest.getInstance("SHA-256").digest("${engine.name}|$voice|${accent.name}|${text.trim()}".toByteArray())
                .joinToString("") { "%02x".format(it) }.take(40)

        /** 모델 목록에서 음성(TTS) 모델 고르기: flash 우선, 버전 높은 것 */
        fun pickTtsModel(names: List<String>): String? = names
            .filter { it.contains("tts") }
            .sortedWith(compareByDescending<String> { it.contains("flash") }.thenByDescending { versionOf(it) }.thenBy { it.contains("preview") })
            .firstOrNull()

        private fun versionOf(name: String): Double =
            Regex("gemini-(\\d+(?:\\.\\d+)?)").find(name)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0

        /** 억양 지시 + 읽을 문장 (Gemini는 자연어로 억양·속도를 지시할 수 있다) */
        fun geminiPrompt(accent: Accent, text: String) =
            "Read aloud in a natural, warm ${accent.promptName} English accent, clearly, like a friendly teacher: $text"
    }

    /** 실제로 쓸 엔진 (AUTO: Gemini 키가 있으면 Gemini 성우) */
    fun engine(): VoiceEngine {
        val s = settings.current
        if (s.voiceEngine == "AUTO") return if (s.hasKey(Provider.GEMINI)) VoiceEngine.GEMINI else VoiceEngine.DEVICE
        return VoiceEngine.of(s.voiceEngine)
    }

    /** 지금 설정으로 AI 성우를 쓸 수 있는지 */
    fun enabled(): Boolean {
        val engine = engine()
        return engine != VoiceEngine.DEVICE && engine.needs != null && settings.current.hasKey(engine.needs)
    }

    /** 설정 + 이번 요청을 합친 실제 성우 */
    fun resolve(spec: VoiceSpec?): Triple<VoiceEngine, String, Accent> {
        val s = settings.current
        val engine = engine()
        val accent = spec?.accent ?: Accent.of(s.voiceAccent)
        val gender = spec?.gender ?: Gender.of(s.voiceGender)
        val chosen = spec?.voice ?: s.cloudVoice
        val voice = engine.voices.firstOrNull { it.first == chosen && it.third == gender }?.first ?: engine.defaultVoice(gender)
        return Triple(engine, voice, accent)
    }

    /** 문장 음성 파일을 돌려준다 (저장된 게 있으면 그대로) */
    suspend fun fetch(text: String, spec: VoiceSpec? = null): File = withContext(Dispatchers.IO) {
        val s = settings.current
        val (engine, voice, accent) = resolve(spec)
        val provider = engine.needs ?: throw VoiceException("휴대폰 음성을 쓰는 중이에요.")
        val key = s.key(provider).ifBlank { throw VoiceException("${provider.label} 키가 필요해요.") }
        val ext = if (engine == VoiceEngine.OPENAI) "mp3" else "wav"
        val file = File(dir, cacheKey(engine, voice, accent, text) + "." + ext)
        if (file.exists() && file.length() > 0) { file.setLastModified(System.currentTimeMillis()); return@withContext file }
        val bytes = when (engine) {
            VoiceEngine.OPENAI -> openai(key, voice, accent, text)
            VoiceEngine.GEMINI -> gemini(key, voice, accent, text)
            VoiceEngine.DEVICE -> throw VoiceException("휴대폰 음성을 쓰는 중이에요.")
        }
        val tmp = File(dir, file.name + ".tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(file)
        prune()
        file
    }

    private class HttpFail(val code: Int, msg: String) : Exception(msg)

    private fun call(req: Request): ByteArray {
        val resp = try { http.newCall(req).execute() } catch (e: java.io.IOException) {
            throw VoiceException("네트워크 오류: ${e.message}")
        }
        resp.use {
            val body = it.body?.bytes() ?: ByteArray(0)
            if (!it.isSuccessful) throw HttpFail(it.code, "음성 만들기 실패 (${it.code}) ${String(body).take(150)}")
            return body
        }
    }

    private fun openai(key: String, voice: String, accent: Accent, text: String): ByteArray {
        fun req(model: String, withInstructions: Boolean) = Request.Builder().url("https://api.openai.com/v1/audio/speech")
            .header("Authorization", "Bearer $key")
            .post(buildJsonObject {
                put("model", model); put("voice", voice); put("input", text); put("response_format", "mp3")
                if (withInstructions) put("instructions", "Speak with a natural ${accent.promptName} English accent, warm and clear, at a calm teaching pace.")
            }.toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try {
            call(req(OPENAI_MODEL, true))
        } catch (e: HttpFail) {
            // 새 모델을 못 쓰면 예전 모델(억양 지시 없음, 기본 성우)로 한 번 더
            if (e.code == 400 || e.code == 404) {
                val classic = if (voice in listOf("nova", "shimmer", "onyx", "echo", "alloy", "fable")) voice else "nova"
                try { call(Request.Builder().url("https://api.openai.com/v1/audio/speech")
                    .header("Authorization", "Bearer $key")
                    .post(buildJsonObject {
                        put("model", OPENAI_FALLBACK_MODEL); put("voice", classic); put("input", text); put("response_format", "mp3")
                    }.toString().toRequestBody("application/json".toMediaType())).build())
                } catch (e2: HttpFail) { throw VoiceException(e2.message ?: "음성 만들기 실패") }
            } else throw VoiceException(e.message ?: "음성 만들기 실패")
        }
    }

    /** 내 키로 쓸 수 있는 음성 모델을 조회 (실패하면 알려진 이름 차례로) */
    private fun geminiModels(key: String): List<String> {
        geminiModel?.let { return listOf(it) }
        val found = runCatching {
            val req = Request.Builder().url("https://generativelanguage.googleapis.com/v1beta/models?pageSize=200")
                .header("x-goog-api-key", key).build()
            val root = json.parseToJsonElement(String(call(req))).jsonObject
            val names = root["models"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.contentOrNull?.removePrefix("models/") }.orEmpty()
            pickTtsModel(names)
        }.getOrNull()
        return (listOfNotNull(found) + GEMINI_TTS_FALLBACKS).distinct()
    }

    private fun gemini(key: String, voice: String, accent: Accent, text: String): ByteArray {
        var lastError: Exception? = null
        for (model in geminiModels(key)) {
            for (v in listOf(voice, if (voice in listOf("Kore", "Aoede", "Leda", "Zephyr")) "Kore" else "Puck").distinct()) {
                try {
                    val bytes = geminiOnce(key, model, v, accent, text)
                    geminiModel = model
                    return bytes
                } catch (e: HttpFail) {
                    lastError = e
                    if (e.code == 404) { geminiModel = null; break } // 다음 모델
                    if (e.code != 400) throw VoiceException(e.message ?: "음성 만들기 실패") // 400: 성우 이름 문제 → 기본 성우로
                }
            }
        }
        throw VoiceException(lastError?.message ?: "Gemini 음성 모델을 찾지 못했어요.")
    }

    private fun geminiOnce(key: String, model: String, voice: String, accent: Accent, text: String): ByteArray {
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject { putJsonArray("parts") { addJsonObject { put("text", geminiPrompt(accent, text)) } } }
            }
            putJsonObject("generationConfig") {
                putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
                putJsonObject("speechConfig") {
                    putJsonObject("voiceConfig") { putJsonObject("prebuiltVoiceConfig") { put("voiceName", voice) } }
                }
            }
        }
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", key)
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        val root = json.parseToJsonElement(String(call(req))).jsonObject
        val part = root["candidates"]?.jsonArray?.firstOrNull()?.jsonObject
            ?.get("content")?.jsonObject?.get("parts")?.jsonArray
            ?.firstOrNull { it.jsonObject["inlineData"] != null }?.jsonObject?.get("inlineData")?.jsonObject
            ?: throw VoiceException("Gemini가 음성을 돌려주지 않았어요.")
        val data = part["data"]?.jsonPrimitive?.contentOrNull ?: throw VoiceException("음성 데이터가 비어 있어요.")
        val mime = part["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val rate = Regex("rate=(\\d+)").find(mime)?.groupValues?.get(1)?.toIntOrNull() ?: 24000
        return pcmToWav(Base64.decode(data, Base64.DEFAULT), rate)
    }

    /** 저장된 음성이 너무 많아지면 오래된 것부터 지운다 */
    private fun prune() {
        val files = dir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_CACHE_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { f ->
            if (total <= MAX_CACHE_BYTES * 8 / 10) return
            total -= f.length(); f.delete()
        }
    }

    fun cacheSizeBytes(): Long = dir.listFiles()?.sumOf { it.length() } ?: 0L
    fun clearCache() { dir.listFiles()?.forEach { it.delete() } }
}


/** AI 튜터 역할(페르소나)에서 성별 추정: 대화 상대 목소리를 역할에 맞춘다 */
object PersonaVoice {
    private val female = setOf(
        "mia", "grace", "sophie", "emma", "olivia", "laura", "ava", "lily", "anna", "sarah", "emily", "kate", "jane",
        "lucy", "chloe", "ella", "amy", "julia", "rachel", "jessica", "hannah", "sofia", "zoe", "nina", "maria",
    )
    private val male = setOf(
        "leo", "daniel", "jake", "ryan", "chris", "sam", "tom", "james", "john", "mike", "david", "alex", "ben",
        "max", "noah", "liam", "ethan", "jack", "henry", "paul", "mark", "peter", "kevin", "lee", "patel", "carter_m",
    )

    fun genderOf(persona: String): Gender? {
        val p = persona.lowercase()
        if (Regex("\\b(ms|mrs|miss|madam|woman|girl|lady|mother|mom|grandma|aunt)\\b").containsMatchIn(p)) return Gender.FEMALE
        if (Regex("\\b(mr|sir|man|boy|father|dad|grandpa|uncle)\\b").containsMatchIn(p)) return Gender.MALE
        val name = Regex("named\\s+(?:dr\\.?\\s+|professor\\s+)?([a-z]+)").find(p)?.groupValues?.get(1)
        return when (name) { in female -> Gender.FEMALE; in male -> Gender.MALE; else -> null }
    }
}
