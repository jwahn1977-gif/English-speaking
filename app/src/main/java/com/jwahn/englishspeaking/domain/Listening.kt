package com.jwahn.englishspeaking.domain

import kotlin.random.Random

/** 받아쓰기 채점: 정답 문장과 쓴 문장을 단어 단위로 맞춰 보고 틀린 곳을 표시한다 */
object Dictation {
    enum class Mark { OK, CLOSE, WRONG, MISSING, EXTRA }

    /** shown: 화면에 보일 단어, expected: 원래 정답 단어 (CLOSE/WRONG일 때) */
    data class Token(val shown: String, val mark: Mark, val expected: String = "")

    data class Result(val tokens: List<Token>, val score: Int, val correct: Int, val total: Int) {
        val perfect: Boolean get() = total > 0 && correct == total
    }

    private fun words(s: String) = s.replace("’", "'").split(Regex("\\s+")).filter { norm(it).isNotEmpty() }
    private fun norm(w: String) = SpeechScore.normalize(w).joinToString("")

    /** 철자 한두 글자 차이 (예: recieve / receive) */
    fun isClose(a: String, b: String): Boolean {
        if (a == b) return true
        if (minOf(a.length, b.length) < 4) return false
        return editDistance(a, b) <= if (b.length >= 8) 2 else 1
    }

    /** 편집 거리 (옆 글자끼리 바뀐 것은 1번으로 센다: recieve ↔ receive) */
    fun editDistance(a: String, b: String): Int {
        val d = Array(a.length + 1) { i -> IntArray(b.length + 1) { j -> if (i == 0) j else if (j == 0) i else 0 } }
        for (i in 1..a.length) for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + cost)
            if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) d[i][j] = minOf(d[i][j], d[i - 2][j - 2] + 1)
        }
        return d[a.length][b.length]
    }

    fun check(target: String, typed: String): Result {
        val t = words(target); val y = words(typed)
        val tn = t.map(::norm); val yn = y.map(::norm)
        // 뒤에서부터 LCS 표를 만들어 앞에서부터 짝을 찾는다
        val dp = Array(t.size + 1) { IntArray(y.size + 1) }
        for (i in t.indices.reversed()) for (j in y.indices.reversed()) {
            dp[i][j] = if (tn[i] == yn[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
        }
        val pairs = mutableListOf<Pair<Int, Int>>()
        var i = 0; var j = 0
        while (i < t.size && j < y.size) {
            when {
                tn[i] == yn[j] -> { pairs += i to j; i++; j++ }
                dp[i + 1][j] >= dp[i][j + 1] -> i++
                else -> j++
            }
        }
        val tokens = mutableListOf<Token>()
        var ti = 0; var yi = 0
        fun gap(tEnd: Int, yEnd: Int) {
            val tg = (ti until tEnd).toList(); val yg = (yi until yEnd).toList()
            val n = minOf(tg.size, yg.size)
            for (k in 0 until n) {
                val close = isClose(yn[yg[k]], tn[tg[k]])
                tokens += Token(y[yg[k]], if (close) Mark.CLOSE else Mark.WRONG, t[tg[k]])
            }
            tg.drop(n).forEach { tokens += Token(t[it], Mark.MISSING) }
            yg.drop(n).forEach { tokens += Token(y[it], Mark.EXTRA) }
            ti = tEnd; yi = yEnd
        }
        pairs.forEach { (a, b) ->
            gap(a, b)
            tokens += Token(t[a], Mark.OK)
            ti = a + 1; yi = b + 1
        }
        gap(t.size, y.size)
        val ok = tokens.count { it.mark == Mark.OK }
        val close = tokens.count { it.mark == Mark.CLOSE }
        val extra = tokens.count { it.mark == Mark.EXTRA }
        val score = if (t.isEmpty()) 0 else ((ok + close * 0.5) * 100.0 / t.size - extra * 3).toInt().coerceIn(0, 100)
        return Result(tokens, score, ok, t.size)
    }

    /** 첫 글자 힌트: "Please hold the shipment" → "P_____ h___ t__ s_______" */
    fun hint(target: String): String = target.split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ") { w ->
        val core = w.trim { !it.isLetterOrDigit() }
        if (core.isEmpty()) w else {
            val start = w.indexOf(core)
            w.substring(0, start) + core.first() + core.drop(1).map { if (it.isLetterOrDigit()) '_' else it }.joinToString("") +
                w.substring(start + core.length)
        }
    }
}

/** 듣기 퀴즈 문제 만들기 */
object ListenQuiz {
    data class Choice(val options: List<String>, val answer: Int)

    /** 듣고 뜻 고르기: 정답 1개 + 다른 문장의 뜻 3개 */
    fun meaning(correct: String, pool: List<String>, rnd: Random = Random.Default): Choice {
        val wrong = pool.map { it.trim() }.filter { it.isNotBlank() && it != correct.trim() }.distinct().shuffled(rnd).take(3)
        val options = (wrong + correct.trim()).shuffled(rnd)
        return Choice(options, options.indexOf(correct.trim()))
    }

    data class Blank(val before: String, val after: String, val answer: String, val options: List<String>) {
        val answerIndex: Int get() = options.indexOf(answer)
    }

    private val stop = setOf(
        "this", "that", "with", "from", "have", "there", "their", "they", "would", "could", "should", "about", "which",
        "your", "what", "when", "where", "will", "been", "were", "into", "than", "then", "them", "very", "just",
    )
    private val fallbackWords = listOf("schedule", "meeting", "result", "change", "request", "station", "morning", "problem", "quality", "design")

    private fun core(w: String) = w.trim { !it.isLetter() && it != '\'' }.trim('\'')

    private fun usable(w: String): Boolean {
        val c = core(w)
        return c.length >= 4 && c.all { it.isLetter() } && c.lowercase() !in stop
    }

    /** 빈칸 듣기: 문장에서 중요한 단어 하나를 비우고, 비슷한 길이의 다른 단어 3개와 함께 보기로 낸다 */
    fun blank(sentence: String, pool: List<String>, rnd: Random = Random.Default): Blank? {
        val words = sentence.split(Regex("\\s+")).filter { it.isNotBlank() }
        val candidates = words.indices.filter { it > 0 && usable(words[it]) }.ifEmpty { words.indices.filter { usable(words[it]) } }
        if (candidates.isEmpty()) return null
        // 긴 단어(내용어)일수록 들을 가치가 크다: 상위 몇 개 중에서 고른다
        val pick = candidates.sortedByDescending { core(words[it]).length }.take(4).random(rnd)
        val w = words[pick]
        val answer = core(w)
        val start = w.indexOf(answer)
        val before = (words.take(pick) + w.substring(0, start)).joinToString(" ").trim()
        val after = (w.substring(start + answer.length) + " " + words.drop(pick + 1).joinToString(" ")).trim()
        val lower = answer.lowercase()
        val poolWords = (pool.flatMap { it.split(Regex("\\s+")) } + fallbackWords)
            .filter(::usable).map { core(it).lowercase() }
            .filter { it != lower && !Dictation.isClose(it, lower) }.distinct()
        val near = poolWords.filter { kotlin.math.abs(it.length - lower.length) <= 3 }.shuffled(rnd)
        val wrong = (near + poolWords.shuffled(rnd)).distinct().take(3)
        val fixCase: (String) -> String = { if (answer.first().isUpperCase()) it.replaceFirstChar { c -> c.uppercase() } else it }
        val options = (wrong.map(fixCase) + answer).shuffled(rnd)
        return Blank(before, after, answer, options)
    }
}
