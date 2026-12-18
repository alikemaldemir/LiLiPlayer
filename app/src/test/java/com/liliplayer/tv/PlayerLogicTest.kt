package com.liliplayer.tv

import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.player.SeekAccumulator
import com.liliplayer.tv.player.formatTime
import com.liliplayer.tv.player.infoLines
import com.liliplayer.tv.player.languageName
import com.liliplayer.tv.player.showNextEpisodePrompt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerLogicTest {
    private fun presses(count: Int, dir: Int = 1, from: Long = 600_000, duration: Long = 7_200_000): Pair<Int, Long> {
        val acc = SeekAccumulator()
        var total = 0
        repeat(count) { total = acc.press(dir, from) }
        return total to acc.target(duration)
    }

    @Test
    fun forwardSeekFollowsTable() {
        assertEquals(30 to 630_000L, presses(1))
        assertEquals(60 to 660_000L, presses(3))
        assertEquals(120 to 720_000L, presses(6))
        assertEquals(120 to 720_000L, presses(12))
    }

    @Test
    fun backwardSeekUsesSameLogic() {
        assertEquals(-30 to 570_000L, presses(1, -1))
        assertEquals(-60 to 540_000L, presses(3, -1))
        assertEquals(-120 to 480_000L, presses(6, -1))
    }

    @Test
    fun oppositeDirectionCancelsPendingSeek() {
        val acc = SeekAccumulator()
        repeat(4) { acc.press(1, 100_000) }
        assertEquals(-30, acc.press(-1, 100_000))
        assertEquals(70_000L, acc.target(1_000_000))
        assertEquals(-45, acc.press(-1, 100_000))
    }

    @Test
    fun seekStaysInsideVideo() {
        assertEquals(0L, presses(6, -1, from = 20_000).second)
        assertEquals(7_200_000L, presses(6, 1, from = 7_150_000).second)
        assertEquals(0L, presses(1, -1, from = 5_000, duration = 0).second)
    }

    @Test
    fun labelsAreReadable() {
        assertEquals("+30 sn", SeekAccumulator.label(30))
        assertEquals("+1 dk", SeekAccumulator.label(60))
        assertEquals("-1 dk 20 sn", SeekAccumulator.label(-80))
        assertEquals("+2 dk", SeekAccumulator.label(120))
    }

    @Test
    fun movieAndSeriesInfoLines() {
        val movie = MediaItem("m", "Kuzey Işığı", MediaType.MOVIE, categoryId = "7", year = "2024")
        assertEquals(listOf("Kuzey Işığı", "2024  •  Bilim Kurgu"), infoLines(movie, mapOf("7" to "Bilim Kurgu")))
        val episode = MediaItem("e", "Yeni Başlangıç", MediaType.EPISODE, season = 1, episode = 2, seriesTitle = "Liman Dosyaları")
        assertEquals(listOf("Liman Dosyaları", "Sezon 1 • Bölüm 2", "Yeni Başlangıç"), infoLines(episode, emptyMap()))
    }

    @Test
    fun timeAndLanguageFormats() {
        assertEquals("1:05", formatTime(65_000))
        assertEquals("1:02:03", formatTime(3_723_000))
        assertEquals("Orijinal", languageName("und", "Orijinal"))
        assertEquals("Türkçe", languageName("tr", "?"))
    }

    @Test
    fun nextEpisodePromptOnlyInLast20SecondsOfEpisodes() {
        val minute = 60_000L
        val len = 40 * minute
        assertTrue(showNextEpisodePrompt(true, true, len - 20_000, len))
        assertTrue(showNextEpisodePrompt(true, true, len - 1, len))
        assertTrue(!showNextEpisodePrompt(true, true, len - 20_001, len))
        assertTrue(!showNextEpisodePrompt(true, true, len, len))          // bitti: uyarı yok
        assertTrue(!showNextEpisodePrompt(true, false, len - 5_000, len)) // sonraki bölüm yok
        assertTrue(!showNextEpisodePrompt(false, true, len - 5_000, len)) // film/kanal
        assertTrue(!showNextEpisodePrompt(true, true, 0, 0))              // süre bilinmiyor
        assertTrue(!showNextEpisodePrompt(true, true, 30_000, 45_000))    // 1 dakikadan kısa video
    }
}
