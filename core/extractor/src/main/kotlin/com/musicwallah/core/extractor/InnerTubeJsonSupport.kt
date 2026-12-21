package com.musicwallah.core.extractor

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

internal fun JsonElement?.objOrNull(): JsonObject? = this as? JsonObject
internal fun JsonElement?.arrOrNull(): JsonArray? = this as? JsonArray
internal fun JsonElement?.primOrNull(): JsonPrimitive? = this as? JsonPrimitive

internal fun JsonElement?.str(key: String): String? =
    this.objOrNull()?.get(key)?.primOrNull()?.content?.takeIf { it.isNotBlank() && it != "null" }

internal fun JsonElement?.int(key: String): Int? =
    this.objOrNull()?.get(key)?.primOrNull()?.intOrNull

internal fun JsonElement?.long(key: String): Long? =
    this.objOrNull()?.get(key)?.primOrNull()?.longOrNull

internal fun JsonElement?.bool(key: String): Boolean? =
    this.objOrNull()?.get(key)?.primOrNull()?.booleanOrNull

internal fun JsonElement?.obj(key: String): JsonObject? =
    this.objOrNull()?.get(key)?.objOrNull()

internal fun JsonElement?.arr(key: String): JsonArray? =
    this.objOrNull()?.get(key)?.arrOrNull()

internal fun JsonElement?.atPath(vararg keys: Any): JsonElement? {
    var cursor: JsonElement? = this
    for (key in keys) {
        cursor = when (key) {
            is String -> cursor.objOrNull()?.get(key)
            is Int -> cursor.arrOrNull()?.getOrNull(key)
            else -> return null
        } ?: return null
    }
    return cursor
}

internal fun JsonElement?.runsText(): String =
    this.objOrNull()?.get("runs").arrOrNull()
        ?.mapNotNull { it.str("text") }
        ?.joinToString("")
        ?.trim()
        ?: this.objOrNull()?.str("simpleText")?.trim()
        ?: this.objOrNull()?.str("content")?.trim()
        ?: ""

internal fun JsonElement?.bestThumbnailUrl(): String? {
    val thumbs = this.arr("thumbnails")
        ?: this.atPath("musicThumbnailRenderer", "thumbnail", "thumbnails").arrOrNull()
        ?: this.atPath("croppedSquareThumbnailRenderer", "thumbnail", "thumbnails").arrOrNull()
        ?: return null
    return thumbs
        .mapNotNull { item ->
            val url = item.str("url") ?: return@mapNotNull null
            val width = item.int("width") ?: 0
            width to url
        }
        .maxByOrNull { it.first }
        ?.second
        ?.let { if (it.startsWith("//")) "https:$it" else it }
}

internal fun JsonElement?.hasExplicitBadge(): Boolean {
    val badges = this.arr("badges") ?: return false
    return badges.any { badge ->
        val iconType = badge.atPath("musicInlineBadgeRenderer", "icon", "iconType")?.primOrNull()?.content
        val label = badge.atPath("musicInlineBadgeRenderer", "accessibilityData", "accessibilityData", "label")
            ?.primOrNull()?.content
        iconType == "MUSIC_EXPLICIT_BADGE" || label?.contains("explicit", ignoreCase = true) == true
    }
}
