package com.musicwallah.core.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserAndTransliteratorTest {

    @Test
    fun parsesStandardSyncedLrcWithWordTimings() {
        val raw = "[00:12.50]Hello world\n[00:16.00]Music Wallah"
        val lines = LrcParser.parseLrc(raw)
        assertEquals(2, lines.size)
        assertEquals(12_500L, lines[0].timeMs)
        assertEquals("Hello world", lines[0].text)
        assertTrue(lines[0].words.isNotEmpty())
        assertEquals(16_000L, lines[1].timeMs)
    }

    @Test
    fun romanizesDevanagariText() {
        val out = Transliterator.romanize("नमस्ते")
        assertTrue(out.isNotBlank())
        assertTrue(out.all { it.code < 128 })
    }

    @Test
    fun romanizesHangulSyllables() {
        val out = Transliterator.romanize("안녕")
        assertEquals("annyeong", out)
    }
}
