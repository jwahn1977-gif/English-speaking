package com.jwahn.englishspeaking.domain

/**
 * 긴 문장 쌓기 (뒤에서부터 조금씩 늘려 말하기, back-chaining).
 * 예: "I usually take the bus to work in the morning."
 *   → "in the morning." → "to work in the morning." → "I usually take the bus to work in the morning."
 * 문장 끝부분은 억양이 자연스럽게 유지되어 따라 말하기 쉽다.
 */
object BuildUp {
    private val breakers = setOf(
        "to", "in", "at", "on", "for", "with", "because", "that", "when", "and", "but", "if", "so", "about",
        "from", "of", "after", "before", "while", "which", "who", "where", "than", "or", "since", "until",
        "into", "by", "as", "although", "though", "whether", "during", "near", "without",
    )

    /** 의미 단위 덩어리로 나누기 */
    fun groups(sentence: String, maxWords: Int = 5): List<String> {
        val words = sentence.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val starts = mutableListOf(0)
        for (i in 1 until words.size) {
            val w = words[i].lowercase().trim { !it.isLetter() }
            val prevComma = words[i - 1].endsWith(",") || words[i - 1].endsWith(";")
            val sinceLast = i - starts.last()
            if (sinceLast >= 2 && (w in breakers || prevComma)) starts += i
            else if (sinceLast >= maxWords) starts += i
        }
        return starts.indices.map { k ->
            val end = if (k + 1 < starts.size) starts[k + 1] else words.size
            words.subList(starts[k], end).joinToString(" ")
        }
    }

    /** 쌓아 가는 단계들. 마지막 단계는 항상 전체 문장 */
    fun steps(sentence: String, maxSteps: Int = 5): List<String> {
        val full = sentence.trim()
        var g = groups(full).toMutableList()
        if (g.size <= 1) return listOf(full)
        // 단계가 너무 많으면 가장 짧은 이웃끼리 합친다
        while (g.size > maxSteps) {
            var best = 0
            var bestLen = Int.MAX_VALUE
            for (i in 0 until g.size - 1) {
                val len = g[i].split(" ").size + g[i + 1].split(" ").size
                if (len < bestLen) { bestLen = len; best = i }
            }
            g[best] = g[best] + " " + g[best + 1]
            g.removeAt(best + 1)
        }
        return (g.indices.reversed()).map { k -> g.subList(k, g.size).joinToString(" ") }.distinct()
            .let { if (it.last() == full) it else it + full }
    }
}

/** 문장 블록 맞추기 */
object Scramble {
    fun tiles(sentence: String, seed: Long = System.nanoTime()): List<String> {
        val words = sentence.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.size < 2) return words
        val rnd = java.util.Random(seed)
        var shuffled = words
        var tries = 0
        while (shuffled == words && tries < 10) { shuffled = words.shuffled(rnd); tries++ }
        return shuffled
    }

    private fun norm(s: String) = s.lowercase().replace(Regex("[^a-z0-9' ]"), "").replace(Regex("\\s+"), " ").trim()

    fun isCorrect(answer: List<String>, sentence: String) = norm(answer.joinToString(" ")) == norm(sentence)
}

/** 경험치: 정답 기본 점수 + 연속 정답 보너스 */
object Xp {
    fun forCorrect(base: Int, combo: Int): Int = base + (combo.coerceAtMost(5) * 2)
    fun level(total: Int): Int = 1 + total / 500
    fun progressInLevel(total: Int): Float = (total % 500) / 500f
}
