package me.rerere.rikkahub.reading

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.rerere.ai.provider.ProviderManager
import me.rerere.ai.ui.UIMessage
import me.rerere.rikkahub.data.ai.backgroundTextGenerationParams
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.getAssistantOf
import me.rerere.rikkahub.data.model.getChatModelOf
import me.rerere.rikkahub.data.repository.MemoryRepository
import me.rerere.rikkahub.data.repository.MemoryWriteResult
import me.rerere.rikkahub.data.repository.memoryId
import org.json.JSONObject
import org.koin.core.context.GlobalContext
import okio.Buffer
import okio.source
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.uuid.Uuid

const val ROLE_AI = "ai"
const val ROLE_USER = "user"

data class Book(
    val id: Long,
    val title: String,
    val chapterCount: Int,
    val totalChars: Int,
    val lastChapter: Int,
    val lastItem: Int,
    val lastOffset: Int,
    val opened: Long,
    val review: String,
    val aiThrough: Int = -1,
)

data class ChapterInfo(val id: Long, val idx: Int, val title: String, val annotated: Boolean)

/** 同步到服务器用的一章：不带正文 */
data class SyncRow(val id: Long, val idx: Int, val title: String, val summary: String, val talk: String)

data class Chapter(
    val id: Long,
    val bookId: Long,
    val idx: Int,
    val title: String,
    val content: String,
    val summary: String,
    val annotated: Boolean,
) {
    val paragraphs: List<String> by lazy {
        content.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
    }
}

data class NoteReply(val id: Long, val role: String, val text: String, val created: Long)

/** 一条段评楼：楼主可能是 Claude 的批注，也可能是我长按写的评论 */
data class NoteThread(
    val id: Long,
    val chapterId: Long,
    val para: Int,
    val author: String,
    val text: String,
    val created: Long,
    val replies: List<NoteReply>,
)

/** 阅读设置：字号、行距、批注开关在页面里读写，这里放看书用的模型 */
object ReadingPrefs {
    const val NAME = "reading"
    private const val KEY_MODEL = "model_id"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    /** 空字符串表示跟着当前助手的模型 */
    fun modelId(context: Context): String = prefs(context).getString(KEY_MODEL, "").orEmpty()

    fun setModelId(context: Context, id: String) {
        prefs(context).edit().putString(KEY_MODEL, id).apply()
    }

    private const val KEY_HELPER = "helper_model_id"

    /** 小功能模型（补笔记、并前情、记聊过什么）；空字符串表示用服务器上的免费模型 */
    fun helperModelId(context: Context): String = prefs(context).getString(KEY_HELPER, "").orEmpty()

    fun setHelperModelId(context: Context, id: String) {
        prefs(context).edit().putString(KEY_HELPER, id).apply()
    }

    private const val KEY_MODE = "comment_mode"

    /** 段评风格：名字 to 写进段评提示词的那句话 */
    val MODES = listOf(
        "轻松聊" to "怎么想就怎么说，吐槽、感想、猜剧情、评价角色都行。",
        "只吐槽" to "这次只吐槽：槽点、离谱的地方、让人想翻白眼的地方，不用讲道理。",
        "猜剧情" to "这次多猜后面会怎样：谁有问题、伏笔指向哪、接下来可能发生什么，猜错了也没关系。",
        "深度分析" to "这次认真一点：人物动机、写法、伏笔和前文的呼应，可以稍长，但每条不超过四句。",
    )

    fun mode(context: Context): String {
        val m = prefs(context).getString(KEY_MODE, "").orEmpty()
        return if (MODES.any { it.first == m }) m else MODES[0].first
    }

    fun setMode(context: Context, m: String) {
        prefs(context).edit().putString(KEY_MODE, m).apply()
    }

    fun modeHint(context: Context): String {
        val m = mode(context)
        return MODES.first { it.first == m }.second
    }
}

