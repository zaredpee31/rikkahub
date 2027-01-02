package me.rerere.rikkahub.companion
import org.junit.Test
import org.junit.Assert.*
class RadioMemoryTest {
 @Test fun memory() {
  var saved="";val m=RadioMemory(null){saved=it};m.note("海边");m.note("海边");m.note("茶");m.interest("茶");assertEquals("海边；茶",RadioMemory(saved).latest);assertTrue(m.forget("茶"));assertEquals("海边",m.latest);assertTrue(m.topics.isEmpty());assertFalse(m.forget(""))
 }
 @Test fun overrides(){val m=RadioMemory();m.configure(StationPatch(music=false,memorySpan=200,breathingRoom=-1.0));assertEquals(48,m.settings.window);assertFalse(m.settings.music);assertTrue(m.settings.gap==0.0)}
 @Test fun playlists(){val m=RadioMemory();val songs=(0..20).map{Tune("track$it",genre="blues")};m.played(songs.first());assertEquals(listOf(songs.first()),m.pool(songs,true));assertEquals(20,m.pool(songs,false).size);assertEquals(6,m.daily(songs).size);m.feedback(songs.first(),-1);assertTrue(m.taste.contains("blues:-1"))}
 @Test fun interruptionKeepsAiredProgressOnly() = kotlinx.coroutines.runBlocking {
     val desk = RadioDesk(null, {})
     val notes = listOf(RadioPoint("a", "a"), RadioPoint("b", "b"), RadioPoint("c", "c"))
     desk.install(Airing(Show.origin, Outline("abc", "x", notes)))
     val radio = RadioProgram(desk, { _, _ -> error("no text draft") },
         { false }, { emptyList() }, { emptyList() }, { null }, {}, submit = { """{"beats":[{"text":"one"},{"text":"two"}]}""" })
     val first = radio.draft(radio.prepare(this).id.beats.last)
     assertEquals(listOf("one", "two"), first.map { it.text })
     radio.aired(first.first()); radio.interrupt()
     assertEquals("{index:0,aired:1}", radio.progress())
 }
 @Test fun endRequiresConfirmation() = kotlinx.coroutines.runBlocking {
     val radio = RadioProgram(RadioDesk(null, {}), { _, _ -> """{"action":"end_broadcast","text":"ok"}""" },
         { false }, { emptyList() }, { emptyList() }, { null }, {}, submit = { error("unexpected form") })
     assertEquals("end_broadcast",radio.reply("结束",null).action)
     assertEquals("end_confirmed",radio.reply("确认",null).action)
 }
}
