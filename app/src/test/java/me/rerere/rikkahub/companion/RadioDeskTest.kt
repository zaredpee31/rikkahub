package me.rerere.rikkahub.companion

import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class RadioDeskTest {
    private var file: String? = null
    private var now = HOUR_MS * 5000
    private fun open() = RadioDesk(file, { file = it }, { now })
    private val d = open()
    private fun draft(name: String) = Outline(name, "切入", listOf(RadioPoint("a", "材料A"), RadioPoint("b", "材料B")), listOf(name))
    @Test fun resumeAndEnd() {
        d.install(Airing(Show.origin, draft("茶")))
        d.opened(); d.opened(); d.pointAired(0); d.pointAired(0)
        assertEquals(1, open().current?.next); assertTrue(open().resumed)
        val saved = file
        d.pointAired(1); assertNull(open().current)
        file = saved; now += 6 * HOUR_MS; assertNull(open().current)
    }
    @Test fun drawGapAndDeck() = runBlocking {
        for (id in listOf(Show.puzzle, Show.record)) { d.install(Airing(id, draft("X"))); d.opened() }
        d.install(null)
        repeat(20) { assertTrue(d.plan(false) { draft("Y") }?.id in listOf(Show.poem, Show.origin)) }
        assertEquals(listOf(1,1,2,3,4), radioJson.decodeFromString<RadioFile>(file!!).deck.sorted())
    }
    @Test fun cooldown() = runBlocking {
        d.install(Airing(Show.puzzle, draft("Ａ！"))); d.opened(); d.install(null)
        var attempts = 0
        assertNull(open().plan(false, Show.puzzle) { attempts++; draft("a") })
        assertEquals(2, attempts); assertNotNull(d.plan(false, Show.puzzle, "a") { draft("a") })
        now += 30 * HOUR_MS * 24 + 1
        assertNotNull(d.plan(false, Show.puzzle) { draft("a") })
    }
    @Test fun spendOnce() = runBlocking {
        val batch = (1..4).map { NewsItem("标题$it", "梗概", "科技") }
        d.merge(batch + batch); assertFalse(d.eligible(Show.today, false)); assertTrue(d.eligible(Show.today, true))
        d.plan(true, Show.puzzle) { assertEquals(4, it.items.size); draft("庄子") }
        d.plan(true, Show.today) { assertEquals(3, it.items.size); draft("今日") }
        d.merge(batch); assertFalse(open().eligible(Show.today, true)); assertFalse(d.refreshDue)
        now += 6 * HOUR_MS; assertTrue(d.refreshDue)
        now += 42 * HOUR_MS; assertEquals(3, open().avoidTitles().size)
    }
    @Test fun music() {
        val a = Tune("甲"); val b = Tune("乙"); val all = listOf(a,b)
        d.started(a); assertEquals(listOf(b), open().choices(all, null))
        assertTrue(d.choices(listOf(a), a).isEmpty())
        assertEquals(listOf(a), d.choices(all, b, TrackNote("", "甲")))
        now += 7 * 24 * HOUR_MS + 1; assertEquals(2, open().choices(all, null).size)
    }
    @Test fun pointNotes() {
        val order = pointOrder(Airing(Show.origin,draft("茶"),1,true), 2,false,true,"",null, emptyList(), RadioMemory(), "present", 2)
        val cue = order.ctx.getValue("program").jsonObject
        assertTrue(cue.toString().contains("材料B") && !cue.toString().contains("材料A"))
        assertEquals(listOf(1,2), cue.getValue("beats").jsonArray.map { it.jsonPrimitive.int })
        assertEquals("switch_music", readRadioObject<Direction>("""{"text":"好","action":"switch_music"}""")?.action)
    }
    @Test fun pointBoundaryAndReply() = runBlocking {
        d.install(Airing(Show.origin, draft("茶")))
        var made = 0
        val radio = RadioProgram(d, { prompt, _ ->
            when {
                "本次听众插话" in prompt -> """{"text":"好","action":"request_program","program":"today"}"""
                else -> error("unexpected text task")
            }
        }, { false }, { error("联网关闭") }, { emptyList() }, { null }, {}, submit = { order ->
            when (order.name) {
                "emit_talk_beats" -> if (made++ == 0) """{"beats":[{"text":"首段"},{"text":"旧稿"}]}""" else """{"beats":[{"text":"续讲"}]}"""
                else -> """{"subject":"题","leads":["人物"],"angle":"切入","points":[{"title":"甲","content":"甲"},{"title":"乙","content":"乙"}]}"""
            }
        })
        suspend fun firstLine() = radio.draft(radio.prepare(this).id.beats.last).first()
        val first = firstLine(); radio.aired(first)
        assertFalse(radio.owesSong); assertTrue(d.current!!.opened)
        radio.interrupt(); radio.reply("今天这件事", null)
        assertEquals(Show.origin, d.current?.id)
        val rest = firstLine(); assertEquals("续讲", rest.text); radio.aired(rest)
        assertTrue(radio.owesSong); assertEquals(1,d.current?.next)
        radio.crossed(""); radio.aired(firstLine()); assertNull(d.current)
    }
    @Test fun queueAndRetarget() = runBlocking {
        val songs = listOf(Tune("甲"), Tune("乙"), Tune("丙"))
        var calls = 0
        val radio = RadioProgram(d, { _, _ -> calls++; """{"picks":[1,2]}""" }, { false }, { emptyList() }, { songs }, { null }, {}, submit = { error("unexpected form") })
        val first = radio.change(this,null,""); assertEquals(first,radio.atBreak())
        val second = radio.change(this,first,""); assertNotEquals(first,second); assertEquals(1,calls)
        val next = radio.change(this,second,"轻快的"); assertNotEquals(second,next); assertEquals(2,calls)
    }
    @Test fun noTracks() = runBlocking {
        val radio = RadioProgram(d, { _, _ -> error("空库不选歌") }, { false }, { emptyList() }, { emptyList() }, { null }, {}, submit = { error("unexpected form") })
        assertNull(radio.change(this,null,"")); assertNull(radio.atBreak())
    }
    @Test fun stationUsesFreePdWithoutChatPlayer() = runBlocking {
        val song = requireNotNull(RadioFreePD.parse("And Just Like That\tBryan Teoh\tUpbeat\t\tUpbeat/And%20Just%20Like%20That.mp3"))
        val radio = RadioProgram(d, { _, _ -> error("direct request needs no second model") },
            { false }, { emptyList() }, { listOf(song) }, { null }, {}, submit = { error("unexpected form") })
        assertEquals(song, radio.change(this, null, "", TrackNote("", "And Just Like That")))
        assertEquals(song, radio.atBreak())
        assertTrue(RadioFreePD.url(song).endsWith("/Upbeat/And%20Just%20Like%20That.mp3"))
        assertNull(radio.change(this, song, "", TrackNote("Bryan Teoh", "And Just Like That")))
        assertNull(radio.change(this, null, "", TrackNote("Other", "And Just Like That")))
    }
    @Test fun freePdIndexAndVariety() {
        assertNull(RadioFreePD.parse("a\tb\tc\t\thttps://example.org/song.mp3"))
        val songs = (1..150).map { Tune("track$it", genre = if (it == 150) "World" else "Zoned") }
        val sampled = RadioFreePD.sample(songs, "track149")
        assertEquals(80, sampled.size); assertTrue(songs.last() in sampled); assertTrue(songs[148] in sampled)
    }
    @Test fun incompleteOutlineDoesNotRedrawTopics() = runBlocking {
        var calls = 0
        val radio = RadioProgram(RadioDesk(null, {}), { _, _ -> error("no text fallback") },
            { false }, { emptyList() }, { emptyList() }, { null }, {}, submit = { calls++; throw RadioRequestFailure("交稿字段不符合要求", 1) })
        val failure = runCatching { radio.prepare(this) }.exceptionOrNull()
        assertTrue(failure is RadioRequestFailure)
        assertEquals(1, calls)
        assertNull(radio.desk.current)
    }
}