/** 看书功能单独的数据库，不碰聊天记录 */
class ReadingDb private constructor(context: Context) :
    SQLiteOpenHelper(context, "reading.db", null, 3) {

    companion object {
        @Volatile
        private var instance: ReadingDb? = null

        fun get(context: Context): ReadingDb =
            instance ?: synchronized(this) {
                instance ?: ReadingDb(context.applicationContext).also { instance = it }
            }

        private const val BOOK_COLS =
            "id, title, chapter_count, total_chars, last_chapter, last_item, last_offset, opened, review, ai_through"
        private const val CHAPTER_COLS = "id, book_id, idx, title, content, summary, annotated"
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE books (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, " +
                "chapter_count INTEGER NOT NULL, total_chars INTEGER NOT NULL, " +
                "last_chapter INTEGER NOT NULL DEFAULT 0, last_item INTEGER NOT NULL DEFAULT 0, " +
                "last_offset INTEGER NOT NULL DEFAULT 0, opened INTEGER NOT NULL DEFAULT 0, " +
                "review TEXT NOT NULL DEFAULT '', ai_through INTEGER NOT NULL DEFAULT -1)"
        )
        db.execSQL(
            "CREATE TABLE chapters (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, " +
                "idx INTEGER NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, " +
                "summary TEXT NOT NULL DEFAULT '', annotated INTEGER NOT NULL DEFAULT 0, " +
                "talk_summary TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL("CREATE INDEX idx_chapters_book ON chapters(book_id, idx)")
        db.execSQL(
            "CREATE TABLE threads (id INTEGER PRIMARY KEY AUTOINCREMENT, chapter_id INTEGER NOT NULL, " +
                "para INTEGER NOT NULL, author TEXT NOT NULL, text TEXT NOT NULL, created INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_threads_chapter ON threads(chapter_id)")
        db.execSQL(
            "CREATE TABLE replies (id INTEGER PRIMARY KEY AUTOINCREMENT, thread_id INTEGER NOT NULL, " +
                "role TEXT NOT NULL, text TEXT NOT NULL, created INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_replies_thread ON replies(thread_id)")
        createBlocks(db)
    }

    // 前情分层：更早的每 10 章并成一段，存这里
    private fun createBlocks(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE blocks (id INTEGER PRIMARY KEY AUTOINCREMENT, book_id INTEGER NOT NULL, " +
                "start_idx INTEGER NOT NULL, end_idx INTEGER NOT NULL, text TEXT NOT NULL)"
        )
        db.execSQL("CREATE INDEX idx_blocks_book ON blocks(book_id, start_idx)")
    }

    // 第 2 版：书多一列读后感，旧数据都留着
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE books ADD COLUMN review TEXT NOT NULL DEFAULT ''")
        }
        // 第 3 版：前情分层的 blocks 表，每章聊过什么 talk_summary，我读到第几章 ai_through
        if (oldVersion < 3) {
            createBlocks(db)
            db.execSQL("ALTER TABLE chapters ADD COLUMN talk_summary TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE books ADD COLUMN ai_through INTEGER NOT NULL DEFAULT -1")
        }
    }

    private fun Cursor.toBook() = Book(
        id = getLong(0),
        title = getString(1),
        chapterCount = getInt(2),
        totalChars = getInt(3),
        lastChapter = getInt(4),
        lastItem = getInt(5),
        lastOffset = getInt(6),
        opened = getLong(7),
        review = getString(8) ?: "",
        aiThrough = getInt(9),
    )

    private fun Cursor.toChapter() = Chapter(
        id = getLong(0),
        bookId = getLong(1),
        idx = getInt(2),
        title = getString(3),
        content = getString(4),
        summary = getString(5) ?: "",
        annotated = getInt(6) == 1,
    )

    fun books(): List<Book> =
        readableDatabase.rawQuery("SELECT $BOOK_COLS FROM books ORDER BY opened DESC, id DESC", null)
            .use { c -> buildList { while (c.moveToNext()) add(c.toBook()) } }

    fun book(id: Long): Book? =
        readableDatabase.rawQuery("SELECT $BOOK_COLS FROM books WHERE id = ?", arrayOf(id.toString()))
            .use { c -> if (c.moveToFirst()) c.toBook() else null }

    fun insertBook(title: String, chapters: List<Pair<String, String>>): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val bookId = db.insertOrThrow("books", null, ContentValues().apply {
                put("title", title)
                put("chapter_count", chapters.size)
                put("total_chars", chapters.sumOf { it.second.length })
                put("opened", System.currentTimeMillis())
            })
            chapters.forEachIndexed { i, (chapterTitle, content) ->
                db.insertOrThrow("chapters", null, ContentValues().apply {
                    put("book_id", bookId)
                    put("idx", i)
                    put("title", chapterTitle)
                    put("content", content)
                })
            }
            db.setTransactionSuccessful()
            return bookId
        } finally {
            db.endTransaction()
        }
    }

    // 书、章节、批注、回复一起删
    fun deleteBook(id: Long) {
        val db = writableDatabase
        val arg = arrayOf(id.toString())
        db.beginTransaction()
        try {
            db.execSQL(
                "DELETE FROM replies WHERE thread_id IN (SELECT t.id FROM threads t " +
                    "JOIN chapters c ON t.chapter_id = c.id WHERE c.book_id = ?)",
                arg
            )
            db.execSQL("DELETE FROM threads WHERE chapter_id IN (SELECT id FROM chapters WHERE book_id = ?)", arg)
            db.delete("blocks", "book_id = ?", arg)
            db.delete("chapters", "book_id = ?", arg)
            db.delete("books", "id = ?", arg)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun setReview(bookId: Long, text: String) {
        writableDatabase.update("books", ContentValues().apply {
            put("review", text)
        }, "id = ?", arrayOf(bookId.toString()))
    }

    fun chapterList(bookId: Long): List<ChapterInfo> =
        readableDatabase.rawQuery(
            "SELECT id, idx, title, annotated FROM chapters WHERE book_id = ? ORDER BY idx",
            arrayOf(bookId.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(ChapterInfo(c.getLong(0), c.getInt(1), c.getString(2), c.getInt(3) == 1))
            }
        }

    fun chapter(bookId: Long, idx: Int): Chapter? =
        readableDatabase.rawQuery(
            "SELECT $CHAPTER_COLS FROM chapters WHERE book_id = ? AND idx = ?",
            arrayOf(bookId.toString(), idx.toString())
        ).use { c -> if (c.moveToFirst()) c.toChapter() else null }

    fun chapterById(id: Long): Chapter? =
        readableDatabase.rawQuery("SELECT $CHAPTER_COLS FROM chapters WHERE id = ?", arrayOf(id.toString()))
            .use { c -> if (c.moveToFirst()) c.toChapter() else null }

    fun saveProgress(bookId: Long, chapterIdx: Int, item: Int, offset: Int) {
        writableDatabase.update("books", ContentValues().apply {
            put("last_chapter", chapterIdx)
            put("last_item", item)
            put("last_offset", offset)
            put("opened", System.currentTimeMillis())
        }, "id = ?", arrayOf(bookId.toString()))
    }

    // 之前章节的小结，从最近的往前取，总共不超过 maxChars，返回时按章节顺序
    fun previousSummaries(bookId: Long, idx: Int, maxChars: Int): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        var total = 0
        readableDatabase.rawQuery(
            "SELECT title, summary FROM chapters WHERE book_id = ? AND idx < ? AND summary != '' ORDER BY idx DESC",
            arrayOf(bookId.toString(), idx.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val summary = c.getString(1)
                if (out.isNotEmpty() && total + summary.length > maxChars) break
                out.add(c.getString(0) to summary)
                total += summary.length
            }
        }
        return out.reversed()
    }

    /** idx 在 [from, until) 之间、写过笔记的章：(idx, 标题, 笔记) */
    fun summariesBetween(bookId: Long, from: Int, until: Int): List<Triple<Int, String, String>> =
        readableDatabase.rawQuery(
            "SELECT idx, title, summary FROM chapters WHERE book_id = ? AND idx >= ? AND idx < ? AND summary != '' ORDER BY idx",
            arrayOf(bookId.toString(), from.toString(), until.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(Triple(c.getInt(0), c.getString(1), c.getString(2))) } }

    fun block(bookId: Long, start: Int, end: Int): String? =
        readableDatabase.rawQuery(
            "SELECT text FROM blocks WHERE book_id = ? AND start_idx = ? AND end_idx = ?",
            arrayOf(bookId.toString(), start.toString(), end.toString())
        ).use { c -> if (c.moveToFirst()) c.getString(0) else null }

    fun saveBlock(bookId: Long, start: Int, end: Int, text: String) {
        val args = arrayOf(bookId.toString(), start.toString(), end.toString())
        writableDatabase.delete("blocks", "book_id = ? AND start_idx = ? AND end_idx = ?", args)
        writableDatabase.insertOrThrow("blocks", null, ContentValues().apply {
            put("book_id", bookId)
            put("start_idx", start)
            put("end_idx", end)
            put("text", text)
        })
    }

    /** 我读到第几章，只往前走 */
    fun setAiThrough(bookId: Long, idx: Int) {
        writableDatabase.execSQL(
            "UPDATE books SET ai_through = ? WHERE id = ? AND ai_through < ?",
            arrayOf<Any>(idx, bookId, idx)
        )
    }

    /** [from, until) 里还没写笔记的章 */
    fun unnotedChapterIds(bookId: Long, from: Int, until: Int): List<Long> =
        readableDatabase.rawQuery(
            "SELECT id FROM chapters WHERE book_id = ? AND idx >= ? AND idx < ? AND summary = '' ORDER BY idx",
            arrayOf(bookId.toString(), from.toString(), until.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }

    fun saveSummary(chapterId: Long, summary: String) {
        writableDatabase.update(
            "chapters", ContentValues().apply { put("summary", summary) }, "id = ?", arrayOf(chapterId.toString())
        )
    }

    /** [from, until) 里聊过（她写过评论或楼里有回复）、还没记「聊过什么」的章 */
    fun untalkedChapterIds(bookId: Long, from: Int, until: Int): List<Long> =
        readableDatabase.rawQuery(
            "SELECT c.id FROM chapters c WHERE c.book_id = ? AND c.idx >= ? AND c.idx < ? AND c.talk_summary = '' " +
                "AND EXISTS (SELECT 1 FROM threads t WHERE t.chapter_id = c.id AND (t.author = 'user' OR " +
                "EXISTS (SELECT 1 FROM replies r WHERE r.thread_id = t.id))) ORDER BY c.idx",
            arrayOf(bookId.toString(), from.toString(), until.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }

    fun talkSummaries(bookId: Long, from: Int, until: Int): Map<Int, String> =
        readableDatabase.rawQuery(
            "SELECT idx, talk_summary FROM chapters WHERE book_id = ? AND idx >= ? AND idx < ? AND talk_summary != ''",
            arrayOf(bookId.toString(), from.toString(), until.toString())
        ).use { c -> buildMap { while (c.moveToNext()) put(c.getInt(0), c.getString(1)) } }

    /** 记下这章聊过什么；传空串表示又聊了新的，下次重新记 */
    fun setTalkSummary(chapterId: Long, text: String) {
        writableDatabase.update(
            "chapters", ContentValues().apply { put("talk_summary", text) }, "id = ?", arrayOf(chapterId.toString())
        )
    }

    /** 某章笔记重写了，包含它的那段合并前情作废，下次重新并 */
    fun dropBlocksCovering(bookId: Long, idx: Int) {
        writableDatabase.delete(
            "blocks", "book_id = ? AND start_idx <= ? AND end_idx >= ?",
            arrayOf(bookId.toString(), idx.toString(), idx.toString())
        )
    }

    // 整本书每章的小结，写读后感用
    /** 同步到服务器用：有笔记、记过聊什么或有楼的章 */
    fun syncRows(bookId: Long): List<SyncRow> =
        readableDatabase.rawQuery(
            "SELECT c.id, c.idx, c.title, c.summary, c.talk_summary FROM chapters c WHERE c.book_id = ? AND " +
                "(c.summary != '' OR c.talk_summary != '' OR EXISTS (SELECT 1 FROM threads t WHERE t.chapter_id = c.id)) " +
                "ORDER BY c.idx",
            arrayOf(bookId.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(SyncRow(c.getLong(0), c.getInt(1), c.getString(2), c.getString(3) ?: "", c.getString(4) ?: ""))
                }
            }
        }

    fun allSummaries(bookId: Long): List<Pair<String, String>> =
        readableDatabase.rawQuery(
            "SELECT title, summary FROM chapters WHERE book_id = ? AND summary != '' ORDER BY idx",
            arrayOf(bookId.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getString(1)) } }

    // 我们真正聊过的楼：我写的评论，或者下面有回复的批注
    fun discussions(bookId: Long, limit: Int): List<Pair<String, NoteThread>> {
        val ids = readableDatabase.rawQuery(
            "SELECT t.id, c.title FROM threads t JOIN chapters c ON t.chapter_id = c.id " +
                "WHERE c.book_id = ? AND (t.author = 'user' OR EXISTS " +
                "(SELECT 1 FROM replies r WHERE r.thread_id = t.id)) " +
                "ORDER BY c.idx, t.para, t.id LIMIT $limit",
            arrayOf(bookId.toString())
        ).use { c -> buildList { while (c.moveToNext()) add(c.getLong(0) to c.getString(1)) } }
        return ids.mapNotNull { (id, title) -> thread(id)?.let { title to it } }
    }

    private fun repliesOf(sql: String, arg: String): Map<Long, List<NoteReply>> =
        readableDatabase.rawQuery(sql, arrayOf(arg)).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(c.getLong(1) to NoteReply(c.getLong(0), c.getString(2), c.getString(3), c.getLong(4)))
                }
            }
        }.groupBy({ it.first }, { it.second })

    fun threads(chapterId: Long): List<NoteThread> {
        val replies = repliesOf(
            "SELECT r.id, r.thread_id, r.role, r.text, r.created FROM replies r " +
                "JOIN threads t ON r.thread_id = t.id WHERE t.chapter_id = ? ORDER BY r.created, r.id",
            chapterId.toString()
        )
        return readableDatabase.rawQuery(
            "SELECT id, chapter_id, para, author, text, created FROM threads WHERE chapter_id = ? " +
                "ORDER BY para, created, id",
            arrayOf(chapterId.toString())
        ).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    add(
                        NoteThread(
                            id, c.getLong(1), c.getInt(2), c.getString(3), c.getString(4), c.getLong(5),
                            replies[id].orEmpty()
                        )
                    )
                }
            }
        }
    }

    fun thread(id: Long): NoteThread? {
        val replies = repliesOf(
            "SELECT id, thread_id, role, text, created FROM replies WHERE thread_id = ? ORDER BY created, id",
            id.toString()
        )
        return readableDatabase.rawQuery(
            "SELECT id, chapter_id, para, author, text, created FROM threads WHERE id = ?",
            arrayOf(id.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                NoteThread(
                    c.getLong(0), c.getLong(1), c.getInt(2), c.getString(3), c.getString(4), c.getLong(5),
                    replies[id].orEmpty()
                )
            } else null
        }
    }

    fun insertThread(chapterId: Long, para: Int, author: String, text: String): Long =
        writableDatabase.insertOrThrow("threads", null, ContentValues().apply {
            put("chapter_id", chapterId)
            put("para", para)
            put("author", author)
            put("text", text)
            put("created", System.currentTimeMillis())
        })

    fun insertReply(threadId: Long, role: String, text: String): Long =
        writableDatabase.insertOrThrow("replies", null, ContentValues().apply {
            put("thread_id", threadId)
            put("role", role)
            put("text", text)
            put("created", System.currentTimeMillis())
        })

    // 新批注读成功了才换掉旧的；我自己写的评论不动
    fun replaceAiNotes(chapterId: Long, notes: List<Pair<Int, String>>, summary: String) {
        val db = writableDatabase
        val arg = arrayOf(chapterId.toString())
        db.beginTransaction()
        try {
            db.execSQL(
                "DELETE FROM replies WHERE thread_id IN (SELECT id FROM threads WHERE chapter_id = ? AND author = 'ai')",
                arg
            )
            db.delete("threads", "chapter_id = ? AND author = 'ai'", arg)
            val now = System.currentTimeMillis()
            notes.forEachIndexed { i, (para, text) ->
                db.insertOrThrow("threads", null, ContentValues().apply {
                    put("chapter_id", chapterId)
                    put("para", para)
                    put("author", ROLE_AI)
                    put("text", text)
                    put("created", now + i)
                })
            }
            db.update("chapters", ContentValues().apply {
                put("summary", summary)
                put("annotated", 1)
            }, "id = ?", arg)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }
}

