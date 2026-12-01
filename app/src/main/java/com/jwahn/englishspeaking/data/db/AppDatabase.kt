package com.jwahn.englishspeaking.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ChapterEntity::class, WordEntity::class,
        PatternEntity::class, PatternExampleEntity::class,
        ScenarioEntity::class, ConversationEntity::class, MessageEntity::class,
        UsedWordEntity::class, DailyStatEntity::class,
        NewsFeedEntity::class, NewsLessonEntity::class, NewsDownloadEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun vocab(): VocabDao
    abstract fun patterns(): PatternDao
    abstract fun tutor(): TutorDao
    abstract fun stats(): StatDao
    abstract fun news(): NewsDao

    companion object {
        /** v1 → v2: 왕초보 과정(챕터 레벨·이모지), 단어 이모지 */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE chapter ADD COLUMN level INTEGER NOT NULL DEFAULT 2")
                db.execSQL("ALTER TABLE chapter ADD COLUMN emoji TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE word ADD COLUMN emoji TEXT NOT NULL DEFAULT ''")
            }
        }

        /** v2 → v3: 뉴스 즐겨찾기·최근·미리 받기(대기열, 음성 저장 표시) */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE news_lesson ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE news_lesson ADD COLUMN lastOpenedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE news_lesson ADD COLUMN sentenceCount INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE news_lesson ADD COLUMN audioReady INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE news_lesson ADD COLUMN audioVoice TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE news_lesson ADD COLUMN feed TEXT NOT NULL DEFAULT ''")
                // 예전에 만든 기사는 이미 들은 기사로 본다
                db.execSQL("UPDATE news_lesson SET lastOpenedAt = createdAt")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `news_download` (`url` TEXT NOT NULL, `title` TEXT NOT NULL, `feed` TEXT NOT NULL, " +
                        "`mode` TEXT NOT NULL, `withAudio` INTEGER NOT NULL, `status` TEXT NOT NULL, `error` TEXT NOT NULL, " +
                        "`lessonId` INTEGER NOT NULL, `progress` INTEGER NOT NULL, `addedAt` INTEGER NOT NULL, PRIMARY KEY(`url`))"
                )
            }
        }

        /** 가족 프로필마다 별도 DB 파일. 기본 프로필은 기존 파일을 그대로 사용 */
        fun fileName(profileId: String) =
            if (profileId == "default") "english_speaking.db" else "english_speaking_$profileId.db"

        fun create(context: Context, profileId: String = "default"): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, fileName(profileId))
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
