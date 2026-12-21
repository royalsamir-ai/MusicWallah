package com.musicwallah.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeUrlParserTest {

    @Test
    fun parsesStandardMusicWatchUrl() {
        val result = YouTubeUrlParser.parse("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=PL123")
        assertTrue(result is ParsedMediaLink.Video)
        val video = result as ParsedMediaLink.Video
        assertEquals("dQw4w9WgXcQ", video.videoId)
        assertEquals("PL123", video.playlistId)
    }

    @Test
    fun parsesShortLink() {
        val result = YouTubeUrlParser.parse("https://youtu.be/abcDEF123_-")
        assertEquals(ParsedMediaLink.Video("abcDEF123_-"), result)
    }

    @Test
    fun parsesPlaylistLink() {
        val result = YouTubeUrlParser.parse("https://www.youtube.com/playlist?list=RDCLAK5uy_test")
        assertEquals(ParsedMediaLink.Playlist("RDCLAK5uy_test"), result)
    }

    @Test
    fun rejectsNonYouTubeHost() {
        assertNull(YouTubeUrlParser.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
    }
}