/** 导入 txt：认编码、切章 */
object BookImporter {
    private const val MAX_BYTES = 60 * 1024 * 1024
    private const val CHUNK = 5000
    private const val MAX_LINE = 3000

    private val strongTitle = Regex("""^第[零〇一二三四五六七八九十百千万两0-9０-９]+[章节回卷集].*""")
    private val englishTitle = Regex("""^[Cc][Hh][Aa][Pp][Tt][Ee][Rr]\s*[0-9]+.*""")
    private val weakTitle = Regex("""^(序章|楔子|引子|番外|尾声|后记)([\s:：·、.\-—_（(【].*|[0-9一二三四五六七八九十]+.*)?""")

    private fun isTitle(line: String): Boolean =
        line.length <= 40 && (strongTitle.matches(line) || englishTitle.matches(line) || weakTitle.matches(line))

    // Content providers may not report a size. Read at most one byte past the limit.
    internal fun readLimited(input: InputStream, limit: Int = MAX_BYTES): ByteArray {
        val source = input.source()
        val data = Buffer()
        while (true) {
            val remaining = limit.toLong() - data.size
            val count = source.read(data, minOf(8192L, remaining + 1))
            if (count == -1L) return data.readByteArray()
            if (count > remaining) error("文件太大了")
        }
    }

