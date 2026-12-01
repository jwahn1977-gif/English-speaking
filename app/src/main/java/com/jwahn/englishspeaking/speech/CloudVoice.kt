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
/**
 * keyId: 필요한 키 (GEMINI·OPENAI는 AI 연결 키를 같이 쓰고, 나머지는 음성 전용 키)
 * voices가 비어 있으면 나라·성별에 맞는 성우를 서비스의 목록에서 자동으로 고른다
 */
enum class VoiceEngine(val label: String, val keyId: String?, val voices: List<Triple<String, String, Gender>>) {
    DEVICE("휴대폰 음성", null, emptyList()),
    GEMINI(
        "Gemini 성우 (추천)", "GEMINI",
        listOf(
            Triple("Kore", "또렷한", Gender.FEMALE), Triple("Aoede", "산뜻한", Gender.FEMALE),
            Triple("Leda", "젊은", Gender.FEMALE), Triple("Zephyr", "밝은", Gender.FEMALE),
            Triple("Puck", "경쾌한", Gender.MALE), Triple("Charon", "차분한", Gender.MALE),
            Triple("Orus", "단단한", Gender.MALE), Triple("Fenrir", "활기찬", Gender.MALE),
        ),
    ),
    OPENAI(
        "OpenAI 성우 (2027.1.6 종료 예정)", "OPENAI",
        listOf(
            Triple("nova", "밝은", Gender.FEMALE), Triple("shimmer", "부드러운", Gender.FEMALE),
            Triple("coral", "따뜻한", Gender.FEMALE),
            Triple("onyx", "낮은", Gender.MALE), Triple("echo", "차분한", Gender.MALE), Triple("ash", "또렷한", Gender.MALE),
        ),
    ),
    ELEVENLABS("ElevenLabs (최고 음질·유료)", "ELEVENLABS", emptyList()),
    GOOGLE_CLOUD("Google Cloud 음성", "GOOGLE_TTS", emptyList()),
    AZURE("Azure 음성", "AZURE", emptyList());

    /** 키 이름 (안내용) */
    val keyLabel: String get() = when (keyId) {
        "GEMINI" -> "Gemini"; "OPENAI" -> "OpenAI"; "ELEVENLABS" -> "ElevenLabs"; "GOOGLE_TTS" -> "Google Cloud"; "AZURE" -> "Azure"; else -> ""
    }

    /** 그 성별의 기본 성우 (확인된 이름) */
    fun defaultVoice(g: Gender): String = when (this) {
        GEMINI -> if (g == Gender.FEMALE) "Kore" else "Puck"
        OPENAI -> if (g == Gender.FEMALE) "nova" else "onyx"
        else -> ""
    }

    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } ?: DEVICE }
}

/** 한 번 읽기에 쓸 성우 (나라·성별·성우 이름). 비우면 설정값 */
data class VoiceSpec(val accent: Accent? = null, val gender: Gender? = null, val voice: String? = null)

/** 여러 나라 억양 섞어 듣기: 문장마다 나라와 성별을 바꿔 가며 읽는다 */
object VoiceMix {
    fun at(index: Int): VoiceSpec {
        val i = index.coerceAtLeast(0)
        val accent = Accent.entries[i % Accent.entries.size]
        // 미국 여 → 영국 남 → 호주 여 → 인도 남 → 미국 남 → 영국 여 …
        val gender = if ((i % 2 + i / Accent.entries.size) % 2 == 0) Gender.FEMALE else Gender.MALE
        return VoiceSpec(accent = accent, gender = gender)
    }
}

class VoiceException(message: String) : Exception(message)

/**
 * AI 성우 음성. 연결해 둔 Gemini(추천) 또는 OpenAI API 키를 쓴다.
 * 한 번 받은 음성은 폰에 저장해 다시 쓰므로, 같은 문장은 요금·인터넷 없이 바로 재생된다.
 */
