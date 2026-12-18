package com.liliplayer.tv.data.parser

import com.liliplayer.tv.domain.Catalog
import com.liliplayer.tv.domain.Category
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.Shelf

object M3uParser {
    private val attribute = Regex("""([\w-]+)="([^"]*)"""")
    private val episodePattern = Regex("""^(.*?)[\s._-]*\bS(\d{1,2})\s*E(\d{1,3})\b""", RegexOption.IGNORE_CASE)
    private val movieExtensions = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v")
    private val yearPattern = Regex("""\((19\d\d|20\d\d)\)""")

    fun parse(lines: Sequence<String>): Catalog {
        val live = LinkedHashMap<String, MediaItem>()
        val movies = LinkedHashMap<String, MediaItem>()
        val series = LinkedHashMap<String, MediaItem>()
        val episodes = LinkedHashMap<String, LinkedHashMap<String, MediaItem>>()
        var epgUrl = ""
        var info: String? = null
        var group = ""

        for (raw in lines) {
            val line = raw.trim().removePrefix("﻿")
            when {
                line.isEmpty() -> Unit
                line.startsWith("#EXTM3U") -> {
                    val attrs = attributes(line)
                    epgUrl = (attrs["url-tvg"] ?: attrs["x-tvg-url"] ?: "").substringBefore(',')
                }
                line.startsWith("#EXTINF") -> {
                    info = line
                    group = ""
                }
                line.startsWith("#EXTGRP:") -> group = line.substringAfter(':').trim()
                line.startsWith("#") -> Unit
                else -> {
                    val header = info ?: continue
                    info = null
                    val attrs = attributes(header)
                    // Başlık, tırnak dışındaki ilk virgülden sonrasıdır.
                    val name = titleOf(header).ifBlank { attrs["tvg-name"].orEmpty() }.ifBlank { line }
                    val category = attrs["group-title"].orEmpty().ifBlank { group }.ifBlank { "Diğer" }
                    val logo = attrs["tvg-logo"].orEmpty()
                    val path = line.substringBefore('?').lowercase()
                    val match = episodePattern.find(name)
                    val isVodPath = "/series/" in path || "/movie/" in path ||
                        movieExtensions.any { path.endsWith(it) }
                    val year = yearPattern.find(name)?.groupValues?.get(1).orEmpty()
                    when {
                        match != null && isVodPath -> {
                            val show = match.groupValues[1].trim().ifBlank { category }
                            val key = "$category|$show"
                            val season = match.groupValues[2].toInt()
                            val number = match.groupValues[3].toInt()
                            series.getOrPut(key) {
                                MediaItem("series:$key", show, MediaType.SERIES, category, logo, remoteId = key)
                            }
                            episodes.getOrPut(key) { LinkedHashMap() }[line] = MediaItem(
                                "ep:$line", name, MediaType.EPISODE, category, logo, line,
                                season = season, episode = number,
                            )
                        }
                        isVodPath -> movies[line] = MediaItem(
                            "movie:$line", name, MediaType.MOVIE, category, logo, line, year = year,
                        )
                        else -> live[line] = MediaItem(
                            "live:$line", name, MediaType.CHANNEL, category, logo, line,
                            epgId = attrs["tvg-id"].orEmpty(),
                        )
                    }
                }
            }
        }
        return Catalog(
            live = shelf(live.values),
            movies = shelf(movies.values),
            series = shelf(series.values),
            episodes = episodes.mapValues { entry ->
                entry.value.values.sortedWith(compareBy({ it.season }, { it.episode }))
            },
            epgUrl = epgUrl,
        )
    }

    private fun attributes(line: String): Map<String, String> =
        attribute.findAll(line).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    private fun titleOf(header: String): String {
        var quoted = false
        header.forEachIndexed { index, c ->
            if (c == '"') quoted = !quoted
            if (c == ',' && !quoted) return header.substring(index + 1).trim()
        }
        return ""
    }

    private fun shelf(items: Collection<MediaItem>): Shelf {
        val list = items.toList()
        return Shelf(list.map { it.categoryId }.distinct().map { Category(it, it) }, list)
    }
}