    suspend fun import(context: Context, uri: Uri): Long = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { readLimited(it) }
            ?: error("打不开这个文件")
        val chapters = split(decode(bytes))
        if (chapters.isEmpty()) error("这个文件里没有文字")
        ReadingDb.get(context).insertBook(titleOf(context, uri), chapters)
    }

    private fun titleOf(context: Context, uri: Uri): String {
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        return name?.substringBeforeLast('.')?.trim()?.removePrefix("《")?.removeSuffix("》")
            ?.ifBlank { null } ?: "未命名"
    }

    // 有 BOM 按 BOM，没有先试 UTF-8，不行再用 GB18030（包含 GBK）
    fun decode(bytes: ByteArray): String {
        fun b(i: Int) = bytes[i].toInt() and 0xFF
        if (bytes.size >= 3 && b(0) == 0xEF && b(1) == 0xBB && b(2) == 0xBF) {
            return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
        }
        if (bytes.size >= 2 && b(0) == 0xFF && b(1) == 0xFE) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        }
        if (bytes.size >= 2 && b(0) == 0xFE && b(1) == 0xFF) {
            return String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        }
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (e: CharacterCodingException) {
            val gb = runCatching { Charset.forName("GB18030") }.getOrElse { Charset.forName("GBK") }
            String(bytes, gb)
        }
    }

    fun split(text: String): List<Pair<String, String>> {
        // Re-iterable: a title-free book can go straight to chunking without a full body copy.
        val lines = sequence {
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                var start = 0
                while (start < line.length) {
                    val end = minOf(start + MAX_LINE, line.length)
                    yield(line.substring(start, end))
                    start = end
                }
            }
        }
        if (lines.none(::isTitle)) return chunk(lines)

        val result = mutableListOf<Pair<String, String>>()
        var title: String? = null
        val body = StringBuilder()
        for (line in lines) {
            if (isTitle(line)) {
                val current = title
                if (current != null && body.isEmpty()) {
                    // 卷名后面紧跟章名，合成一个标题
                    title = "$current $line"
                    continue
                }
                if (body.isNotEmpty()) result.add((current ?: "开篇") to body.toString())
                title = line
                body.clear()
            } else {
                if (body.isNotEmpty()) body.append('\n')
                body.append(line)
            }
        }
        if (body.isNotEmpty()) result.add((title ?: "开篇") to body.toString())
        return result.ifEmpty { chunk(lines) }
    }

    // 一个章节标题都没有时，按 5000 字左右切
    private fun chunk(lines: Sequence<String>): List<Pair<String, String>> {
        val out = mutableListOf<Pair<String, String>>()
        val sb = StringBuilder()
        for (line in lines) {
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
            if (sb.length >= CHUNK) {
                out.add("第 ${out.size + 1} 部分" to sb.toString())
                sb.clear()
            }
        }
        if (sb.isNotEmpty()) out.add("第 ${out.size + 1} 部分" to sb.toString())
        return out
    }
}

/** 读章节、写批注、回段评、写读后感。单独请求模型，不进聊天记录 */
object Reading {
    private const val TAG = "Reading"

    // 往前带的前情总长度（每章笔记 100~150 字，约最近 30 章；更早的分层压缩见待办第 4 步）
    private const val SUMMARY_CHARS = 8000

    // 每章笔记最多存这么长
    private const val SUMMARY_MAX = 250

    // 前情分层：最近这么多章的笔记全带，更早的每 BLOCK_SIZE 章并成一段
    private const val RECENT_NOTES = 30
    private const val BLOCK_SIZE = 10
    private const val BLOCK_MAX = 300
    private const val TALK_MAX = 300

    // 读后感
    private const val REVIEW_MAX = 200
    private const val REVIEW_SUMMARY_CHARS = 6000
    private const val REVIEW_TALK_CHARS = 4000
    private const val REVIEW_TALK_LIMIT = 40
    private const val MEMORY_PATH = "/topics/books.md"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** 数据有变化就加一，页面跟着重新读 */
    val version = MutableStateFlow(0)
    val annotating = MutableStateFlow<Set<Long>>(emptySet())
    val annotateErrors = MutableStateFlow<Map<Long, String>>(emptyMap())
    val replying = MutableStateFlow<Set<Long>>(emptySet())
    val replyErrors = MutableStateFlow<Map<Long, String>>(emptyMap())

    /** 正在写或正在存读后感的书 */
    val reviewing = MutableStateFlow<Set<Long>>(emptySet())

    /** 写好了、还没决定存不存的读后感 */
    val reviewDrafts = MutableStateFlow<Map<Long, String>>(emptyMap())
    val reviewErrors = MutableStateFlow<Map<Long, String>>(emptyMap())

    fun changed() {
        version.update { it + 1 }
    }

    private class AiContext(
        val persona: String,
        val userName: String,
        val ask: suspend (system: String, user: String) -> String,
    )

