package com.musicwallah.core.common

import android.net.Uri

sealed interface ParsedMediaLink {
    data class Video(val videoId: String, val playlistId: String? = null) : ParsedMediaLink
    data class Playlist(val playlistId: String) : ParsedMediaLink
    data class Channel(val channelIdOrHandle: String) : ParsedMediaLink
}

object YouTubeUrlParser {

    private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val URL_EXTRACT_REGEX = Regex("(https?://[^\\s]+)")
    private val SHORTS_OR_LIVE_REGEX = Regex("^/(?:shorts|live|embed|v)/([a-zA-Z0-9_-]{11})")

    fun extractFirstUrl(rawText: String): String? =
        URL_EXTRACT_REGEX.find(rawText.trim())?.groupValues?.getOrNull(1)

    fun parse(input: String): ParsedMediaLink? {
        val trimmed = input.trim()
        if (VIDEO_ID_REGEX.matches(trimmed)) {
            return ParsedMediaLink.Video(videoId = trimmed)
        }
        val candidateUrl = extractFirstUrl(trimmed) ?: trimmed
        val uri = runCatching { Uri.parse(candidateUrl) }.getOrNull() ?: return null
        val host = uri.host?.lowercase() ?: return null
        if (!isSupportedHost(host)) return null

        val path = uri.path.orEmpty()
        val listParam = uri.getQueryParameter("list")?.takeIf { it.isNotBlank() }

        // youtu.be/<id>
        if (host == "youtu.be") {
            val id = path.trimStart('/').substringBefore('/').takeIf { VIDEO_ID_REGEX.matches(it) }
            return id?.let { ParsedMediaLink.Video(videoId = it, playlistId = listParam) }
        }

        // /watch?v=<id>
        uri.getQueryParameter("v")?.takeIf { VIDEO_ID_REGEX.matches(it) }?.let { vid ->
            return ParsedMediaLink.Video(videoId = vid, playlistId = listParam)
        }

        // /shorts/<id>, /live/<id>, /embed/<id>
        SHORTS_OR_LIVE_REGEX.find(path)?.groupValues?.getOrNull(1)?.let { vid ->
            return ParsedMediaLink.Video(videoId = vid, playlistId = listParam)
        }

        // /playlist?list=<id>
        if (path.startsWith("/playlist") && listParam != null) {
            return ParsedMediaLink.Playlist(listParam)
        }

        // /channel/<id> or /@handle
        if (path.startsWith("/channel/")) {
            val channelId = path.removePrefix("/channel/").substringBefore('/')
            if (channelId.isNotBlank()) return ParsedMediaLink.Channel(channelId)
        }
        if (path.startsWith("/@")) {
            val handle = path.substringAfter('/').substringBefore('/')
            if (handle.isNotBlank()) return ParsedMediaLink.Channel(handle)
        }

        return listParam?.let { ParsedMediaLink.Playlist(it) }
    }

    fun looksLikeYouTubeLink(input: String): Boolean = parse(input) != null

    private fun isSupportedHost(host: String): Boolean =
        host == "youtu.be" ||
            host == "youtube.com" ||
            host == "www.youtube.com" ||
            host == "m.youtube.com" ||
            host == "music.youtube.com" ||
            host == "youtube-nocookie.com" ||
            host == "www.youtube-nocookie.com"
}
