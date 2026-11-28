package com.jwahn.englishspeaking.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.jwahn.englishspeaking.data.db.AppDatabase
import com.jwahn.englishspeaking.data.db.FieldContent
import com.jwahn.englishspeaking.data.settings.SentenceStore
import com.jwahn.englishspeaking.domain.ListenQuiz
import com.jwahn.englishspeaking.domain.SpeechScore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FieldContentTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun every_field_has_complete_content() {
        assertEquals(listOf("TRAVEL", "BUSINESS", "MEETING", "AUTOMOTIVE", "CAE", "SHIPBUILDING", "MANUFACTURING"), FieldContent.all.map { it.id })
        FieldContent.all.forEach { f ->
            val words = f.words()
            assertTrue("${f.id} 단어 ${words.size}", words.size >= 18)
            words.forEach { w ->
                assertTrue("${f.id} ${w.text}", w.ipa.isNotBlank() && w.meaningKo.isNotBlank() && w.exampleEn.isNotBlank() && w.exampleKo.isNotBlank() && w.emoji.isNotBlank())
            }
            assertEquals("${f.id} 단어 중복", words.size, words.map { it.text.lowercase() }.toSet().size)
            assertEquals(8, f.sentences.size)
            f.sentences.forEach { (en, ko) ->
                assertTrue(en, ko.isNotBlank() && en.split(" ").size in 8..22)
                // 받아쓰기·채점이 숫자 때문에 틀리지 않도록 숫자는 글자로
                assertTrue("숫자 금지: $en", en.none { it.isDigit() })
                assertEquals(100, SpeechScore.score(en, en))
                assertNotNull("빈칸 문제를 만들 수 있어야 함: $en", ListenQuiz.blank(en, f.sentences.map { it.first }))
            }
            assertEquals(4, f.patterns.size)
            f.patterns.forEach { p -> assertTrue(p.template, p.template.contains("~") && p.examples.size == 2 && p.category == f.label) }
            assertTrue(f.scenarios.size >= 2)
            f.scenarios.forEach { s -> assertTrue(s.title, s.category == f.id && s.missions.lines().size == 3 && s.persona.isNotBlank()) }
            assertEquals(f, FieldContent.forGoal(f.goal))
        }
    }

    /** 이미 쓰던 사용자도 업데이트하면 분야별 학습이 생기고, 두 번 넣어도 중복되지 않는다 */
    @Test fun seeding_fields_is_added_once_for_existing_users() = runBlocking {
        val db = AppDatabase.create(ctx, "fieldseed")
        val marks = ctx.getSharedPreferences("seed_fieldseed_test", Context.MODE_PRIVATE)
        val repo = Repo(db, marks)
        repo.seedIfNeeded()
        val chapters = db.vocab().allChapters()
        // 기존 챕터와 이름이 겹치지 않는다 (백업 가져오기는 이름으로 합침)
        assertEquals(chapters.size, chapters.map { it.title }.toSet().size)
        FieldContent.all.forEach { f ->
            val ch = chapters.single { it.source == f.source }
            assertEquals(f.chapterTitle, ch.title); assertEquals(f.emoji, ch.emoji); assertEquals(2, ch.level)
            assertEquals(f.words().size, db.vocab().wordsOfChapterOnce(ch.id).size)
        }
        val scenarios = db.tutor().allScenarios()
        assertTrue(scenarios.any { it.category == "SHIPBUILDING" && it.title == "시운전 브리핑" })
        assertTrue(scenarios.any { it.category == "AUTOMOTIVE" && it.title == "불량 원인 분석 보고 (8D)" })
        assertTrue(scenarios.any { it.category == "CAE" && it.title == "시험·해석 상관성 회의" })
        assertTrue(db.patterns().allOnce().any { it.template == "Compared with the test, ~" && it.category == "CAE 엔지니어링" })
        val patternCount = db.patterns().allOnce().size
        assertTrue(db.patterns().allOnce().any { it.template == "The root cause was ~" && it.category == "자동차 엔지니어링" })

        // 사용자가 분야 챕터를 지워도 다시 생기지 않는다 (넣은 기록이 있음)
        val ship = chapters.single { it.source == "field:SHIPBUILDING" }
        db.vocab().deleteWordsOfChapter(ship.id); db.vocab().deleteChapter(ship.id)
        repo.seedIfNeeded()
        assertEquals(0, db.vocab().chapterCountBySource("field:SHIPBUILDING"))
        assertEquals(scenarios.size, db.tutor().allScenarios().size)
        assertEquals(patternCount, db.patterns().allOnce().size)

        // 기록이 없어도(테스트·복원) 중복 없이 한 번만
        val repo2 = Repo(db)
        repo2.seedFields(); repo2.seedFields()
        assertEquals(1, db.vocab().chapterCountBySource("field:AUTOMOTIVE"))
        assertEquals(scenarios.size, db.tutor().allScenarios().size)
        db.close()
    }

    @Test fun sentence_store_keeps_ai_sentences_per_field() {
        val store = SentenceStore(ctx, "storetest")
        store.add("AUTOMOTIVE", listOf("The brake pedal feels soft." to "브레이크 페달이 물렁해요.", "" to "빈 문장"))
        store.add("AUTOMOTIVE", listOf("the brake pedal feels soft." to "중복", "Check the torque." to "토크 확인"))
        val items = store.get("AUTOMOTIVE")
        assertEquals(listOf("Check the torque.", "The brake pedal feels soft."), items.map { it.first })
        assertEquals(2, store.version.value)
        assertTrue(store.get("SHIPBUILDING").isEmpty())
        store.remove("AUTOMOTIVE", "Check the torque.")
        assertEquals(1, SentenceStore(ctx, "storetest").get("AUTOMOTIVE").size)
    }
}
