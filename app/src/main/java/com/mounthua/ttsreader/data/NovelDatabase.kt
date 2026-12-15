package com.mounthua.ttsreader.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class NovelDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {

    init {
        setWriteAheadLoggingEnabled(true)
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE books (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                title TEXT NOT NULL,
                total_chapters INTEGER NOT NULL DEFAULT 0,
                last_chapter_index INTEGER NOT NULL DEFAULT 0,
                last_segment_index INTEGER NOT NULL DEFAULT 0,
                last_position_ms INTEGER NOT NULL DEFAULT 0,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE chapters (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                book_id INTEGER NOT NULL,
                chapter_index INTEGER NOT NULL,
                title TEXT NOT NULL,
                raw_text TEXT NOT NULL,
                char_count INTEGER NOT NULL,
                is_analyzed INTEGER NOT NULL DEFAULT 0,
                scene_memo TEXT NOT NULL DEFAULT '',
                FOREIGN KEY(book_id) REFERENCES books(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX idx_chapters_book_idx ON chapters(book_id, chapter_index)")

        db.execSQL(
            """
            CREATE TABLE segments (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                chapter_id INTEGER NOT NULL,
                segment_index INTEGER NOT NULL,
                text TEXT NOT NULL,
                segment_type TEXT NOT NULL,
                speaker_name TEXT NOT NULL,
                emotion TEXT NOT NULL DEFAULT '',
                acting_note TEXT NOT NULL DEFAULT '',
                speaker_locked INTEGER NOT NULL DEFAULT 0,
                FOREIGN KEY(chapter_id) REFERENCES chapters(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE UNIQUE INDEX idx_segments_chapter_idx ON segments(chapter_id, segment_index)")

        db.execSQL(
            """
            CREATE TABLE characters (
                name TEXT PRIMARY KEY,
                aliases TEXT NOT NULL DEFAULT '',
                gender TEXT NOT NULL DEFAULT 'UNKNOWN',
                age_group TEXT NOT NULL DEFAULT 'ADULT',
                personality TEXT NOT NULL DEFAULT '',
                gemini_voice TEXT NOT NULL DEFAULT 'Charon',
                openai_voice TEXT NOT NULL DEFAULT 'onyx',
                acting_prompt TEXT NOT NULL DEFAULT '',
                voice_seed INTEGER NOT NULL DEFAULT 100001,
                android_pitch REAL NOT NULL DEFAULT 1.0,
                android_rate REAL NOT NULL DEFAULT 1.0,
                color_hex INTEGER NOT NULL DEFAULT 0,
                is_preset INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        seedDefaultCharacters(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE segments ADD COLUMN speaker_locked INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE chapters ADD COLUMN scene_memo TEXT NOT NULL DEFAULT ''")
        }
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE characters ADD COLUMN openai_voice TEXT NOT NULL DEFAULT 'onyx'")
            }
            runCatching {
                db.execSQL("ALTER TABLE characters ADD COLUMN voice_seed INTEGER NOT NULL DEFAULT 100001")
            }
            for (preset in MountHuaPresets.defaultCharacters) {
                val cv = ContentValues().apply {
                    put("openai_voice", preset.openaiVoice)
                    put("voice_seed", preset.voiceSeed)
                }
                db.update("characters", cv, "name = ?", arrayOf(preset.name))
            }
        }
    }

    private fun seedDefaultCharacters(db: SQLiteDatabase) {
        for (profile in MountHuaPresets.defaultCharacters) {
            db.insertWithOnConflict(
                "characters",
                null,
                profile.toContentValues(),
                SQLiteDatabase.CONFLICT_IGNORE
            )
        }
    }

    fun ensurePresetCharacters() {
        val db = writableDatabase
        db.beginTransaction()
        try {
            seedDefaultCharacters(db)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun createBook(title: String): Long {
        val now = System.currentTimeMillis()
        val cv = ContentValues().apply {
            put("title", title)
            put("total_chapters", 0)
            put("last_chapter_index", 0)
            put("last_segment_index", 0)
            put("last_position_ms", 0L)
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insert("books", null, cv)
    }

    fun insertChaptersBatch(bookId: Long, chapters: List<ParsedChapter>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement(
                "INSERT INTO chapters(book_id, chapter_index, title, raw_text, char_count, is_analyzed) VALUES(?, ?, ?, ?, ?, 0)"
            )
            for (ch in chapters) {
                stmt.clearBindings()
                stmt.bindLong(1, bookId)
                stmt.bindLong(2, ch.chapterIndex.toLong())
                stmt.bindString(3, ch.title)
                stmt.bindString(4, ch.rawText)
                stmt.bindLong(5, ch.rawText.length.toLong())
                stmt.executeInsert()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateBookTotalChapters(bookId: Long, totalChapters: Int) {
        val cv = ContentValues().apply {
            put("total_chapters", totalChapters)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("books", cv, "id = ?", arrayOf(bookId.toString()))
    }

    fun updateReadingProgress(
        bookId: Long,
        chapterIndex: Int,
        segmentIndex: Int,
        positionMs: Long
    ) {
        val cv = ContentValues().apply {
            put("last_chapter_index", chapterIndex)
            put("last_segment_index", segmentIndex)
            put("last_position_ms", positionMs)
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("books", cv, "id = ?", arrayOf(bookId.toString()))
    }

    fun deleteBook(bookId: Long) {
        writableDatabase.delete("books", "id = ?", arrayOf(bookId.toString()))
    }

    fun getAllBooks(): List<NovelBook> {
        val list = mutableListOf<NovelBook>()
        readableDatabase.rawQuery(
            "SELECT id, title, total_chapters, last_chapter_index, last_segment_index, last_position_ms, created_at, updated_at FROM books ORDER BY updated_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    NovelBook(
                        id = c.getLong(0),
                        title = c.getString(1),
                        totalChapters = c.getInt(2),
                        lastChapterIndex = c.getInt(3),
                        lastSegmentIndex = c.getInt(4),
                        lastPositionMs = c.getLong(5),
                        createdAt = c.getLong(6),
                        updatedAt = c.getLong(7)
                    )
                )
            }
        }
        return list
    }

    fun getBook(bookId: Long): NovelBook? {
        readableDatabase.rawQuery(
            "SELECT id, title, total_chapters, last_chapter_index, last_segment_index, last_position_ms, created_at, updated_at FROM books WHERE id = ?",
            arrayOf(bookId.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                return NovelBook(
                    id = c.getLong(0),
                    title = c.getString(1),
                    totalChapters = c.getInt(2),
                    lastChapterIndex = c.getInt(3),
                    lastSegmentIndex = c.getInt(4),
                    lastPositionMs = c.getLong(5),
                    createdAt = c.getLong(6),
                    updatedAt = c.getLong(7)
                )
            }
        }
        return null
    }

    fun getChapterSummaries(bookId: Long): List<ChapterSummary> {
        val list = mutableListOf<ChapterSummary>()
        readableDatabase.rawQuery(
            "SELECT id, book_id, chapter_index, title, char_count, is_analyzed FROM chapters WHERE book_id = ? ORDER BY chapter_index ASC",
            arrayOf(bookId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChapterSummary(
                        id = c.getLong(0),
                        bookId = c.getLong(1),
                        chapterIndex = c.getInt(2),
                        title = c.getString(3),
                        charCount = c.getInt(4),
                        isAnalyzed = c.getInt(5) == 1
                    )
                )
            }
        }
        return list
    }

    fun getChapter(bookId: Long, chapterIndex: Int): ChapterContent? {
        readableDatabase.rawQuery(
            "SELECT id, book_id, chapter_index, title, raw_text, is_analyzed FROM chapters WHERE book_id = ? AND chapter_index = ?",
            arrayOf(bookId.toString(), chapterIndex.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                return ChapterContent(
                    id = c.getLong(0),
                    bookId = c.getLong(1),
                    chapterIndex = c.getInt(2),
                    title = c.getString(3),
                    rawText = c.getString(4),
                    isAnalyzed = c.getInt(5) == 1
                )
            }
        }
        return null
    }

    fun getSegments(chapterId: Long): List<DialogueSegment> {
        val list = mutableListOf<DialogueSegment>()
        readableDatabase.rawQuery(
            "SELECT id, chapter_id, segment_index, text, segment_type, speaker_name, emotion, acting_note, speaker_locked FROM segments WHERE chapter_id = ? ORDER BY segment_index ASC",
            arrayOf(chapterId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    DialogueSegment(
                        id = c.getLong(0),
                        chapterId = c.getLong(1),
                        segmentIndex = c.getInt(2),
                        text = c.getString(3),
                        segmentType = SegmentType.valueOf(c.getString(4)),
                        speakerName = c.getString(5),
                        emotion = c.getString(6),
                        actingNote = c.getString(7),
                        speakerLocked = c.getInt(8) != 0
                    )
                )
            }
        }
        return list
    }

    fun previousScene(chapter: ChapterContent): String {
        val previous = getChapter(chapter.bookId, chapter.chapterIndex - 1) ?: return ""
        if (!previous.isAnalyzed) return ""
        val memo = readableDatabase.rawQuery("SELECT scene_memo FROM chapters WHERE id = ?",
            arrayOf(previous.id.toString())).use { if (it.moveToFirst()) it.getString(0) else "" }
        if (memo.isNotBlank()) return memo
        return getSegments(previous.id).takeLast(3).joinToString(" ") {
            "${it.speakerName}:${it.text}"
        }.takeLast(90)
    }

    fun saveSegments(chapterId: Long, segments: List<DialogueSegment>, markAnalyzed: Boolean, memo: String = "") {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("segments", "chapter_id = ?", arrayOf(chapterId.toString()))
            val stmt = db.compileStatement(
                "INSERT INTO segments(chapter_id, segment_index, text, segment_type, speaker_name, emotion, acting_note, speaker_locked) VALUES(?, ?, ?, ?, ?, ?, ?, ?)"
            )
            for (seg in segments) {
                stmt.clearBindings()
                stmt.bindLong(1, chapterId)
                stmt.bindLong(2, seg.segmentIndex.toLong())
                stmt.bindString(3, seg.text)
                stmt.bindString(4, seg.segmentType.name)
                stmt.bindString(5, seg.speakerName)
                stmt.bindString(6, seg.emotion)
                stmt.bindString(7, seg.actingNote)
                stmt.bindLong(8, if (seg.speakerLocked) 1L else 0L)
                stmt.executeInsert()
            }
            val cv = ContentValues().apply {
                put("is_analyzed", if (markAnalyzed) 1 else 0)
                put("scene_memo", memo.take(90))
            }
            db.update("chapters", cv, "id = ?", arrayOf(chapterId.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getAllCharacters(): List<CharacterProfile> {
        val list = mutableListOf<CharacterProfile>()
        readableDatabase.rawQuery(
            "SELECT name, aliases, gender, age_group, personality, gemini_voice, openai_voice, acting_prompt, voice_seed, android_pitch, android_rate, color_hex, is_preset FROM characters ORDER BY is_preset DESC, name ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    CharacterProfile(
                        name = c.getString(0),
                        aliases = c.getString(1).split("|").filter { it.isNotBlank() },
                        gender = runCatching { CharacterGender.valueOf(c.getString(2)) }
                            .getOrDefault(CharacterGender.UNKNOWN),
                        ageGroup = runCatching { CharacterAgeGroup.valueOf(c.getString(3)) }
                            .getOrDefault(CharacterAgeGroup.ADULT),
                        personality = c.getString(4),
                        geminiVoice = c.getString(5),
                        openaiVoice = c.getString(6),
                        actingPrompt = c.getString(7),
                        voiceSeed = c.getInt(8),
                        androidPitch = c.getFloat(9),
                        androidRate = c.getFloat(10),
                        colorHex = c.getLong(11),
                        isPreset = c.getInt(12) == 1
                    )
                )
            }
        }
        return list
    }

    fun upsertCharacter(profile: CharacterProfile) {
        writableDatabase.insertWithOnConflict(
            "characters",
            null,
            profile.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteCharacter(name: String) {
        if (name == MountHuaPresets.NARRATOR_NAME) return
        writableDatabase.delete("characters", "name = ?", arrayOf(name))
    }

    private fun CharacterProfile.toContentValues(): ContentValues = ContentValues().apply {
        put("name", name)
        put("aliases", aliases.joinToString("|"))
        put("gender", gender.name)
        put("age_group", ageGroup.name)
        put("personality", personality)
        put("gemini_voice", geminiVoice)
        put("openai_voice", openaiVoice)
        put("acting_prompt", actingPrompt)
        put("voice_seed", voiceSeed)
        put("android_pitch", androidPitch)
        put("android_rate", androidRate)
        put("color_hex", colorHex)
        put("is_preset", if (isPreset) 1 else 0)
    }

    companion object {
        private const val DB_NAME = "mounthua_tts_reader.db"
        private const val DB_VERSION = 3
    }
}
