package com.liliplayer.tv

import com.liliplayer.tv.update.UpdateErrorKind
import com.liliplayer.tv.update.UpdateException
import com.liliplayer.tv.update.UpdateInfo
import com.liliplayer.tv.update.isAllowedUpdateHost
import com.liliplayer.tv.update.isNewerVersion
import com.liliplayer.tv.update.parseUpdateInfo
import com.liliplayer.tv.update.sha256Hex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateLogicTest {
    private val sha = "a".repeat(64)
    private fun json(
        code: String = "10", name: String = "\"0.8.0\"", url: String = "\"https://github.com/alikemaldemir/LiLiPlayer/releases/download/v0.8.0/LiLiPlayer-0.8.0.apk\"",
        hash: String = "\"$sha\"", size: String = "12345678", notes: String = "\"Yeni özellikler\"",
    ) = """{"versionCode":$code,"versionName":$name,"apkUrl":$url,"sha256":$hash,"size":$size,"notes":$notes}"""

    private fun rejects(text: String, kind: UpdateErrorKind = UpdateErrorKind.INVALID): Boolean =
        try { parseUpdateInfo(text); false } catch (e: UpdateException) { e.kind == kind }

    @Test
    fun parsesValidInfo() {
        val info = parseUpdateInfo(json())
        assertEquals(10L, info.versionCode)
        assertEquals("0.8.0", info.versionName)
        assertEquals(sha, info.sha256)
        assertEquals(12345678L, info.size)
        assertEquals("Yeni özellikler", info.notes)
        // SHA büyük harfle gelirse küçüğe çevrilir; notes yoksa boş.
        val upper = parseUpdateInfo(json(hash = "\"${"AB".repeat(32)}\"").replace(",\"notes\":\"Yeni özellikler\"", ""))
        assertEquals("ab".repeat(32), upper.sha256)
        assertEquals("", upper.notes)
        // Kontrol karakterleri notlardan atılır, uzunluk sınırlanır.
        assertEquals("ab", parseUpdateInfo(json(notes = "\"a\\u0000b\"")).notes)
        assertEquals(1000, parseUpdateInfo(json(notes = "\"${"x".repeat(5000)}\"")).notes.length)
    }

    @Test
    fun rejectsBadInfo() {
        assertTrue(rejects(""))
        assertTrue(rejects("[]"))
        assertTrue(rejects("{"))
        assertTrue(rejects(json(code = "0")))
        assertTrue(rejects(json(code = "\"10\"")))
        assertTrue(rejects(json(code = "-3")))
        assertTrue(rejects(json(name = "\"0.8.0 \\n x\"")))
        assertTrue(rejects(json(name = "\"\"")))
        assertTrue(rejects(json(hash = "\"${"a".repeat(63)}\"")))
        assertTrue(rejects(json(hash = "\"${"g".repeat(64)}\"")))
        assertTrue(rejects(json(size = "0")))
        assertTrue(rejects(json(size = "\"5\"")))
        assertTrue(rejects(json(size = "${400L * 1024 * 1024}"), UpdateErrorKind.TOO_LARGE))
        // Adres kuralları: https, GitHub, bu depo, .apk, kullanıcı bilgisi yok.
        for (url in listOf(
            "http://github.com/alikemaldemir/LiLiPlayer/releases/download/v1/a.apk",
            "https://evil.example/alikemaldemir/LiLiPlayer/releases/download/v1/a.apk",
            "https://github.com.evil.example/alikemaldemir/LiLiPlayer/releases/download/v1/a.apk",
            "https://github.com/baska/depo/releases/download/v1/a.apk",
            "https://github.com/alikemaldemir/LiLiPlayer/releases/download/v1/a.zip",
            "https://user:pw@github.com/alikemaldemir/LiLiPlayer/releases/download/v1/a.apk",
            "https://github.com/alikemaldemir/LiLiPlayer/raw/main/a.apk",
            "ftp://github.com/alikemaldemir/LiLiPlayer/releases/download/v1/a.apk",
            "javascript:alert(1)", "",
        )) {
            assertTrue("reddedilmeli: $url", rejects(json(url = "\"$url\"")))
        }
    }

    @Test
    fun hostAllowlist() {
        assertTrue(isAllowedUpdateHost("github.com"))
        assertTrue(isAllowedUpdateHost("GitHub.com"))
        assertTrue(isAllowedUpdateHost("objects.githubusercontent.com"))
        assertTrue(isAllowedUpdateHost("release-assets.githubusercontent.com"))
        assertTrue(!isAllowedUpdateHost("githubusercontent.com"))
        assertTrue(!isAllowedUpdateHost("evilgithubusercontent.com"))
        assertTrue(!isAllowedUpdateHost("github.com.evil.example"))
        assertTrue(!isAllowedUpdateHost("evil.example"))
        assertTrue(!isAllowedUpdateHost(""))
    }

    @Test
    fun versionComparison() {
        val info = UpdateInfo(10, "0.8.0", "u", sha, 1, "")
        assertTrue(isNewerVersion(info, 9))
        assertTrue(!isNewerVersion(info, 10))
        assertTrue(!isNewerVersion(info, 11))
    }

    @Test
    fun sha256OfKnownData() {
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", sha256Hex("".byteInputStream()))
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", sha256Hex("abc".byteInputStream()))
        // Çok parçalı okuma (64 KB'dan büyük) aynı sonucu verir.
        val big = ByteArray(200_000) { (it % 251).toByte() }
        assertEquals(java.security.MessageDigest.getInstance("SHA-256").digest(big).joinToString("") { "%02x".format(it.toInt() and 0xff) },
            sha256Hex(big.inputStream()))
    }
}
