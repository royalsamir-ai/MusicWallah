package com.musicwallah.core.network

import java.security.MessageDigest

object AuthHeaderBuilder {

    const val MUSIC_ORIGIN = "https://music.youtube.com"
    const val YOUTUBE_ORIGIN = "https://www.youtube.com"

    fun buildSapisidHash(
        sapisid: String,
        origin: String = MUSIC_ORIGIN,
        epochSeconds: Long = System.currentTimeMillis() / 1000L,
    ): String {
        val digest = MessageDigest.getInstance("SHA-1")
            .digest("$epochSeconds $sapisid $origin".toByteArray(Charsets.UTF_8))
        val hex = buildString(digest.size * 2) {
            for (b in digest) {
                append(((b.toInt() ushr 4) and 0xF).toString(16))
                append((b.toInt() and 0xF).toString(16))
            }
        }
        return "SAPISIDHASH ${epochSeconds}_$hex"
    }

    fun extractCookieValue(cookieHeader: String, cookieName: String): String? {
        return cookieHeader
            .split(';')
            .map { it.trim() }
            .firstOrNull { it.startsWith("$cookieName=") }
            ?.substringAfter('=')
            ?.takeIf { it.isNotBlank() }
    }

    fun extractSapisid(cookieHeader: String): String? =
        extractCookieValue(cookieHeader, "SAPISID")
            ?: extractCookieValue(cookieHeader, "__Secure-3PAPISID")
            ?: extractCookieValue(cookieHeader, "__Secure-1PAPISID")
}
