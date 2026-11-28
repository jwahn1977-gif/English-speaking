package com.jwahn.englishspeaking.data.settings

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * AI로 만든 연습 문장 보관함 (프로필별). key: 분야 id 또는 "AI"(주제를 직접 적어 만든 문장).
 * 앱을 다시 열어도 남아 있어 쉐도잉·듣기 목록에서 계속 쓸 수 있다.
 */
class SentenceStore(context: Context, profileId: String) {
    private val prefs = context.getSharedPreferences("sentences_$profileId", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val ser = ListSerializer(ListSerializer(String.serializer()))

    private val _version = MutableStateFlow(0)
    /** 바뀔 때마다 1씩 오른다 (화면 새로 그리기용) */
    val version: StateFlow<Int> = _version

    fun get(key: String): List<Pair<String, String>> = runCatching {
        json.decodeFromString(ser, prefs.getString(key, null) ?: return emptyList())
            .mapNotNull { if (it.isNotEmpty() && it[0].isNotBlank()) it[0] to it.getOrElse(1) { "" } else null }
    }.getOrDefault(emptyList())

    /** 새 문장을 앞에 붙인다 (이미 있는 문장은 그대로 두고, 최대 max개) */
    fun add(key: String, items: List<Pair<String, String>>, max: Int = 60) {
        val old = get(key)
        val known = old.map { it.first.trim().lowercase() }.toSet()
        val fresh = items.filter { it.first.isNotBlank() && it.first.trim().lowercase() !in known }.distinctBy { it.first.trim().lowercase() }
        val merged = (fresh + old).take(max)
        prefs.edit().putString(key, json.encodeToString(ser, merged.map { listOf(it.first, it.second) })).apply()
        _version.value++
    }

    fun remove(key: String, en: String) {
        val left = get(key).filterNot { it.first == en }
        prefs.edit().putString(key, json.encodeToString(ser, left.map { listOf(it.first, it.second) })).apply()
        _version.value++
    }
}
