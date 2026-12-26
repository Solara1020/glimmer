package app.glimmer.downloader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.glimmer.downloader.ui.fmtSize
import app.glimmer.downloader.ui.fmtSpeed
import app.glimmer.downloader.ui.fmtSpeedLabel
import app.glimmer.downloader.ui.fmtTime
import app.glimmer.downloader.ui.theme.GlimmerThemes
import app.glimmer.downloader.ui.theme.photoPalette
import app.glimmer.downloader.ui.theme.readablePhotoAccent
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

    @Test
    fun greetingBagNeverRepeatsAndCoversAll() {
        val pool = (1..12).map { "line $it" }
        val bag = mutableListOf<String>()
        var last = ""
        val seen = ArrayList<String>()
        repeat(24) {
            val s = Greetings.drawFromBag(pool, bag, last)
            assertNotEquals(last, s)
            last = s
            seen.add(s)
        }
        // 每一轮 12 句都出现且不重复
        assertEquals(pool.toSet(), seen.take(12).toSet())
        assertEquals(pool.toSet(), seen.drop(12).toSet())
        assertEquals("", Greetings.drawFromBag(emptyList(), bag, last))
    }

    @Test
    fun keyframeTimesAreEvenlySpaced() {
        val t = Keyframes.times(10_000L, 9)
        assertEquals(9, t.size)
        assertTrue(t.zipWithNext().all { (a, b) -> a < b })
        assertEquals(555_555L, t.first())
        assertEquals(9_444_444L, t.last())
        assertTrue(Keyframes.times(0L).isEmpty())
    }

    @Test
    fun renameKeepsExtension() {
        assertEquals("新名字.mp4", MediaStoreSaver.renamedDisplayName("旧名字.mp4", "新名字"))
        assertEquals("Trip 2026.m4a", MediaStoreSaver.renamedDisplayName("a.m4a", "Trip 2026"))
        assertEquals("NoExt", MediaStoreSaver.renamedDisplayName(null, "NoExt"))
        assertEquals("a b.mp4", MediaStoreSaver.renamedDisplayName("x.mp4", "a/b"))
    }

    @Test
    fun updaterComparesVersionsAndBuildsUrls() {
        assertTrue(Updater.isNewer(2, 1))
        assertFalse(Updater.isNewer(1, 1))
        assertFalse(Updater.isNewer(0, 1))
        val info = Updater.Info(versionName = "0.2.0", versionCode = 2, apk = "Glimmer-v0.2.0-arm64.apk")
        assertEquals(
            "https://gh-proxy.com/https://github.com/Solara1020/glimmer/releases/download/v0.2.0/Glimmer-v0.2.0-arm64.apk",
            Updater.apkUrl(info),
        )
        assertEquals(
            "https://github.com/Solara1020/glimmer/releases/download/v0.2.0/Glimmer-v0.2.0-arm64.apk",
            Updater.apkUrl(info, mirrored = false),
        )
        assertEquals(4, Updater.manifestUrls.size)
    }

    @Test
    fun autoUpdateGatingAndPromptPolicy() {
        assertFalse(Updater.shouldAutoCheck(false, 10_000L, 0L))
        assertTrue(Updater.shouldAutoCheck(true, 10_000L, 0L))
        assertFalse(Updater.shouldAutoCheck(true, 10_000L + 1000L, 10_000L))
        assertTrue(Updater.shouldAutoCheck(true, 10_000L + Updater.AUTO_CHECK_INTERVAL_MS, 10_000L))
        val info = Updater.Info(versionName = "0.3.0", versionCode = 3, apk = "Glimmer-v0.3.0-arm64.apk")
        assertTrue(Updater.shouldPrompt(info, 2, manual = false, ignoredCode = 0))
        assertFalse(Updater.shouldPrompt(info, 2, manual = false, ignoredCode = 3))
        assertTrue(Updater.shouldPrompt(info, 2, manual = true, ignoredCode = 3))
        assertFalse(Updater.shouldPrompt(info, 3, manual = true, ignoredCode = 0))
    }

    @Test
    fun playerTimeAndSpeedLabels() {
        assertEquals("0:00", fmtTime(0L))
        assertEquals("0:00", fmtTime(-5L))
        assertEquals("3:05", fmtTime(185_000L))
        assertEquals("1:02:03", fmtTime(3_723_000L))
        assertEquals("1.0×", fmtSpeedLabel(1f))
        assertEquals("0.75×", fmtSpeedLabel(0.75f))
        assertEquals("1.25×", fmtSpeedLabel(1.25f))
    }

    @Test
    fun photoAccentStaysReadable() {
        assertTrue(readablePhotoAccent(Color(0xFF101010), true).luminance() >= 0.45f)
        assertTrue(readablePhotoAccent(Color(0xFFFFFFFF), false).luminance() <= 0.33f)
        val dark = photoPalette(0xFF101010.toInt(), 0xFF202020.toInt(), true)
        assertTrue(dark.accent.luminance() >= 0.45f)
        assertTrue(dark.brand.luminance() >= 0.45f)
        assertEquals(0f, dark.bg.alpha)
        assertTrue(dark.surface.alpha in 0.5f..0.95f)
        val light = photoPalette(0xFFFFFFFF.toInt(), 0xFFEEEEEE.toInt(), false)
        assertTrue(light.accent.luminance() <= 0.33f)
        assertTrue(light.surface.alpha in 0.5f..0.95f)
    }
}
