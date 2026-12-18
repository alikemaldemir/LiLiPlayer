package com.liliplayer.tv

import com.liliplayer.tv.data.parser.M3uParser
import com.liliplayer.tv.data.parser.XmltvParser
import com.liliplayer.tv.data.parser.XtreamMapper
import com.liliplayer.tv.domain.Hidden
import com.liliplayer.tv.domain.hiddenIds
import com.liliplayer.tv.domain.visible
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {
    private val playlist = """
        #EXTM3U url-tvg="http://example.test/epg.xml"
        #EXTINF:-1 tvg-id="news" tvg-logo="http://example.test/a.png" group-title="Haber, Genel",Örnek Haber
        http://example.test/live/1.ts
        #EXTINF:-1 group-title="Film",Deneme Filmi (2024)
        http://example.test/movie/2.mkv?token=x
        #EXTINF:-1 group-title="Dizi",Deneme Dizi S01 E02
        http://example.test/series/4.mp4
        #EXTINF:-1 group-title="Dizi",Deneme Dizi S01E01
        http://example.test/series/3.mp4
    """.trimIndent()

    @Test
    fun m3uSeparatesLiveMoviesAndSeries() {
        val catalog = M3uParser.parse(playlist.lineSequence())
        assertEquals("http://example.test/epg.xml", catalog.epgUrl)
        assertEquals("Örnek Haber", catalog.live.items.single().title)
        assertEquals("Haber, Genel", catalog.live.categories.single().name)
        assertEquals("2024", catalog.movies.items.single().year)
        assertEquals("Deneme Dizi", catalog.series.items.single().title)
        val episodes = catalog.episodes.getValue(catalog.series.items.single().remoteId)
        assertEquals(listOf(1, 2), episodes.map { it.episode })
    }

    @Test
    fun xtreamHandlesMixedTypes() {
        val response = listOf(mapOf("stream_id" to 12.0, "name" to "Film", "rating" to "7.5"))
        val movie = XtreamMapper.movies(response, "host:80/", "a b", "p", ).single()
        assertEquals("movie:12", movie.id)
        assertEquals("http://host:80/movie/a%20b/p/12.mp4", movie.url)
        assertEquals(7.5, movie.rating, 0.001)
        assertTrue(XtreamMapper.isAuthorized(mapOf("user_info" to mapOf("auth" to 1.0, "status" to "Active"))))
    }

    @Test
    fun xtreamDecodesEpisodesAndEpg() {
        val info = mapOf("episodes" to mapOf("1" to listOf(mapOf("id" to "9", "episode_num" to 1.0, "season" to 1.0))))
        assertEquals("ep:9", XtreamMapper.episodes(info, "http://h", "u", "p").single().id)
        val epg = mapOf("epg_listings" to listOf(
            mapOf("title" to "SGFiZXI=", "start_timestamp" to "10", "stop_timestamp" to "20")))
        assertEquals("Haber", XtreamMapper.programs(epg).single().title)
    }

    @Test
    fun xmltvFiltersChannelAndTime() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?><!DOCTYPE tv SYSTEM "xmltv.dtd"><tv>
            <programme start="20260101120000 +0300" stop="20260101130000 +0300" channel="news"><title>Bülten</title></programme>
            <programme start="20260101120000 +0300" stop="20260101130000 +0300" channel="other"><title>X</title></programme>
        </tv>"""
        val from = XmltvParser.time("20260101080000 +0000")
        val result = XmltvParser.parse(xml.byteInputStream(), setOf("news"), from, from + 7_200_000)
        assertEquals(setOf("news"), result.keys)
        assertEquals("Bülten", result.getValue("news").single().title)
    }

    @Test
    fun hidingRemovesCategoryAndItem() {
        val catalog = M3uParser.parse(playlist.lineSequence())
        val key = Hidden.category("movies", "Film")
        assertTrue(catalog.visible(setOf(key)).movies.items.isEmpty())
        assertEquals(setOf(catalog.movies.items.single().id), catalog.hiddenIds(setOf(key)))
        val channel = catalog.live.items.single()
        assertTrue(catalog.visible(setOf(Hidden.item(channel.id))).live.items.isEmpty())
    }
}
