package app.glimmer.downloader

import app.glimmer.downloader.ui.fmtSize
import app.glimmer.downloader.ui.fmtSpeed
import app.glimmer.downloader.ui.theme.GlimmerThemes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class GlimmerLogicTest {

    @Test
    fun linksFromShareText() {
        val s = "【标题】 https://b23.tv/abc123 复制打开，还有 www.douyin.com/video/123，以及 http://xhslink.com/a/b。"
        assertEquals(
            listOf("https://b23.tv/abc123", "www.douyin.com/video/123", "http://xhslink.com/a/b"),
            LinkRules.links(s),
        )
        assertTrue(LinkRules.links("没有链接 12345").isEmpty())
        assertEquals(listOf("magnet:?xt=urn:btih:abc"), LinkRules.links("下这个 magnet:?xt=urn:btih:abc 谢谢"))
        // 同一链接只算一次
        assertEquals(1, LinkRules.links("https://a.com/1 https://a.com/1").size)
    }

    @Test
    fun linkHost() {
        assertEquals("b23.tv", LinkRules.hostOf("https://b23.tv/abc"))
        assertEquals("douyin.com", LinkRules.hostOf("www.douyin.com/video/1"))
        assertEquals("", LinkRules.hostOf("magnet:?xt=urn:btih:abc"))
    }

    @Test
    fun greetingSlotsFollowClock() {
        fun at(hour: Int) = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 27, hour, 0, 0) }.timeInMillis
        assertEquals(DaySlot.MORNING, Greetings.slot(at(5)))
        assertEquals(DaySlot.MORNING, Greetings.slot(at(11)))
        assertEquals(DaySlot.AFTERNOON, Greetings.slot(at(12)))
        assertEquals(DaySlot.AFTERNOON, Greetings.slot(at(17)))
        assertEquals(DaySlot.EVENING, Greetings.slot(at(18)))
        assertEquals(DaySlot.EVENING, Greetings.slot(at(22)))
        assertEquals(DaySlot.NIGHT, Greetings.slot(at(23)))
        assertEquals(DaySlot.NIGHT, Greetings.slot(at(4)))
    }

    @Test
    fun sizeFormatting() {
        assertEquals("1.0 MB", fmtSize(1024L * 1024))
        assertEquals("2.00 GB", fmtSize(2L * 1024 * 1024 * 1024))
        assertEquals("", fmtSize(0))
        assertEquals("1.0 MB/s", fmtSpeed(1024.0 * 1024))
        assertEquals("", fmtSpeed(0.0))
    }

    @Test
    fun safeFileNames() {
        assertEquals("a b c", MediaStoreSaver.safeName("a/b:c"))
        assertEquals("Glimmer", MediaStoreSaver.safeName("  ..  "))
        assertFalse(MediaStoreSaver.safeName("x".repeat(200)).length > 80)
    }

    @Test
    fun sixThemesAreDistinct() {
        assertEquals(6, GlimmerThemes.all.size)
        assertEquals(6, GlimmerThemes.all.map { it.id }.toSet().size)
        assertEquals("soda", GlimmerThemes.byId("nope").id)
        for (t in GlimmerThemes.all) {
            assertNotEquals(t.light.bg, t.dark.bg)
            assertNotEquals(t.light.text, t.light.bg)
            assertNotEquals(t.light.accent, t.light.bg)
        }
    }
}