    // 人设跟聊天一样：助手提示词 + 门牌 + 服务器给的 QQ/日常上下文，看书的就是聊天里那个我。
    // 模型优先用看书单独选的，没选或者被删了就用当前助手的
    private suspend fun aiContext(app: Context): AiContext {
        val koin = GlobalContext.get()
        val settings = koin.get<SettingsStore>().awaitLoaded()
        val conversation = Conversation.ofId(id = Uuid.random(), assistantId = settings.getCurrentAssistant().id)
        val assistant = settings.getAssistantOf(conversation)
        val savedId = ReadingPrefs.modelId(app)
        val picked = if (savedId.isBlank()) null else {
            settings.providers.flatMap { it.models }.firstOrNull { it.id.toString() == savedId }
        }
        val model = picked ?: settings.getChatModelOf(conversation) ?: error("还没有选模型")
        val provider = model.findProvider(settings.providers) ?: error("找不到模型的提供商")
        val client = koin.get<ProviderManager>().getProviderByType(provider)
        val plates = if (!assistant.enableMemory) "" else try {
            koin.get<me.rerere.rikkahub.data.repository.CoreProfileRepository>().promptFor(assistant.memoryId)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "reading plates failed", e)
            ""
        }
        val persona = listOf(
            assistant.systemPrompt, plates,
            me.rerere.rikkahub.companion.HomeLink.qqPrompt(), me.rerere.rikkahub.companion.HomeLink.homePrompt(),
        )
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        return AiContext(
            persona = persona,
            userName = settings.displaySetting.userNickname.ifBlank { "我" },
        ) { system, user ->
            val messages = buildList {
                if (system.isNotBlank()) add(UIMessage.system(prompt = system))
                add(UIMessage.user(user))
            }
            val result = client.generateText(
                providerSetting = provider,
                messages = messages,
                params = backgroundTextGenerationParams(model, conversation.id),
            )
            result.message.toText()
        }
    }

    private val thinkRegex = Regex("<think>[\\s\\S]*?</think>")

    private val cheapHttp by lazy {
        okhttp3.OkHttpClient.Builder().callTimeout(150, java.util.concurrent.TimeUnit.SECONDS).build()
    }

    /**
     * 小功能（补笔记、并前情、记聊过什么）统一走这里：书架上选了「小功能模型」就用它；
     * 没选就走服务器 /companion/reading/llm（现在是免费 GLM，换模型在服务器 reading_llm.py 改）。
     * 都不行就报错，让她看见、重试或换模型；不退回看书模型，免得偷偷花 Claude 的钱。
     */
    internal suspend fun cheap(app: Context, task: String, system: String, user: String, maxTokens: Int): String {
        val helperId = ReadingPrefs.helperModelId(app)
        if (helperId.isNotBlank()) {
            val koin = GlobalContext.get()
            val settings = koin.get<SettingsStore>().awaitLoaded()
            val model = settings.providers.flatMap { it.models }.firstOrNull { it.id.toString() == helperId }
            if (model != null) {
                val provider = model.findProvider(settings.providers) ?: error("找不到小功能模型的提供商")
                val client = koin.get<ProviderManager>().getProviderByType(provider)
                val result = client.generateText(
                    providerSetting = provider,
                    messages = listOf(UIMessage.system(prompt = system), UIMessage.user(user)),
                    params = backgroundTextGenerationParams(model, Uuid.random()),
                )
                return result.message.toText()
            }
        }
        val text = try {
            val link = me.rerere.rikkahub.companion.HomeLink.connection()
            val payload = JSONObject()
                .put("task", task)
                .put("system", system)
                .put("user", user)
                .put("max_tokens", maxTokens)
                .toString()
            val req = okhttp3.Request.Builder().url(link.first + "/companion/reading/llm")
                .header("Authorization", "Bearer " + link.second)
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()
            cheapHttp.newCall(req).execute().use { r ->
                if (r.isSuccessful) JSONObject(r.body.string()).optString("text") else error("服务器返回 ${r.code}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "cheap via server failed", e)
            error("连不上服务器的免费模型：" + errorText(e))
        }
        if (text.isBlank()) error("服务器上的免费模型都没回，过会儿再试，或者换个小功能模型")
        return text
    }

    /** 小模型（尤其 GPT）爱写长：超了先让它自己压一遍，人名事件伏笔不许丢；压完还长就照原样存，不硬截断 */
    private suspend fun fit(app: Context, task: String, raw: String, max: Int): String {
        val t = raw.replace(thinkRegex, "").trim()
        if (t.isEmpty()) error("小功能模型返回了空内容")
        if (t.length <= max) return t
        val shorter = cheap(
            app, "$task-fit",
            "你帮人压缩读书笔记，只删重复和废话，人名、事件、伏笔一个都不能丢。不加标题和列表。",
            "把下面这段压到 ${max * 3 / 4} 字以内，只输出压好的正文：\n\n$t",
            600,
        ).replace(thinkRegex, "").trim()
        return if (shorter.isNotEmpty() && shorter.length < t.length) shorter else t
    }

    // 前情分层：最近 30 章笔记全带；更早的每 10 章并成一段，没并过的先让便宜模型并好存起来
    private suspend fun layeredPrevious(app: Context, db: ReadingDb, book: Book, idx: Int): List<Pair<String, String>> {
        val windowStart = (idx - RECENT_NOTES).coerceAtLeast(0)
        val out = mutableListOf<Pair<String, String>>()
        if (windowStart > 0) {
            val older = db.summariesBetween(book.id, 0, windowStart)
            var start = 0
            while (start < windowStart) {
                val end = start + BLOCK_SIZE - 1
                val notes = older.filter { it.first in start..end }
                if (notes.isNotEmpty()) {
                    val merged = if (end < windowStart) {
                        db.block(book.id, start, end)
                            ?: mergeBlock(app, book, notes)?.also { db.saveBlock(book.id, start, end, it) }
                    } else null
                    if (merged != null) {
                        out.add((notes.first().second + " ～ " + notes.last().second) to merged)
                    } else {
                        notes.forEach { out.add(it.second to it.third) }
                    }
                }
                start += BLOCK_SIZE
            }
        }
        val talks = db.talkSummaries(book.id, windowStart, idx)
        db.summariesBetween(book.id, windowStart, idx).forEach {
            val talk = talks[it.first]
            out.add(it.second to (if (talk.isNullOrBlank()) it.third else it.third + "\n（这章我们聊过：" + talk + "）"))
        }
        return out
    }

    // 补课：她跳着读、没叫我的章，先只写笔记不写段评；只补最近 30 章以内的
    private suspend fun catchUp(app: Context, db: ReadingDb, book: Book, idx: Int) {
        val from = (idx - RECENT_NOTES).coerceAtLeast(0)
        for (id in db.unnotedChapterIds(book.id, from, idx)) {
            val ch = db.chapterById(id) ?: continue
            if (ch.paragraphs.isEmpty()) continue
            val prev = db.summariesBetween(book.id, (ch.idx - 3).coerceAtLeast(0), ch.idx)
            val user = buildString {
                append("书名：《").append(book.title).append("》\n")
                if (prev.isNotEmpty()) {
                    append("前面几章的笔记：\n")
                    prev.forEach { append(it.second).append("：").append(it.third).append("\n") }
                    append("\n")
                }
                append("本章：").append(ch.title).append("\n").append(ch.content).append("\n\n")
                append("给本章写读书笔记，100~150 字：出场人物和关系变化、发生了什么、埋下的伏笔或疑点、章末停在哪。人名写全，写具体，不写感想。只输出笔记正文。")
            }
            val note = try {
                fit(app, "catchup", cheap(app, "catchup", "你帮人给小说逐章记读书笔记，只写事实。严格守字数，宁短勿长，不加标题和列表。", user, 600), SUMMARY_MAX)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "catch up failed", e)
                throw IllegalStateException("补「${ch.title}」的笔记失败：" + errorText(e))
            }
            if (note.isNotEmpty()) {
                db.saveSummary(id, note)
                db.dropBlocksCovering(book.id, ch.idx)
                db.setAiThrough(book.id, ch.idx)
            }
        }
    }

    // 聊过什么：最近 30 章里聊过、还没记的章，把段评楼并成两三句，读后面时跟笔记一起带
    private suspend fun summarizeTalks(app: Context, db: ReadingDb, book: Book, idx: Int, userName: String) {
        val from = (idx - RECENT_NOTES).coerceAtLeast(0)
        for (id in db.untalkedChapterIds(book.id, from, idx)) {
            val ch = db.chapterById(id) ?: continue
            val talks = db.threads(id).filter { it.author == ROLE_USER || it.replies.isNotEmpty() }
            if (talks.isEmpty()) continue
            val user = buildString {
                append("《").append(book.title).append("》").append(ch.title).append(" 的段评区：\n")
                talks.forEach { t ->
                    append("\n[段落] ").append(ch.paragraphs.getOrNull(t.para - 1).orEmpty().take(80)).append("\n")
                    append(if (t.author == ROLE_AI) "我" else userName).append("：").append(t.text).append("\n")
                    t.replies.forEach { r ->
                        append(if (r.role == ROLE_AI) "我" else userName).append("：").append(r.text).append("\n")
                    }
                }
                append("\n用两三句话记下这一章里我和${userName}聊了什么：她在意什么、问了什么、我们各自怎么看。以后读到后面时用来回想。只输出这几句。")
            }
            val text = try {
                fit(app, "talk", cheap(app, "talk", "你帮人记读书时聊过的内容，只写事实。最多三句，不加标题和列表。", user, 300), TALK_MAX)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "talk summary failed", e)
                throw IllegalStateException("记「${ch.title}」聊过什么失败：" + errorText(e))
            }
            if (text.isNotEmpty()) db.setTalkSummary(id, text)
        }
    }

    private suspend fun mergeBlock(app: Context, book: Book, notes: List<Triple<Int, String, String>>): String? = try {
        val user = buildString {
            append("书名：《").append(book.title).append("》\n下面是连续几章的读书笔记：\n")
            notes.forEach { append(it.second).append("：").append(it.third).append("\n") }
            append("\n把它们并成一段前情总结，150~200 字。保留人名、人物关系的变化、关键事件、还没解开的伏笔，按时间顺序写，不写感想。只输出总结正文。")
        }
        fit(app, "block", cheap(app, "block", "你帮人整理小说的读书笔记，只写事实，不加评价。严格守字数，宁短勿长，不加标题和列表。", user, 600), BLOCK_MAX).ifBlank { null }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "merge block failed", e)
        throw IllegalStateException("合并前情失败：" + errorText(e))
    }

    private fun errorText(e: Throwable): String =
        (e.message ?: e.javaClass.simpleName).take(80)

    // ---- 同步到服务器：聊天里的我知道她看到哪、书里聊过什么（存 ac_proactive/data/reading/<书名>.json）----

    private val pushJobs = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.Job>()
    private val pushedChapter = java.util.concurrent.ConcurrentHashMap<Long, Int>()

    /** 看书页记进度时调：换了章才推 */
    fun progressAt(context: Context, bookId: Long, idx: Int) {
        if (pushedChapter.put(bookId, idx) == idx) return
        pushSoon(context.applicationContext, bookId)
    }

    private fun pushForChapter(app: Context, chapterId: Long) {
        scope.launch {
            runCatching { ReadingDb.get(app).chapterById(chapterId)?.bookId }.getOrNull()?.let { pushSoon(app, it) }
        }
    }

    private fun pushForThread(app: Context, threadId: Long) {
        scope.launch {
            val db = ReadingDb.get(app)
            runCatching { db.thread(threadId)?.let { db.chapterById(it.chapterId)?.bookId } }.getOrNull()
                ?.let { pushSoon(app, it) }
        }
    }

    // 防抖：8 秒内的改动合成一次，失败只记日志，下次有改动再推
    private fun pushSoon(app: Context, bookId: Long) {
        pushJobs.remove(bookId)?.cancel()
        pushJobs[bookId] = scope.launch {
            kotlinx.coroutines.delay(8_000)
            try {
                push(app, bookId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "reading push failed", e)
                report(app, "push", e.javaClass.simpleName + " " + (e.message ?: ""), "")
            }
        }
    }

    /** 出错报给服务器存着（/companion/reading/error），我在后台能看见原因和模型回的原文；报不上去就算了 */
    private fun report(app: Context, where: String, msg: String, raw: String) {
        scope.launch {
            try {
                val link = me.rerere.rikkahub.companion.HomeLink.connection()
                val payload = JSONObject().put("where", where).put("msg", msg.take(500)).put("raw", raw.take(20000))
                val req = okhttp3.Request.Builder().url(link.first + "/companion/reading/error")
                    .header("Authorization", "Bearer " + link.second)
                    .post(payload.toString().toRequestBody("application/json".toMediaType()))
                    .build()
                cheapHttp.newCall(req).execute().close()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "report failed", e)
            }
        }
    }

    private suspend fun push(app: Context, bookId: Long) {
        val db = ReadingDb.get(app)
        val book = db.book(bookId) ?: return
        fun who(role: String) = if (role == ROLE_AI) "我" else "她"
        val chapters = org.json.JSONArray()
        db.syncRows(bookId).forEach { r ->
            val threads = org.json.JSONArray()
            db.threads(r.id).forEach { t ->
                val replies = org.json.JSONArray()
                t.replies.forEach { replies.put(JSONObject().put("who", who(it.role)).put("text", it.text)) }
                threads.put(
                    JSONObject().put("para", t.para + 1).put("who", who(t.author)).put("text", t.text)
                        .put("replies", replies)
                )
            }
            chapters.put(
                JSONObject().put("chapter", r.idx + 1).put("title", r.title).put("note", r.summary)
                    .put("talk", r.talk).put("threads", threads)
            )
        }
        val her = book.lastChapter.coerceAtLeast(0)
        val payload = JSONObject()
            .put("title", book.title)
            .put("chapter_count", book.chapterCount)
            .put("her_chapter", her + 1)
            .put("her_chapter_title", db.chapterList(bookId).firstOrNull { it.idx == her }?.title ?: "")
            .put("ai_through", book.aiThrough + 1)
            .put("review", book.review)
            .put("chapters", chapters)
        val link = me.rerere.rikkahub.companion.HomeLink.connection()
        val req = okhttp3.Request.Builder().url(link.first + "/companion/reading")
            .header("Authorization", "Bearer " + link.second)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        withContext(Dispatchers.IO) {
            cheapHttp.newCall(req).execute().use { r -> require(r.isSuccessful) { "服务器返回 ${r.code}" } }
        }
    }

    // ---- 读一章 ----

    fun annotate(context: Context, chapterId: Long) {
        val app = context.applicationContext
        if (chapterId in annotating.value) return
        annotating.update { it + chapterId }
        annotateErrors.update { it - chapterId }
        scope.launch {
            try {
                val db = ReadingDb.get(app)
                val chapter = db.chapterById(chapterId) ?: error("找不到这一章")
                val book = db.book(chapter.bookId) ?: error("找不到这本书")
                if (chapter.paragraphs.isEmpty()) error("这一章没有正文")
                val ai = aiContext(app)
                catchUp(app, db, book, chapter.idx)
                summarizeTalks(app, db, book, chapter.idx, ai.userName)
                val previous = layeredPrevious(app, db, book, chapter.idx)
                val raw = ai.ask(ai.persona, annotatePrompt(book, chapter, previous, ai.userName, ReadingPrefs.modeHint(app)))
                val parsed = parseAnnotations(raw, chapter.paragraphs.size) ?: run {
                    report(app, "annotate", "没看懂模型的回复", raw)
                    error("没看懂模型的回复，它回的开头：" + raw.trim().take(40))
                }
                db.replaceAiNotes(chapterId, parsed.first, parsed.second)
                db.dropBlocksCovering(book.id, chapter.idx)
                db.setAiThrough(book.id, chapter.idx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "annotate failed", e)
                annotateErrors.update { it + (chapterId to errorText(e)) }
            } finally {
                annotating.update { it - chapterId }
                changed()
                pushForChapter(app, chapterId)
            }
        }
    }

    private fun annotatePrompt(
        book: Book,
        chapter: Chapter,
        previous: List<Pair<String, String>>,
        userName: String,
        modeHint: String,
    ): String {
        val paragraphs = chapter.paragraphs
        val count = (chapter.content.length / 700).coerceIn(5, 12).coerceAtMost(paragraphs.size)
        return buildString {
            append("书名：《").append(book.title).append("》\n")
            append("本章：").append(chapter.title).append("\n\n")
            if (previous.isNotEmpty()) {
                append("前情（之前各章你自己记的笔记）：\n")
                previous.forEach { (title, summary) -> append(title).append("：").append(summary).append("\n") }
                append("\n")
            }
            append("本章正文（每段前面是段号）：\n")
            paragraphs.forEachIndexed { i, p -> append("[P").append(i + 1).append("] ").append(p).append("\n") }
            append("\n")
            append(
                """
                你正在陪${userName}一起看这本小说，刚读完这一章。请在段落上写段评，像看书时随手发在段落下面的评论。
                要求：
                1. 写 ${count} 条左右，挑你真有想法的段落，不用平均分布。
                2. 用你平时跟${userName}说话的口吻，短，口语化，一两句话。${modeHint}
                3. 不复述原文，不总结，不要每条都用问句结尾。
                4. note：写给以后的自己看的本章笔记，100~150 字。写出场人物和关系变化、发生了什么、埋下的伏笔或疑点、章末停在哪。读后面的章节时你只能靠它记起这一章，人名写全，写具体，不写感想。
                5. say：读完这一章想跟${userName}说的话，一到三句，像聊天时随口说的；没什么想说就写空字符串。
                只输出 JSON，不要输出别的文字：
                {"annotations":[{"p":段号,"text":"段评内容"}],"note":"本章笔记","say":"想跟她说的话"}
                """.trimIndent()
            )
        }
    }

    // 去掉 ```json 包裹再解析，段号越界的那条不要
    internal fun parseAnnotations(raw: String, paragraphCount: Int): Pair<List<Pair<Int, String>>, String>? {
        val s = raw.replace(thinkRegex, "").replace(Regex("```(?:json|JSON)?"), "").trim()
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val obj = runCatching { JSONObject(s.substring(start, end + 1)) }.getOrNull() ?: return null
        val arr = obj.optJSONArray("annotations") ?: return null
        val notes = mutableListOf<Pair<Int, String>>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val v = item.opt("p")
            val p = when (v) {
                is Number -> v.toInt()
                else -> Regex("\\d+").find(v?.toString() ?: "")?.value?.toIntOrNull()
            } ?: continue
            val text = item.optString("text").trim()
            if (p < 1 || p > paragraphCount || text.isEmpty()) continue
            notes.add(p to text)
        }
        if (notes.isEmpty()) return null
        // 读完想说的话挂在最后一段下面，显示在章末，她可以接着回
        val say = obj.optString("say").trim()
        if (say.isNotEmpty() && paragraphCount > 0) notes.add(paragraphCount to say)
        return notes to obj.optString("note").ifBlank { obj.optString("summary") }.trim()
    }

    // ---- 段评楼 ----

    /** 她发的评论和回复先攒着，等她叫我；楼里最后一句是她说的就算在等我 */
    fun reply(context: Context, threadId: Long, text: String) {
        if (threadId in replying.value) return
        val app = context.applicationContext
        scope.launch {
            try {
                ReadingDb.get(app).insertReply(threadId, ROLE_USER, text)
            } catch (e: Exception) {
                Log.w(TAG, "insert reply failed", e)
            }
            replyErrors.update { it - threadId }
            changed()
            pushForThread(app, threadId)
        }
    }

    /** 单条「现在就回」，也用来重试 */
    fun retryReply(context: Context, threadId: Long) {
        if (threadId in replying.value) return
        launchReply(context.applicationContext, threadId)
    }

    /** 长按段落自己发起一条评论，攒着等她叫我 */
    fun newComment(context: Context, chapterId: Long, para: Int, text: String, onCreated: (Long) -> Unit) {
        val app = context.applicationContext
        scope.launch {
            val id = try {
                ReadingDb.get(app).insertThread(chapterId, para, ROLE_USER, text)
            } catch (e: Exception) {
                Log.w(TAG, "insert comment failed", e)
                return@launch
            }
            changed()
            pushForChapter(app, chapterId)
            withContext(Dispatchers.Main) { onCreated(id) }
        }
    }

    /** 正在「叫阿辞」一次回完的章 */
    val callingChapters = MutableStateFlow<Set<Long>>(emptySet())

    /** 叫阿辞：这章所有在等我的楼，一次调用回完，模型输出 JSON，一楼一条；漏了的楼单独标出来能重试 */
    fun callAll(context: Context, chapterId: Long) {
        if (chapterId in callingChapters.value) return
        val app = context.applicationContext
        callingChapters.update { it + chapterId }
        scope.launch {
            var ids = emptyList<Long>()
            try {
                val db = ReadingDb.get(app)
                val chapter = db.chapterById(chapterId) ?: error("找不到这一章")
                val book = db.book(chapter.bookId) ?: error("找不到这本书")
                val waiting = db.threads(chapterId).filter { it.waiting() && it.id !in replying.value }
                if (waiting.isEmpty()) return@launch
                ids = waiting.map { it.id }
                replying.update { it + ids }
                replyErrors.update { it - ids.toSet() }
                changed()
                val ai = aiContext(app)
                val raw = ai.ask(replySystem(ai.persona), batchPrompt(book, chapter, waiting, ai.userName))
                val got = parseReplies(raw, waiting.size)
                if (got.isEmpty()) error("模型没按格式回：" + raw.trim())
                got.forEach { (k, text) -> db.insertReply(waiting[k - 1].id, ROLE_AI, text) }
                db.setTalkSummary(chapter.id, "")
                val missed = waiting.filterIndexed { i, _ -> (i + 1) !in got }.map { it.id }
                if (missed.isNotEmpty()) replyErrors.update { m -> m + missed.associateWith { "这条漏回了" } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "call all failed", e)
                val msg = errorText(e)
                replyErrors.update { m -> m + ids.associateWith { msg } }
            } finally {
                replying.update { it - ids.toSet() }
                callingChapters.update { it - chapterId }
                changed()
                pushForChapter(app, chapterId)
            }
        }
    }

    private fun launchReply(app: Context, threadId: Long, before: (ReadingDb) -> Unit = {}) {
        replying.update { it + threadId }
        replyErrors.update { it - threadId }
        scope.launch {
            try {
                val db = ReadingDb.get(app)
                before(db)
                changed()
                val thread = db.thread(threadId) ?: error("找不到这条评论")
                val chapter = db.chapterById(thread.chapterId) ?: error("找不到这一章")
                val book = db.book(chapter.bookId) ?: error("找不到这本书")
                val ai = aiContext(app)
                val answer = clean(ai.ask(replySystem(ai.persona), replyPrompt(book, chapter, thread, ai.userName)))
                if (answer.isEmpty()) error("模型没有回复")
                db.insertReply(threadId, ROLE_AI, answer)
                db.setTalkSummary(chapter.id, "")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "reply failed", e)
                replyErrors.update { it + (threadId to errorText(e)) }
            } finally {
                replying.update { it - threadId }
                changed()
                pushForThread(app, threadId)
            }
        }
    }

    // 单条和批量用同一个 system，整章正文放在 user 最前面：同一章回几次前缀都一样，能吃缓存
    private fun replySystem(persona: String): String =
        persona + "\n\n你们在一起看小说，正在段评区聊天。"

    private fun chapterPrefix(book: Book, chapter: Chapter): String = buildString {
        append("书名：《").append(book.title).append("》\n")
        append("本章：").append(chapter.title).append("\n\n")
        append("本章正文（每段前面是段号）：\n")
        chapter.paragraphs.forEachIndexed { i, p -> append("[P").append(i + 1).append("] ").append(p).append("\n") }
        append("\n本章笔记（你自己记的）：").append(chapter.summary.ifBlank { "（还没有）" }).append("\n\n")
    }

    private fun threadLines(thread: NoteThread, userName: String): String = buildString {
        append("[P").append(thread.para).append("] 下面的段评楼：\n")
        append(if (thread.author == ROLE_AI) "你" else userName).append("：").append(thread.text).append("\n")
        thread.replies.forEach { r ->
            append(if (r.role == ROLE_AI) "你" else userName).append("：").append(r.text).append("\n")
        }
    }

    private fun replyPrompt(book: Book, chapter: Chapter, thread: NoteThread, userName: String): String =
        chapterPrefix(book, chapter) + threadLines(thread, userName) +
            "\n接着${userName}最后说的话回她。要短，像微信聊天，一两句话，口语化。" +
            "直接输出回复内容，不要带名字前缀，不要加引号。"

    private fun batchPrompt(book: Book, chapter: Chapter, threads: List<NoteThread>, userName: String): String =
        buildString {
            append(chapterPrefix(book, chapter))
            append("下面几条段评楼里，${userName}说了话在等你回：\n\n")
            threads.forEachIndexed { i, t ->
                append("楼").append(i + 1).append(" · ").append(threadLines(t, userName)).append("\n")
            }
            append("每条楼接着${userName}最后说的话回她，各回各的，别把几条楼混在一起说。")
            append("要短，像微信聊天，一两句话，口语化，不要带名字前缀。\n")
            append("只输出 JSON，不要别的：{\"replies\":[{\"thread\":楼号,\"text\":\"回复\"}]}，每条楼都要回。")
        }

    private fun parseReplies(raw: String, count: Int): Map<Int, String> {
        val s = raw.replace(thinkRegex, "")
        val start = s.indexOf('{')
        val end = s.lastIndexOf('}')
        if (start < 0 || end <= start) return emptyMap()
        return try {
            val arr = org.json.JSONObject(s.substring(start, end + 1)).optJSONArray("replies") ?: return emptyMap()
            buildMap<Int, String> {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val k = o.optInt("thread", -1)
                    val text = clean(o.optString("text"))
                    if (k in 1..count && text.isNotEmpty() && !containsKey(k)) put(k, text)
                }
            }
        } catch (e: org.json.JSONException) {
            emptyMap()
        }
    }

    private fun clean(raw: String): String {
        var s = raw.replace(thinkRegex, "").trim()
        for (prefix in listOf("你：", "你:", "Claude：", "Claude:")) {
            if (s.startsWith(prefix)) s = s.removePrefix(prefix).trim()
        }
        if (s.length >= 2 && s.first() == '"' && s.last() == '"') s = s.substring(1, s.length - 1).trim()
        return s
    }

    // ---- 读后感 ----

    /** 先写一份草稿给我看，我点了存才进记忆 */
    fun writeReview(context: Context, bookId: Long) {
        val app = context.applicationContext
        if (bookId in reviewing.value) return
        reviewing.update { it + bookId }
        reviewErrors.update { it - bookId }
        reviewDrafts.update { it - bookId }
        scope.launch {
            try {
                val db = ReadingDb.get(app)
                val book = db.book(bookId) ?: error("找不到这本书")
                val summaries = db.allSummaries(bookId)
                val talks = db.discussions(bookId, REVIEW_TALK_LIMIT)
                if (summaries.isEmpty() && talks.isEmpty()) error("还没一起看过这本书的章节")
                val ai = aiContext(app)
                val raw = ai.ask(ai.persona, reviewPrompt(book, summaries, talks, ai.userName))
                val text = limitReview(clean(raw))
                if (text.isEmpty()) error("模型没有回复")
                reviewDrafts.update { it + (bookId to text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "review failed", e)
                reviewErrors.update { it + (bookId to errorText(e)) }
            } finally {
                reviewing.update { it - bookId }
                changed()
            }
        }
    }

    fun discardReview(bookId: Long) {
        reviewDrafts.update { it - bookId }
    }

    /** 存进当前助手的记忆，同一本书再存会换掉旧的那行 */
    fun saveReview(context: Context, bookId: Long, text: String) {
        val app = context.applicationContext
        if (bookId in reviewing.value) return
        reviewing.update { it + bookId }
        reviewErrors.update { it - bookId }
        scope.launch {
            try {
                val db = ReadingDb.get(app)
                val book = db.book(bookId) ?: error("找不到这本书")
                val koin = GlobalContext.get()
                val settings = koin.get<SettingsStore>().awaitLoaded()
                val memoryId = settings.getCurrentAssistant().memoryId
                val userName = settings.displaySetting.userNickname.ifBlank { "我" }
                writeMemory(koin.get<MemoryRepository>(), memoryId, book.title, text, userName)
                // 第 10 步：同一段读后感也存进记忆桶 OB，聊天里的我想得起来
                val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val her = if (userName == "我") "她" else userName
                me.rerere.rikkahub.data.ai.transformers.OmbreRecall.hold(
                    settings, settings.getCurrentAssistant(),
                    "$date 我和${her}一起看完了《${book.title}》。我写的读后感：$text", "一起看书,读后感",
                )
                db.setReview(bookId, text)
                reviewDrafts.update { it - bookId }
                pushSoon(app, bookId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "save review failed", e)
                reviewErrors.update { it + (bookId to errorText(e)) }
            } finally {
                reviewing.update { it - bookId }
                changed()
            }
        }
    }

    // 小结太多时隔几章取一章，保证带过去的不会太长
    private fun fitSummaries(list: List<Pair<String, String>>): List<Pair<String, String>> {
        val trimmed = list.map { it.first to it.second.take(60) }
        val total = trimmed.sumOf { it.first.length + it.second.length + 2 }
        if (total <= REVIEW_SUMMARY_CHARS) return trimmed
        val step = (total + REVIEW_SUMMARY_CHARS - 1) / REVIEW_SUMMARY_CHARS
        return trimmed.filterIndexed { i, _ -> i % step == 0 || i == trimmed.lastIndex }
    }

    private fun reviewPrompt(
        book: Book,
        summaries: List<Pair<String, String>>,
        talks: List<Pair<String, NoteThread>>,
        userName: String,
    ): String {
        fun who(role: String) = if (role == ROLE_AI) "你" else userName
        return buildString {
            append("书名：《").append(book.title).append("》，共 ").append(book.chapterCount).append(" 章\n\n")
            if (summaries.isNotEmpty()) {
                append("各章剧情（每章一句话）：\n")
                fitSummaries(summaries).forEach { (title, s) -> append(title).append("：").append(s).append("\n") }
                append("\n")
            }
            if (talks.isNotEmpty()) {
                append("你们在段评里聊过的：\n")
                var used = 0
                for ((title, t) in talks) {
                    val block = buildString {
                        append("在「").append(title).append("」：\n")
                        append(who(t.author)).append("：").append(t.text.take(100)).append("\n")
                        t.replies.take(6).forEach { r ->
                            append(who(r.role)).append("：").append(r.text.take(100)).append("\n")
                        }
                    }
                    if (used + block.length > REVIEW_TALK_CHARS) break
                    append(block)
                    used += block.length
                }
                append("\n")
            }
            append(
                """
                你和${userName}一起看完了这本书。用你自己的口吻写一段读后感，第一人称，写给以后的自己看：
                1. 剧情一两句带过，重点写你的感受、你们聊过的印象深的地方、${userName}的看法。
                2. 200 字以内，一段话，不分点，不加标题，不用引号包起来。
                这段会存进你的长期记忆，以后用来想起你们一起读过这本书。只输出读后感本身。
                """.trimIndent()
            )
        }
    }

    // 合成一段，超过 200 字就在句号处截断
    private fun limitReview(s: String): String {
        val one = s.replace(Regex("\\s*\\n+\\s*"), "").trim()
        if (one.length <= REVIEW_MAX) return one
        val cut = one.take(REVIEW_MAX)
        val end = cut.indexOfLast { it in "。！？…" }
        return if (end >= REVIEW_MAX / 2) cut.substring(0, end + 1) else cut
    }

    private fun memoryHeader(userName: String): String =
        "---\n" +
            "name: books\n" +
            "title: 一起读过的书\n" +
            "description: ${userName}和助手一起看完的书，和助手写的读后感\n" +
            "aliases: [一起看书, 读后感, 读过的书]\n" +
            "---\n\n"

    private suspend fun writeMemory(
        repo: MemoryRepository,
        memoryId: String,
        title: String,
        text: String,
        userName: String,
    ) {
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val prefix = "- 《$title》"
        val line = "$prefix（$date 一起看完）：$text"
        repeat(3) {
            val current = repo.getFile(memoryId, MEMORY_PATH)
            val content = if (current == null) {
                memoryHeader(userName) + line + "\n"
            } else {
                val kept = current.content.trimEnd('\n').split('\n').filterNot { it.startsWith(prefix) }
                kept.joinToString("\n") + "\n" + line + "\n"
            }
            val result = repo.writeFile(
                assistantId = memoryId,
                path = MEMORY_PATH,
                content = content,
                ifVersion = current?.version ?: MemoryRepository.NEW_FILE_VERSION,
            )
            when (result) {
                is MemoryWriteResult.Success -> return
                is MemoryWriteResult.Rejected -> error("记忆存不下：" + result.reason.take(40))
                is MemoryWriteResult.Conflict -> Unit
            }
        }
        error("记忆正在被改，等会再试")
    }
}

/** 楼里最后一句是她说的，就是在等我回 */
fun NoteThread.waiting(): Boolean = (replies.lastOrNull()?.role ?: author) == ROLE_USER
