package com.musicwallah.core.lyrics

import com.musicwallah.core.model.LyricLine
import com.musicwallah.core.model.LyricWord

/**
 * Parses standard LRC, enhanced word-synced LRC (<mm:ss.xx>word), and WebVTT/TTML YouTube transcripts.
 */
object LrcParser {

    private val LINE_TAG_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val WORD_TAG_REGEX = Regex("<(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?>([^<]+)")
    private val VTT_CUE_REGEX = Regex("(\\d{2}:)?(\\d{2}):(\\d{2})[.,](\\d{3})\\s*-->\\s*(\\d{2}:)?(\\d{2}):(\\d{2})[.,](\\d{3})")

    fun parseLrc(raw: String): List<LyricLine> {
        val parsed = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { line ->
            val tags = LINE_TAG_REGEX.findAll(line).toList()
            if (tags.isEmpty()) return@forEach
            val stripped = line.replace(LINE_TAG_REGEX, "").trim()
            val words = parseWordTags(stripped)
            val cleanText = if (words.isNotEmpty()) {
                words.joinToString("") { it.text }.trim()
            } else {
                stripped
            }
            if (cleanText.isBlank()) return@forEach

            tags.forEach { m ->
                val timeMs = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues.getOrNull(3))
                parsed.add(LyricLine(timeMs = timeMs, text = cleanText, words = words))
            }
        }
        val sorted = parsed.sortedBy { it.timeMs }
        return sorted.mapIndexed { idx, line ->
            val nextStart = sorted.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4_500L)
            val computedWords = if (line.words.isNotEmpty()) {
                line.words
            } else {
                synthesizeWordTimings(line.text, line.timeMs, nextStart)
            }
            line.copy(endTimeMs = nextStart, words = computedWords)
        }
    }

    fun parseVttOrTtml(raw: String): List<LyricLine> {
        if (raw.contains("<text ", ignoreCase = true) || raw.contains("<p ", ignoreCase = true)) {
            val xmlRegex = Regex("<(?:text|p)[^>]*?(?:start|begin)=\"([^\"]+)\"[^>]*>(.*?)</(?:text|p)>", RegexOption.DOT_MATCHES_ALL)
            return xmlRegex.findAll(raw).mapNotNull { m ->
                val timeStr = m.groupValues[1]
                val ms = timeStr.toDoubleOrNull()?.let { (it * 1000.0).toLong() } ?: parseClock(timeStr)
                val clean = m.groupValues[2]
                    .replace(Regex("<[^>]+>"), " ")
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace("&#39;", "'")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (clean.isBlank()) null else LyricLine(timeMs = ms, text = clean)
            }.toList().let { finalizeEndTimes(it) }
        }

        val lines = mutableListOf<LyricLine>()
        val rawLines = raw.lines()
        var i = 0
        while (i < rawLines.size) {
            val cueMatch = VTT_CUE_REGEX.find(rawLines[i])
            if (cueMatch != null) {
                val startMs = vttGroupsToMs(cueMatch.groupValues, 1)
                val endMs = vttGroupsToMs(cueMatch.groupValues, 5)
                val textBuilder = StringBuilder()
                i++
                while (i < rawLines.size && rawLines[i].isNotBlank()) {
                    textBuilder.append(rawLines[i].replace(Regex("<[^>]+>"), "")).append(' ')
                    i++
                }
                val text = textBuilder.toString().replace(Regex("\\s+"), " ").trim()
                if (text.isNotBlank()) {
                    lines.add(
                        LyricLine(
                            timeMs = startMs,
                            endTimeMs = endMs,
                            text = text,
                            words = synthesizeWordTimings(text, startMs, endMs),
                        ),
                    )
                }
            }
            i++
        }
        return lines
    }

    fun parsePlainText(raw: String): List<LyricLine> =
        raw.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .mapIndexed { idx, text -> LyricLine(timeMs = idx * 4_000L, endTimeMs = (idx + 1) * 4_000L, text = text) }
            .toList()

    private fun parseWordTags(lineBody: String): List<LyricWord> {
        val matches = WORD_TAG_REGEX.findAll(lineBody).toList()
        if (matches.isEmpty()) return emptyList()
        return matches.mapIndexed { idx, m ->
            val start = toMillis(m.groupValues[1], m.groupValues[2], m.groupValues.getOrNull(3))
            val end = matches.getOrNull(idx + 1)?.let {
                toMillis(it.groupValues[1], it.groupValues[2], it.groupValues.getOrNull(3))
            } ?: (start + 450L)
            LyricWord(text = m.groupValues[4], startMs = start, endMs = end)
        }
    }

    private fun synthesizeWordTimings(text: String, startMs: Long, endMs: Long): List<LyricWord> {
        val tokens = text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(tokens.size * 180L)
        val totalChars = tokens.sumOf { it.length.coerceAtLeast(1) }.toFloat()
        var cursor = startMs
        return tokens.map { word ->
            val portion = ((word.length.coerceAtLeast(1) / totalChars) * span).toLong().coerceAtLeast(100L)
            val wStart = cursor
            val wEnd = (cursor + portion).coerceAtMost(endMs.coerceAtLeast(wStart + 100L))
            cursor = wEnd
            LyricWord(text = "$word ", startMs = wStart, endMs = wEnd)
        }
    }

    private fun finalizeEndTimes(list: List<LyricLine>): List<LyricLine> =
        list.sortedBy { it.timeMs }.mapIndexed { idx, line ->
            val next = list.getOrNull(idx + 1)?.timeMs ?: (line.timeMs + 4_000L)
            line.copy(endTimeMs = next, words = synthesizeWordTimings(line.text, line.timeMs, next))
        }

    private fun toMillis(minStr: String, secStr: String, fracStr: String?): Long {
        val min = minStr.toLongOrNull() ?: 0L
        val sec = secStr.toLongOrNull() ?: 0L
        val fracMs = when (fracStr?.length) {
            1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
            2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
            3 -> fracStr.toLongOrNull() ?: 0L
            else -> 0L
        }
        return (min * 60L + sec) * 1000L + fracMs
    }

    private fun vttGroupsToMs(groups: List<String>, startIdx: Int): Long {
        val hrs = groups[startIdx].removeSuffix(":").toLongOrNull() ?: 0L
        val min = groups[startIdx + 1].toLongOrNull() ?: 0L
        val sec = groups[startIdx + 2].toLongOrNull() ?: 0L
        val ms = groups[startIdx + 3].toLongOrNull() ?: 0L
        return ((hrs * 3600L) + (min * 60L) + sec) * 1000L + ms
    }

    private fun parseClock(clock: String): Long {
        val parts = clock.split(":")
        return when (parts.size) {
            3 -> ((parts[0].toDoubleOrNull() ?: 0.0) * 3600 + (parts[1].toDoubleOrNull() ?: 0.0) * 60 + (parts[2].toDoubleOrNull() ?: 0.0)).let { (it * 1000).toLong() }
            2 -> ((parts[0].toDoubleOrNull() ?: 0.0) * 60 + (parts[1].toDoubleOrNull() ?: 0.0)).let { (it * 1000).toLong() }
            else -> 0L
        }
    }
}
