package com.jwahn.englishspeaking.domain

import com.jwahn.englishspeaking.domain.Dictation.Mark
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class ListeningTest {

    @Test fun dictation_perfect_ignores_case_and_punctuation() {
        val r = Dictation.check("Please hold the shipment, until further notice.", "please hold the shipment until further notice")
        assertTrue(r.perfect)
        assertEquals(100, r.score)
        assertTrue(r.tokens.all { it.mark == Mark.OK })
    }

    @Test fun dictation_marks_wrong_missing_extra_and_typo() {
        // 정답: The root cause was a loose connector
        // 쓴 것: The route cause is a very loose conecter
        val r = Dictation.check("The root cause was a loose connector.", "The route cause is a very loose conecter")
        val marks = r.tokens.map { it.shown to it.mark }
        assertEquals("The" to Mark.OK, marks[0])
        assertEquals(Mark.WRONG, r.tokens[1].mark)       // route ≠ root (두 글자 차이)
        assertEquals("root", r.tokens[1].expected)
        assertEquals("is" to Mark.WRONG, marks[3])      // was → is
        assertEquals("was", r.tokens[3].expected)
        assertTrue(r.tokens.any { it.shown == "very" && it.mark == Mark.EXTRA })
        assertTrue(r.tokens.any { it.shown == "conecter" && it.mark == Mark.CLOSE && it.expected == "connector." })
        assertEquals(4, r.correct)   // The, cause, a, loose
        assertEquals(7, r.total)
        assertTrue(r.score in 50..80)
    }

    @Test fun dictation_missing_words_and_empty_answer() {
        val r = Dictation.check("We need to verify the test data again.", "We need verify data again")
        assertEquals(listOf("to", "the", "test"), r.tokens.filter { it.mark == Mark.MISSING }.map { it.shown })
        assertEquals(5, r.correct)
        val empty = Dictation.check("Hello there.", "")
        assertEquals(0, empty.score)
        assertTrue(empty.tokens.all { it.mark == Mark.MISSING })
    }

    @Test fun dictation_hint_keeps_first_letters_and_punctuation() {
        assertEquals("P_____ h___ t__ s_______.", Dictation.hint("Please hold the shipment."))
        assertEquals("I'_ o_ m___!", Dictation.hint("I'm on mute!"))
        assertTrue(Dictation.isClose("recieve", "receive"))
        assertEquals(1, Dictation.editDistance("recieve", "receive"))
        assertFalse(Dictation.isClose("was", "is"))
    }

    @Test fun meaning_choices_contain_answer_once_with_three_distractors() {
        val pool = listOf("가", "나", "다", "라", "마", "가")
        repeat(20) { seed ->
            val c = ListenQuiz.meaning("정답", pool, Random(seed))
            assertEquals(4, c.options.size)
            assertEquals("정답", c.options[c.answer])
            assertEquals(4, c.options.toSet().size)
        }
        // 보기가 모자라면 있는 만큼만
        val small = ListenQuiz.meaning("정답", listOf("가"), Random(1))
        assertEquals(2, small.options.size)
    }

    @Test fun blank_hides_a_content_word_and_offers_four_options() {
        val s = "The surveyor will inspect the welding tomorrow morning."
        repeat(20) { seed ->
            val b = ListenQuiz.blank(s, listOf("The ship owner requested an extra inspection.", "Outfitting work is almost complete."), Random(seed))
            assertNotNull(b); b!!
            assertTrue(b.answer, b.answer.length >= 4 && b.answer.all { it.isLetter() })
            assertEquals(4, b.options.size)
            assertEquals(b.answer, b.options[b.answerIndex])
            assertEquals(4, b.options.map { it.lowercase() }.toSet().size)
            // 빈칸을 채우면 원래 문장이 된다
            val rebuilt = (b.before + " " + b.answer + (if (b.after.firstOrNull()?.isLetter() == true) " " else "") + b.after).trim()
            assertEquals(s, rebuilt)
        }
        assertEquals(null, ListenQuiz.blank("I am ok.", emptyList()))
    }
}