class CloudVoice(context: Context, private val settings: SettingsStore, private val http: OkHttpClient) {

    /** 받은 음성은 앱 저장 공간에 둔다 (캐시 폴더는 폰이 공간이 부족하면 지워 버림). 예전 위치에 있던 음성은 옮겨 온다 */
    private val dir = File(context.filesDir, "voice").also { d ->
        val old = File(context.cacheDir, "voice")
        if (!d.exists() && old.isDirectory) runCatching { old.renameTo(d) }
        d.mkdirs()
    }
    private val json = Json { ignoreUnknownKeys = true }

    /** 내 키로 쓸 수 있는 Gemini 음성 모델 (처음 한 번 조회해서 기억) */
    @Volatile private var geminiModel: String? = null

    companion object {
        const val OPENAI_MODEL = "gpt-4o-mini-tts"
        const val OPENAI_FALLBACK_MODEL = "tts-1"
        /** 모델 목록 조회가 안 될 때 차례로 시도하는 이름 */
        val GEMINI_TTS_FALLBACKS = listOf("gemini-3.1-flash-tts-preview", "gemini-2.5-flash-preview-tts")
        private const val MAX_CACHE_BYTES = 500L * 1024 * 1024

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

        /** 서비스 키 (GEMINI·OPENAI는 AI 연결 키 공유) */
        fun keyFor(engine: VoiceEngine, s: com.jwahn.englishspeaking.data.settings.AppSettings): String = when (engine.keyId) {
            null -> ""
            "GEMINI" -> s.key(Provider.GEMINI)
            "OPENAI" -> s.key(Provider.OPENAI)
            else -> s.voiceKey(engine.keyId)
        }

        data class ElevenVoice(val id: String, val accent: String, val gender: String)
        const val ELEVEN_FALLBACK_FEMALE = "21m00Tcm4TlvDq8ikWAM" // Rachel (American, female)
        const val ELEVEN_FALLBACK_MALE = "JBFqnCBsd6RMkjVDRZzb"   // George

        fun pickElevenVoice(voices: List<ElevenVoice>, accent: Accent, gender: Gender): String? {
            val g = gender.name.lowercase()
            val a = accent.promptName.lowercase()
            return (voices.firstOrNull { it.gender.equals(g, true) && it.accent.lowercase().contains(a) }
                ?: voices.firstOrNull { it.gender.equals(g, true) })?.id?.takeIf { it.isNotBlank() }
        }

        /** 이름 우선순위: Chirp3-HD > Chirp-HD > Neural2 > Studio > WaveNet */
        fun pickGoogleVoice(voices: List<Pair<String, String>>, gender: Gender): String? {
            val rank = listOf("Chirp3-HD", "Chirp-HD", "Neural2", "Studio", "Wavenet")
            return voices.filter { it.second.equals(gender.name, true) }
                .sortedBy { v -> rank.indexOfFirst { v.first.contains(it, true) }.let { if (it < 0) 99 else it } }
                .firstOrNull()?.first
        }

        fun pickAzureVoice(voices: List<Triple<String, String, String>>, locale: String, gender: Gender): String? =
            voices.filter { it.second.equals(locale, true) && it.third.equals(gender.name, true) && it.first.endsWith("Neural") }
                .sortedBy { it.first.contains("Multilingual") }.firstOrNull()?.first

        val AZURE_DEFAULTS = mapOf(
            "USFEMALE" to "en-US-JennyNeural", "USMALE" to "en-US-GuyNeural",
            "GBFEMALE" to "en-GB-SoniaNeural", "GBMALE" to "en-GB-RyanNeural",
            "AUFEMALE" to "en-AU-NatashaNeural", "AUMALE" to "en-AU-WilliamNeural",
            "INFEMALE" to "en-IN-NeerjaNeural", "INMALE" to "en-IN-PrabhatNeural",
        )

        fun escapeXml(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;")

        /**
         * Gemini에 보낼 글. styled가 꺼져 있으면 문장만 보낸다.
         * (지시문을 같이 보내면 Gemini가 가끔 지시문까지 소리 내어 읽는다)
         */
        fun geminiPrompt(accent: Accent, text: String, styled: Boolean = false) =
            if (!styled) text.trim()
            else "Say the following in a warm, clear ${accent.promptName} English accent. Speak only the quoted text.\n\"${text.trim()}\""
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
        return engine != VoiceEngine.DEVICE && keyFor(engine, settings.current).isNotBlank()
    }

    /** 설정 + 이번 요청을 합친 실제 성우 */
    fun resolve(spec: VoiceSpec?): Triple<VoiceEngine, String, Accent> {
        val s = settings.current
        val engine = engine()
        val accent = spec?.accent ?: Accent.of(s.voiceAccent)
        val gender = spec?.gender ?: Gender.of(s.voiceGender)
        val chosen = spec?.voice ?: s.cloudVoice
        val voice = if (engine.voices.isEmpty()) "auto-${gender.name}" // 서비스 목록에서 자동 선택
        else engine.voices.firstOrNull { it.first == chosen && it.third == gender }?.first ?: engine.defaultVoice(gender)
        return Triple(engine, voice, accent)
    }

    /** 지금 설정의 성우를 나타내는 문자열 (미리 받은 음성이 지금 성우 것인지 비교용) */
    fun voiceId(spec: VoiceSpec? = null): String {
        val (engine, voice, accent) = resolve(spec)
        return if (engine == VoiceEngine.DEVICE) "" else "${engine.name}|$voice|${accent.name}"
    }

    /** Gemini 지시문 사용 여부 */
    private fun styled(): Boolean = settings.current.voiceStyleHint

    /**
     * 문장 음성 파일 위치. Gemini는 지시문 사용 여부를 이름에 넣어,
     * 예전에 지시문까지 읽어 버린 음성은 다시 쓰지 않는다.
     */
    private fun fileFor(engine: VoiceEngine, voice: String, accent: Accent, text: String): File {
        val tag = if (engine == VoiceEngine.GEMINI) (if (styled()) "|style2" else "|plain") else ""
        val ext = if (engine == VoiceEngine.GEMINI) "wav" else "mp3"
        return File(dir, cacheKey(engine, voice + tag, accent, text) + "." + ext)
    }

    /** 이 문장의 음성이 이미 폰에 있는지 (인터넷·요금 없이 바로 재생 가능) */
    fun isCached(text: String, spec: VoiceSpec? = null): Boolean {
        val (engine, voice, accent) = resolve(spec)
        if (engine == VoiceEngine.DEVICE) return false
        return fileFor(engine, voice, accent, text).let { it.exists() && it.length() > 0 }
    }

    /** 문장 음성 파일을 돌려준다 (저장된 게 있으면 그대로) */
    suspend fun fetch(text: String, spec: VoiceSpec? = null): File = withContext(Dispatchers.IO) {
        val s = settings.current
        val (engine, voice, accent) = resolve(spec)
        if (engine == VoiceEngine.DEVICE) throw VoiceException("휴대폰 음성을 쓰는 중이에요.")
        val key = keyFor(engine, s).ifBlank { throw VoiceException("${engine.keyLabel} 키가 필요해요.") }
        val gender = spec?.gender ?: Gender.of(s.voiceGender)
        val file = fileFor(engine, voice, accent, text)
        if (file.exists() && file.length() > 0) { file.setLastModified(System.currentTimeMillis()); return@withContext file }
        val bytes = when (engine) {
            VoiceEngine.OPENAI -> openai(key, voice, accent, text)
            VoiceEngine.GEMINI -> gemini(key, voice, accent, text, styled())
            VoiceEngine.ELEVENLABS -> elevenlabs(key, accent, gender, text)
            VoiceEngine.GOOGLE_CLOUD -> googleCloud(key, accent, gender, text)
            VoiceEngine.AZURE -> azure(key, s.azureRegion, accent, gender, text)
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

    private fun gemini(key: String, voice: String, accent: Accent, text: String, styled: Boolean): ByteArray {
        var lastError: Exception? = null
        for (model in geminiModels(key)) {
            for (v in listOf(voice, if (voice in listOf("Kore", "Aoede", "Leda", "Zephyr")) "Kore" else "Puck").distinct()) {
                try {
                    val bytes = geminiOnce(key, model, v, accent, text, styled)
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

    private fun geminiOnce(key: String, model: String, voice: String, accent: Accent, text: String, styled: Boolean): ByteArray {
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject { putJsonArray("parts") { addJsonObject { put("text", geminiPrompt(accent, text, styled)) } } }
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

    // ---------------- 사용자 선택 음성 서비스 ----------------

    /** 서비스별로 고른 성우 기억 (엔진|나라|성별 → 성우 id) */
    private val picked = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun pickOnce(engineKey: String, load: () -> String?): String? =
        picked[engineKey] ?: load()?.also { picked[engineKey] = it }

    /** ElevenLabs: 내 계정 성우 중 억양·성별 태그가 맞는 성우 */
    private fun elevenlabs(key: String, accent: Accent, gender: Gender, text: String): ByteArray {
        val voiceId = pickOnce("EL|${accent.name}|${gender.name}") {
            runCatching {
                val req = Request.Builder().url("https://api.elevenlabs.io/v2/voices?page_size=100").header("xi-api-key", key).build()
                val voices = json.parseToJsonElement(String(call(req))).jsonObject["voices"]?.jsonArray.orEmpty().map { it.jsonObject }
                pickElevenVoice(voices.map { v ->
                    val labels = v["labels"] as? kotlinx.serialization.json.JsonObject
                    ElevenVoice(
                        v["voice_id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        labels?.get("accent")?.jsonPrimitive?.contentOrNull.orEmpty(),
                        labels?.get("gender")?.jsonPrimitive?.contentOrNull.orEmpty(),
                    )
                }, accent, gender)
            }.getOrNull()
        } ?: if (gender == Gender.FEMALE) ELEVEN_FALLBACK_FEMALE else ELEVEN_FALLBACK_MALE
        val req = Request.Builder()
            .url("https://api.elevenlabs.io/v1/text-to-speech/$voiceId?output_format=mp3_44100_128")
            .header("xi-api-key", key)
            .post(buildJsonObject { put("text", text); put("model_id", "eleven_multilingual_v2") }
                .toString().toRequestBody("application/json".toMediaType()))
            .build()
        return try { call(req) } catch (e: HttpFail) {
            picked.remove("EL|${accent.name}|${gender.name}")
            throw VoiceException(e.message ?: "ElevenLabs 음성 만들기 실패")
        }
    }

    /** Google Cloud: 그 나라 음성 중 Chirp3-HD > Neural2 > WaveNet 순서로 */
    private fun googleCloud(key: String, accent: Accent, gender: Gender, text: String): ByteArray {
        val lang = accent.locale.toLanguageTag() // en-US, en-GB ...
        val name = pickOnce("GC|${accent.name}|${gender.name}") {
            runCatching {
                val req = Request.Builder().url("https://texttospeech.googleapis.com/v1/voices?languageCode=$lang&key=$key").build()
                val voices = json.parseToJsonElement(String(call(req))).jsonObject["voices"]?.jsonArray.orEmpty().map { it.jsonObject }
                pickGoogleVoice(voices.map { v ->
                    (v["name"]?.jsonPrimitive?.contentOrNull.orEmpty()) to (v["ssmlGender"]?.jsonPrimitive?.contentOrNull.orEmpty())
                }, gender)
            }.getOrNull()
        }
        val body = buildJsonObject {
            putJsonObject("input") { put("text", text) }
            putJsonObject("voice") {
                put("languageCode", lang)
                if (name != null) put("name", name) else put("ssmlGender", gender.name)
            }
            putJsonObject("audioConfig") { put("audioEncoding", "MP3") }
        }
        val req = Request.Builder().url("https://texttospeech.googleapis.com/v1/text:synthesize?key=$key")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        val data = try {
            json.parseToJsonElement(String(call(req))).jsonObject["audioContent"]?.jsonPrimitive?.contentOrNull
        } catch (e: HttpFail) { picked.remove("GC|${accent.name}|${gender.name}"); throw VoiceException(e.message ?: "Google 음성 만들기 실패") }
            ?: throw VoiceException("Google이 음성을 돌려주지 않았어요.")
        return Base64.decode(data, Base64.DEFAULT)
    }

    /** Azure: 지역 서버의 음성 목록에서 그 나라·성별 Neural 음성 */
    private fun azure(key: String, region: String, accent: Accent, gender: Gender, text: String): ByteArray {
        val r = region.ifBlank { "koreacentral" }
        val locale = accent.locale.toLanguageTag()
        val voice = pickOnce("AZ|$r|${accent.name}|${gender.name}") {
            runCatching {
                val req = Request.Builder().url("https://$r.tts.speech.microsoft.com/cognitiveservices/voices/list")
                    .header("Ocp-Apim-Subscription-Key", key).build()
                val voices = json.parseToJsonElement(String(call(req))).jsonArray.map { it.jsonObject }
                pickAzureVoice(voices.map { v ->
                    Triple(v["ShortName"]?.jsonPrimitive?.contentOrNull.orEmpty(), v["Locale"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        v["Gender"]?.jsonPrimitive?.contentOrNull.orEmpty())
                }, locale, gender)
            }.getOrNull()
        } ?: AZURE_DEFAULTS[accent.name + gender.name] ?: "en-US-JennyNeural"
        val ssml = "<speak version='1.0' xml:lang='$locale'><voice name='$voice'>${escapeXml(text)}</voice></speak>"
        val req = Request.Builder().url("https://$r.tts.speech.microsoft.com/cognitiveservices/v1")
            .header("Ocp-Apim-Subscription-Key", key)
            .header("X-Microsoft-OutputFormat", "audio-24khz-48kbitrate-mono-mp3")
            .header("User-Agent", "EnglishSpeaking")
            .post(ssml.toRequestBody("application/ssml+xml".toMediaType())).build()
        return try { call(req) } catch (e: HttpFail) {
            picked.remove("AZ|$r|${accent.name}|${gender.name}")
            throw VoiceException((e.message ?: "Azure 음성 만들기 실패") + if (e.code == 401) " (키 또는 지역을 확인하세요)" else "")
        }
    }

    /** 연결 확인: 짧은 문장 하나를 실제로 만들어 본다 */
    suspend fun test(engine: VoiceEngine): String = withContext(Dispatchers.IO) {
        val s = settings.current
        val key = keyFor(engine, s).ifBlank { throw VoiceException("키를 입력하세요.") }
        val accent = Accent.of(s.voiceAccent); val gender = Gender.of(s.voiceGender)
        val bytes = when (engine) {
            VoiceEngine.ELEVENLABS -> elevenlabs(key, accent, gender, "Hello!")
            VoiceEngine.GOOGLE_CLOUD -> googleCloud(key, accent, gender, "Hello!")
            VoiceEngine.AZURE -> azure(key, s.azureRegion, accent, gender, "Hello!")
            VoiceEngine.GEMINI -> gemini(key, engine.defaultVoice(gender), accent, "Hello!", styled())
            VoiceEngine.OPENAI -> openai(key, engine.defaultVoice(gender), accent, "Hello!")
            VoiceEngine.DEVICE -> ByteArray(1)
        }
        if (bytes.isEmpty()) throw VoiceException("빈 음성이 왔어요.")
        "✅ 연결 확인 완료! (${accent.flag} ${accent.label} ${gender.label} 성우)"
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
