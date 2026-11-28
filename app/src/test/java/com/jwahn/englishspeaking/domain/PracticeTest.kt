package com.jwahn.englishspeaking.domain

import com.jwahn.englishspeaking.data.db.LongSentences
import com.jwahn.englishspeaking.speech.Gender
import com.jwahn.englishspeaking.speech.PersonaVoice
import com.jwahn.englishspeaking.speech.CloudVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PracticeTest {
    @Test fun buildup_grows_from_the_end_to_full_sentence() {
        val s = "I usually take the bus to work in the morning."
        val steps = BuildUp.steps(s)
        assertEquals("in the morning.", steps.first())
        assertEquals(s, steps.last())
        // 각 단계는 이전 단계를 끝에 포함
        for (i in 1 until steps.size) assertTrue(steps[i].endsWith(steps[i - 1]))
        assertTrue(steps.size in 2..5)
    }

    @Test fun buildup_short_sentence_is_one_step_and_all_builtins_are_valid() {
        assertEquals(listOf("Thank you."), BuildUp.steps("Thank you."))
        LongSentences.all.forEach { item ->
            val steps = BuildUp.steps(item.en)
            assertEquals(item.en, steps.last())
            assertTrue(item.en, steps.size <= 5)
            assertTrue(item.ko.isNotBlank())
        }
        assertEquals(34, LongSentences.all.size)
    }

    @Test fun scramble_shuffles_and_checks_ignoring_case_and_punctuation() {
        val s = "Could you help me, please?"
        val tiles = Scramble.tiles(s, seed = 1)
        assertEquals(s.split(" ").sorted(), tiles.sorted())
        assertTrue(tiles != s.split(" "))
        assertTrue(Scramble.isCorrect(listOf("could", "you", "help", "me", "please"), s))
        assertFalse(Scramble.isCorrect(listOf("you", "could", "help", "me,", "please?"), s))
    }

    @Test fun xp_combo_bonus_capped() {
        assertEquals(10, Xp.forCorrect(10, 0))
        assertEquals(20, Xp.forCorrect(10, 5))
        assertEquals(20, Xp.forCorrect(10, 50))
        assertEquals(2, Xp.level(500))
    }

    @Test fun persona_gender_for_tutor_partner_voice() {
        assertEquals(Gender.MALE, PersonaVoice.genderOf("a friendly barista named Leo at a busy neighborhood coffee shop"))
        assertEquals(Gender.FEMALE, PersonaVoice.genderOf("a helpful sales clerk named Mia at a clothing store"))
        assertEquals(Gender.FEMALE, PersonaVoice.genderOf("a professional hiring manager named Ms. Carter interviewing the learner"))
        assertEquals(Gender.MALE, PersonaVoice.genderOf("a calm family doctor named Dr. Patel"))
        assertEquals(Gender.FEMALE, PersonaVoice.genderOf("a gentle, playful teacher named Miss Lily talking with a child"))
        assertNull(PersonaVoice.genderOf("a robot tour guide"))
    }

    @Test fun picks_newest_flash_tts_model() {
        val names = listOf("gemini-2.5-flash", "gemini-2.5-flash-preview-tts", "gemini-3.1-flash-tts-preview", "gemini-2.5-pro-preview-tts", "gemini-3.1-pro")
        assertEquals("gemini-3.1-flash-tts-preview", CloudVoice.pickTtsModel(names))
        assertNull(CloudVoice.pickTtsModel(listOf("gemini-2.5-flash")))
    }
}
