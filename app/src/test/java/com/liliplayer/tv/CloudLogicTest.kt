package com.liliplayer.tv

import com.liliplayer.tv.cloud.CloudProfile
import com.liliplayer.tv.cloud.Json
import com.liliplayer.tv.cloud.JsonException
import com.liliplayer.tv.cloud.SyncAction
import com.liliplayer.tv.cloud.SyncInfo
import com.liliplayer.tv.cloud.cleanName
import com.liliplayer.tv.cloud.decideSync
import com.liliplayer.tv.cloud.deriveDeviceNumber
import com.liliplayer.tv.cloud.formatNumber
import com.liliplayer.tv.cloud.isValidDeviceNumber
import com.liliplayer.tv.cloud.randomDeviceNumber
import com.liliplayer.tv.cloud.usableAndroidId
import com.liliplayer.tv.cloud.isUsableProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudLogicTest {
    private fun rejects(text: String): Boolean = try { Json.parse(text); false } catch (e: JsonException) { true }

    @Test
    fun jsonParsesServerShapes() {
        val sync = Json.parse("""{"assigned":true,"profileId":"prf_abc","revision":3,"updatedAt":1760000000000}""") as Map<*, *>
        assertEquals(true, sync["assigned"])
        assertEquals("prf_abc", sync["profileId"])
        assertEquals(3L, sync["revision"])
        assertEquals(1760000000000L, sync["updatedAt"])
        val status = Json.parse("""  {"status":"paired","deviceId":"d1","deviceToken":"lpd_x"}  """) as Map<*, *>
        assertEquals("paired", status["status"])
        val empty = Json.parse("""{"devices":[],"x":{},"n":null}""") as Map<*, *>
        assertEquals(emptyList<Any?>(), empty["devices"])
        assertEquals(null, empty["n"])
        assertEquals(listOf(1L, 2.5, -3L, 1e3), Json.parse("[1, 2.5, -3, 1E3]"))
    }

    @Test
    fun jsonHandlesEscapesAndUnicode() {
        assertEquals("a\"b\\c/d\ne\tf", Json.parse("\"a\\\"b\\\\c\\/d\\ne\\tf\""))
        assertEquals("Şifre ğüşiöç İ", Json.parse("\"Şifre ğüşiöç İ\""))
        assertEquals("é", Json.parse("\"\\u00e9\""))
        assertEquals("😀", Json.parse("\"\\ud83d\\ude00\""))
        // Yazıp geri okuma: özel karakterli parola bozulmadan gider gelir.
        val password = "P@ss\"w\\ord/\u0001 \n 😀 ü"
        val round = Json.parse(Json.encode(mapOf("password" to password, "n" to 5, "b" to true, "z" to null))) as Map<*, *>
        assertEquals(password, round["password"])
        assertEquals(5L, round["n"])
        assertEquals("""{"a":"x\u0001y"}""", Json.encode(mapOf("a" to "x\u0001y")))
    }

    @Test
    fun jsonIsStrict() {
        for (bad in listOf("", "{", "}", "[1,]", "{\"a\":1,}", "{\"a\"1}", "{a:1}", "'x'", "tru", "nul", "01", "1.", "-", "1e", "+1",
            "\"abc", "\"a\\x\"", "\"\\u12\"", "\"\\u12zz\"", "{} x", "[] []", "{\"a\":1} {", "\"\u0001\"", "NaN", "[1 2]", "{\"a\":1 \"b\":2}")) {
            assertTrue("reddedilmeli: $bad", rejects(bad))
        }
        assertTrue(rejects("[".repeat(40) + "]".repeat(40)))
        assertTrue(!rejects("[".repeat(10) + "]".repeat(10)))
    }

    @Test
    fun syncDecisionTable() {
        val none = SyncInfo(false)
        assertEquals(SyncAction.None, decideSync(none, "", 0))
        assertEquals(SyncAction.Remove, decideSync(none, "prf_a", 2))
        val remote = SyncInfo(true, "prf_a", 2)
        assertEquals(SyncAction.Fetch, decideSync(remote, "", 0))
        assertEquals(SyncAction.Fetch, decideSync(remote, "prf_b", 2))
        assertEquals(SyncAction.Fetch, decideSync(remote, "prf_a", 1))
        assertEquals(SyncAction.Fetch, decideSync(remote, "prf_a", 3))
        assertEquals(SyncAction.None, decideSync(remote, "prf_a", 2))
    }

    @Test
    fun numberFormat() {
        assertEquals("A4:3F:91:0C:7E:2B", formatNumber("A43F910C7E2B"))
    }

    @Test
    fun namesAreCleanedForServerLimits() {
        assertEquals("Sony BRAVIA", cleanName("  Sony BRAVIA \n", 64, "x"))
        assertEquals("x", cleanName("   \u0007 ", 64, "x"))
        assertEquals("abc", cleanName("a\u0000b\u007fc", 64, "x"))
        assertEquals(64, cleanName("a".repeat(100), 64, "x").length)
        // Vekil çift (emoji) ortadan bölünmez.
        val cut = cleanName("a".repeat(63) + "😀😀", 64, "x")
        assertTrue(cut == "a".repeat(63) && !Character.isHighSurrogate(cut.last()))
    }

    @Test
    fun deviceNumberIsStableAndServerCompatible() {
        val n = deriveDeviceNumber("abcdef0123456789")
        assertEquals("0B91F5F79909", n)
        // Aynı ANDROID_ID her zaman aynı numara; büyük/küçük harf ve boşluk fark etmez.
        assertEquals(n, deriveDeviceNumber("  ABCDEF0123456789 "))
        assertTrue(n != deriveDeviceNumber("abcdef0123456780"))
        assertTrue(isValidDeviceNumber(n))
        assertTrue(isValidDeviceNumber(randomDeviceNumber(ByteArray(6) { 255.toByte() })))
        assertEquals("000102030405", randomDeviceNumber(ByteArray(6) { it.toByte() }))
        var threw = false
        try { randomDeviceNumber(ByteArray(3)) } catch (e: IllegalArgumentException) { threw = true }
        assertTrue(threw)
        assertTrue(!isValidDeviceNumber("a43f910c7e2b") && !isValidDeviceNumber("A43F910C7E2") && !isValidDeviceNumber("A4:3F:91:0C:7E:2B"))
    }

    @Test
    fun badAndroidIdsAreNotUsed() {
        assertTrue(!usableAndroidId(null))
        assertTrue(!usableAndroidId(""))
        assertTrue(!usableAndroidId("1234"))
        assertTrue(!usableAndroidId("9774d56d682e549c"))
        assertTrue(!usableAndroidId("9774D56D682E549C"))
        assertTrue(!usableAndroidId("0000000000000000"))
        assertTrue(usableAndroidId("abcdef0123456789"))
    }

    @Test
    fun profilesAreValidatedBeforeInstall() {
        fun p(type: String = "xtream", url: String = "http://a.test:8080", user: String = "u", pass: String = "p", name: String = "N", id: String = "prf_1") =
            CloudProfile(id, name, type, url, user, pass, 1)
        assertTrue(isUsableProfile(p()))
        assertTrue(isUsableProfile(p(type = "m3u", url = "https://b.test/l.m3u?u=1&p=2", user = "", pass = "")))
        assertTrue(!isUsableProfile(p(id = "")))
        assertTrue(!isUsableProfile(p(name = "  ")))
        assertTrue(!isUsableProfile(p(url = "ftp://a.test")))
        assertTrue(!isUsableProfile(p(url = "javascript:alert(1)")))
        assertTrue(!isUsableProfile(p(url = "http://a b.test")))
        assertTrue(!isUsableProfile(p(user = "")))
        assertTrue(!isUsableProfile(p(pass = "")))
        assertTrue(!isUsableProfile(p(type = "baska")))
    }

    @Test
    fun secretsDoNotAppearInToString() {
        val profile = CloudProfile("prf_1", "Ev", "xtream", "http://gizli-sunucu.test", "gizli-kullanici", "gizli-parola", 7)
        val text = profile.toString()
        for (secret in listOf("gizli-sunucu", "gizli-kullanici", "gizli-parola")) {
            assertTrue("toString sızdırdı: $secret", !text.contains(secret))
        }
    }
}
