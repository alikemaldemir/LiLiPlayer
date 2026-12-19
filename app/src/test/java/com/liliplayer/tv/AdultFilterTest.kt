package com.liliplayer.tv

import com.liliplayer.tv.domain.Category
import com.liliplayer.tv.domain.MediaItem
import com.liliplayer.tv.domain.MediaType
import com.liliplayer.tv.domain.Shelf
import com.liliplayer.tv.domain.isAdultText
import com.liliplayer.tv.domain.withoutAdult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdultFilterTest {
    @Test
    fun detectsAdultCategoryNames() {
        listOf("XXX", "ADULT MOVIES", "Yetişkin Filmler", "YETİŞKİN", "Erotik", "+18", "Filmler 18+",
            "Porn HD", "FOR ADULTS", "nsfw").forEach { assertTrue(it, isAdultText(it)) }
    }

    @Test
    fun keepsNormalNames() {
        listOf("Aksiyon", "Sex Education", "Dram", "Çocuk", "Adulthood", "Netflix", "Komedi 2024", "").forEach {
            assertFalse(it, isAdultText(it))
        }
    }

    @Test
    fun removesAdultItemsFromShelf() {
        val shelf = Shelf(
            categories = listOf(Category("1", "Aksiyon"), Category("2", "XXX"), Category("3", "Yetişkin")),
            items = listOf(
                MediaItem("a", "A", MediaType.MOVIE, categoryId = "1"),
                MediaItem("b", "B", MediaType.MOVIE, categoryId = "2"),
                MediaItem("c", "C", MediaType.MOVIE, categoryId = "3"),
                MediaItem("d", "D", MediaType.MOVIE, categoryId = "1", genre = "Adult"),
                MediaItem("e", "Sex Education", MediaType.SERIES, categoryId = "1"),
            ),
        )
        assertEquals(listOf("a", "e"), shelf.withoutAdult().map { it.id })
    }
}
