package com.musicwallah.core.extractor

import com.musicwallah.core.common.Formatters
import com.musicwallah.core.model.AlbumRef
import com.musicwallah.core.model.ArtistRef
import com.musicwallah.core.model.AudioStreamOption
import com.musicwallah.core.model.BrowsePage
import com.musicwallah.core.model.CommentsPage
import com.musicwallah.core.model.HomeChip
import com.musicwallah.core.model.HomeFeed
import com.musicwallah.core.model.HomeSection
import com.musicwallah.core.model.MediaKind
import com.musicwallah.core.model.MediaShelfItem
import com.musicwallah.core.model.PlaylistSummary
import com.musicwallah.core.model.SearchFilter
import com.musicwallah.core.model.SearchResultPage
import com.musicwallah.core.model.StreamBundle
import com.musicwallah.core.model.StreamSourceEngine
import com.musicwallah.core.model.SubtitleOption
import com.musicwallah.core.model.Track
import com.musicwallah.core.model.VideoStreamOption
import com.musicwallah.core.model.YouTubeComment
import com.musicwallah.core.model.upgradeYouTubeThumbnail
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import java.util.UUID

internal object InnerTubeParser {

    fun parseHomeFeed(root: JsonObject): HomeFeed {
        val singleColumn = root.atPath(
            "contents", "singleColumnBrowseResultsRenderer", "tabs", 0, "tabRenderer", "content", "sectionListRenderer",
        ) ?: root.atPath("continuationContents", "sectionListContinuation")

        val chips = singleColumn.atPath("header", "chipCloudRenderer", "chips").arrOrNull()
            .orEmpty()
            .mapNotNull { chip ->
                val renderer = chip.obj("chipCloudChipRenderer") ?: return@mapNotNull null
                val title = renderer.obj("text").runsText()
                val params = renderer.atPath("navigationEndpoint", "browseEndpoint", "params")
                    ?.primOrNull()?.content ?: return@mapNotNull null
                HomeChip(
                    title = title,
                    params = params,
                    isSelected = renderer.bool("isSelected") == true,
                )
            }

        val sections = parseSectionList(singleColumn.arr("contents"))
        val continuation = singleColumn.arr("continuations")?.firstOrNull()
            ?.atPath("nextContinuationData", "continuation")?.primOrNull()?.content

        return HomeFeed(
            sections = sections,
            chips = chips,
            continuation = continuation,
        )
    }

    fun parseMoodsAndGenres(root: JsonObject): HomeFeed {
        val contents = root.atPath(
            "contents", "singleColumnBrowseResultsRenderer", "tabs", 0, "tabRenderer", "content", "sectionListRenderer", "contents",
        ).arrOrNull().orEmpty()

        val sections = contents.mapIndexedNotNull { idx, section ->
            val grid = section.obj("gridRenderer") ?: return@mapIndexedNotNull null
            val title = grid.atPath("header", "gridHeaderRenderer", "title").runsText().ifBlank { "Moods & Genres" }
            val items = grid.arr("items").orEmpty().mapNotNull { item ->
                val btn = item.obj("musicNavigationButtonRenderer") ?: return@mapNotNull null
                val label = btn.obj("buttonText").runsText()
                val endpoint = btn.atPath("clickCommand", "browseEndpoint") ?: return@mapNotNull null
                val browseId = endpoint.str("browseId") ?: return@mapNotNull null
                val params = endpoint.str("params")
                MediaShelfItem(
                    id = "$browseId:${params.orEmpty()}",
                    title = label,
                    subtitle = "Explore",
                    kind = MediaKind.PLAYLIST,
                    browseId = browseId,
                    params = params,
                )
            }
            if (items.isEmpty()) null else HomeSection(
                id = "moods_$idx",
                title = title,
                items = items,
                isGrid = true,
            )
        }
        return HomeFeed(sections = sections)
    }

    fun parseSearchSuggestions(root: JsonObject): List<String> {
        val contents = root.arr("contents").orEmpty()
        val suggestions = mutableListOf<String>()
        contents.forEach { block ->
            val items = block.atPath("searchSuggestionsSectionRenderer", "contents").arrOrNull().orEmpty()
            items.forEach { item ->
                val text = item.atPath("searchSuggestionRenderer", "navigationEndpoint", "searchEndpoint", "query")
                    ?.primOrNull()?.content
                    ?.takeIf { it.isNotBlank() }
                    ?: item.atPath("searchSuggestionRenderer", "suggestion").runsText()
                        .takeIf { it.isNotBlank() }
                    ?: item.atPath("historySuggestionRenderer", "navigationEndpoint", "searchEndpoint", "query")
                        ?.primOrNull()?.content
                        ?.takeIf { it.isNotBlank() }
                if (!text.isNullOrBlank()) suggestions.add(text)
            }
        }
        return suggestions.distinct()
    }

    fun parseSearchResults(root: JsonObject, query: String, filter: SearchFilter): SearchResultPage {
        val sectionList = root.atPath(
            "contents", "tabbedSearchResultsRenderer", "tabs", 0, "tabRenderer", "content", "sectionListRenderer",
        ) ?: root.atPath("continuationContents", "musicShelfContinuation")

        val sections = if (sectionList?.obj("contents") == null && sectionList?.arr("contents") != null) {
            parseSectionList(sectionList.arr("contents"))
        } else {
            val shelfItems = sectionList?.arr("contents").orEmpty().mapNotNull { parseShelfItem(it) }
            if (shelfItems.isEmpty()) emptyList() else listOf(
                HomeSection(id = "search_cont", title = filter.label, items = shelfItems),
            )
        }

        val continuation = sectionList?.arr("continuations")?.firstOrNull()
            ?.atPath("nextContinuationData", "continuation")?.primOrNull()?.content
            ?: sectionList?.arr("contents")?.lastOrNull()
                ?.atPath("musicShelfRenderer", "continuations", 0, "nextContinuationData", "continuation")
                ?.primOrNull()?.content

        return SearchResultPage(
            query = query,
            filter = filter,
            sections = sections,
            continuation = continuation,
        )
    }

    fun parseBrowsePage(root: JsonObject, browseId: String): BrowsePage {
        val twoCol = root.atPath("contents", "twoColumnBrowseResultsRenderer")
        val header = root.atPath("header", "musicDetailHeaderRenderer")
            ?: root.atPath("header", "musicImmersiveHeaderRenderer")
            ?: root.atPath("header", "musicEditablePlaylistDetailHeaderRenderer", "header", "musicDetailHeaderRenderer")
            ?: twoCol?.atPath("tabs", 0, "tabRenderer", "content", "sectionListRenderer", "contents", 0, "musicResponsiveHeaderRenderer")

        val title = header.obj("title").runsText().ifBlank { "Collection" }
        val subtitle = header.obj("subtitle").runsText()
        val description = header.obj("description").runsText().takeIf { it.isNotBlank() }
        val thumbnailUrl = header.obj("thumbnail").bestThumbnailUrl()

        val sectionContents = twoCol?.atPath("secondaryContents", "sectionListRenderer", "contents").arrOrNull()
            ?: root.atPath("contents", "singleColumnBrowseResultsRenderer", "tabs", 0, "tabRenderer", "content", "sectionListRenderer", "contents").arrOrNull()
            ?: JsonArray(emptyList())

        val tracks = mutableListOf<Track>()
        val relatedSections = mutableListOf<HomeSection>()
        var continuation: String? = null

        sectionContents.forEachIndexed { idx, entry ->
            val shelf = entry.obj("musicPlaylistShelfRenderer") ?: entry.obj("musicShelfRenderer")
            if (shelf != null) {
                shelf.arr("contents").orEmpty().forEach { item ->
                    parseResponsiveTrack(item.obj("musicResponsiveListItemRenderer"))?.let { tracks.add(it) }
                }
                if (continuation == null) {
                    continuation = shelf.arr("continuations")?.firstOrNull()
                        ?.atPath("nextContinuationData", "continuation")?.primOrNull()?.content
                }
            } else {
                parseSection(entry, idx)?.let { relatedSections.add(it) }
            }
        }

        return BrowsePage(
            id = browseId,
            title = title,
            subtitle = subtitle,
            description = description,
            thumbnailUrl = upgradeYouTubeThumbnail(thumbnailUrl),
            tracks = tracks,
            relatedSections = relatedSections,
            continuation = continuation,
        )
    }

    fun parseUpNextQueue(root: JsonObject): List<Track> {
        val contents = root.atPath(
            "contents", "singleColumnMusicWatchNextResultsRenderer", "tabbedRenderer",
            "watchNextTabbedResultsRenderer", "tabs", 0, "tabRenderer", "content",
            "musicQueueRenderer", "content", "playlistPanelRenderer", "contents",
        ).arrOrNull() ?: return emptyList()

        return contents.mapNotNull { entry ->
            val renderer = entry.obj("playlistPanelVideoRenderer") ?: return@mapNotNull null
            val videoId = renderer.str("videoId") ?: return@mapNotNull null
            val title = renderer.obj("title").runsText().ifBlank { return@mapNotNull null }
            val bylineRuns = renderer.atPath("longBylineText", "runs").arrOrNull().orEmpty()
            val artists = bylineRuns
                .filter { run ->
                    val pageType = run.atPath(
                        "navigationEndpoint", "browseEndpoint", "browseEndpointContextSupportedConfigs",
                        "browseEndpointContextMusicConfig", "pageType",
                    )?.primOrNull()?.content
                    pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == null
                }
                .map { it.str("text").orEmpty().trim() }
                .filter { it.isNotBlank() && it != "•" && !it.contains("views", true) && !it.contains("plays", true) }
                .take(3)
                .map { ArtistRef(id = null, name = it) }
            val lengthText = renderer.obj("lengthText").runsText()
            val thumb = renderer.obj("thumbnail").bestThumbnailUrl()
            Track(
                id = videoId,
                title = title,
                artists = artists.ifEmpty { listOf(ArtistRef(null, renderer.obj("shortBylineText").runsText().ifBlank { "Artist" })) },
                durationMs = Formatters.parseDurationTextToMs(lengthText),
                thumbnailUrl = thumb,
                highResThumbnailUrl = upgradeYouTubeThumbnail(thumb),
                setVideoId = renderer.str("playlistSetVideoId"),
                isExplicit = renderer.hasExplicitBadge(),
            )
        }
    }

    fun parseLibraryPlaylists(root: JsonObject): List<PlaylistSummary> {
        val contents = root.atPath(
            "contents", "singleColumnBrowseResultsRenderer", "tabs", 0, "tabRenderer", "content", "sectionListRenderer", "contents",
        ).arrOrNull().orEmpty()

        val result = mutableListOf<PlaylistSummary>()
        contents.forEach { section ->
            val items = section.atPath("gridRenderer", "items").arrOrNull()
                ?: section.atPath("musicShelfRenderer", "contents").arrOrNull()
                ?: section.atPath("musicCarouselShelfRenderer", "contents").arrOrNull()
                ?: return@forEach
            items.forEach { entry ->
                val twoRow = entry.obj("musicTwoRowItemRenderer")
                if (twoRow != null) {
                    val browseId = twoRow.atPath("navigationEndpoint", "browseEndpoint", "browseId")
                        ?.primOrNull()?.content ?: return@forEach
                    result.add(
                        PlaylistSummary(
                            id = browseId,
                            title = twoRow.obj("title").runsText(),
                            author = twoRow.obj("subtitle").runsText(),
                            thumbnailUrl = twoRow.obj("thumbnailRenderer").bestThumbnailUrl(),
                            isFromCloudSync = true,
                        ),
                    )
                }
            }
        }
        return result.distinctBy { it.id }
    }

    fun parseAccountIdentity(root: JsonObject): Triple<String, String, String?>? {
        val header = root.atPath(
            "actions", 0, "openPopupAction", "popup", "multiPageMenuRenderer", "header", "activeAccountHeaderRenderer",
        ) ?: return null
        val name = header.obj("accountName").runsText().ifBlank { "YouTube Account" }
        val handle = header.obj("channelHandle").runsText().ifBlank {
            header.obj("email").runsText()
        }
        val avatar = header.obj("accountPhoto").bestThumbnailUrl()
        return Triple(name, handle, avatar)
    }

    fun parseCommentsFromNext(root: JsonObject, videoId: String): CommentsPage {
        val comments = mutableListOf<YouTubeComment>()
        var continuation: String? = null
        var totalCount: String? = null
        var createParams: String? = null

        val endpoints = root.arr("onResponseReceivedEndpoints").orEmpty()
        endpoints.forEach { ep ->
            val headerItems = ep.atPath("reloadContinuationItemsCommand", "continuationItems").arrOrNull()
                ?: ep.atPath("appendContinuationItemsAction", "continuationItems").arrOrNull()
                ?: return@forEach
            headerItems.forEach { item ->
                item.obj("commentsHeaderRenderer")?.let { header ->
                    totalCount = header.obj("countText").runsText().ifBlank { null }
                    createParams = header.atPath(
                        "createRenderer", "commentSimpleboxRenderer", "submitButton", "buttonRenderer",
                        "serviceEndpoint", "createCommentEndpoint", "createCommentParams",
                    )?.primOrNull()?.content
                }
                item.obj("commentThreadRenderer")?.let { thread ->
                    val commentRenderer = thread.atPath("comment", "commentRenderer")
                    if (commentRenderer != null) {
                        val cid = commentRenderer.str("commentId") ?: UUID.randomUUID().toString()
                        comments.add(
                            YouTubeComment(
                                commentId = cid,
                                authorName = commentRenderer.obj("authorText").runsText().ifBlank { "Listener" },
                                authorAvatarUrl = commentRenderer.obj("authorThumbnail").bestThumbnailUrl(),
                                authorChannelId = commentRenderer.atPath("authorEndpoint", "browseEndpoint", "browseId")
                                    ?.primOrNull()?.content,
                                text = commentRenderer.obj("contentText").runsText(),
                                publishedTimeText = commentRenderer.obj("publishedTimeText").runsText(),
                                likeCountText = commentRenderer.obj("voteCount").runsText().ifBlank { "0" },
                                replyCount = commentRenderer.int("replyCount") ?: 0,
                                isPinned = commentRenderer.obj("pinnedCommentBadge") != null,
                                isHearted = commentRenderer.atPath("actionButtons", "commentActionButtonsRenderer", "creatorHeart") != null,
                            ),
                        )
                    }
                }
                item.atPath("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token")
                    ?.primOrNull()?.content?.let { continuation = it }
            }
        }

        // Also look for initial comments continuation token when called with /next
        if (continuation == null && comments.isEmpty()) {
            continuation = findCommentContinuationToken(root)
        }

        // Support frameworkUpdates entity mutations used on newer YouTube comments responses
        if (comments.isEmpty()) {
            root.atPath("frameworkUpdates", "entityBatchUpdate", "mutations").arrOrNull().orEmpty().forEach { mut ->
                val payload = mut.atPath("payload", "commentEntityPayload") ?: return@forEach
                val props = payload.obj("properties") ?: return@forEach
                val author = payload.obj("author")
                val toolbar = payload.obj("toolbar")
                comments.add(
                    YouTubeComment(
                        commentId = props.str("commentId") ?: UUID.randomUUID().toString(),
                        authorName = author.str("displayName") ?: "Listener",
                        authorAvatarUrl = author.str("avatarThumbnailUrl"),
                        authorChannelId = author.str("channelId"),
                        text = props.obj("content").runsText(),
                        publishedTimeText = props.str("publishedTime").orEmpty(),
                        likeCountText = toolbar.str("likeCountNotliked").orEmpty().ifBlank { "0" },
                        replyCount = toolbar.str("replyCount")?.toIntOrNull() ?: 0,
                    ),
                )
            }
        }

        return CommentsPage(
            videoId = videoId,
            comments = comments,
            totalCountText = totalCount,
            continuation = continuation,
            createCommentParams = createParams,
        )
    }

    fun findCommentContinuationToken(root: JsonElement): String? {
        val panels = root.arr("engagementPanels").orEmpty()
        for (panel in panels) {
            val renderer = panel.obj("engagementPanelSectionListRenderer") ?: continue
            val panelId = renderer.str("panelIdentifier").orEmpty()
            if (panelId.contains("comment", ignoreCase = true)) {
                val token = renderer.atPath(
                    "content", "sectionListRenderer", "contents", 0, "itemSectionRenderer", "contents", 0,
                    "continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token",
                )?.primOrNull()?.content
                if (!token.isNullOrBlank()) return token
            }
        }
        return null
    }

    fun parsePlayerStreamBundle(
        root: JsonObject,
        fallbackVideoId: String,
        urlDecoder: ((rawUrl: String?, signatureCipher: String?) -> String?)? = null,
    ): StreamBundle? {
        val streamingData = root.obj("streamingData") ?: return null
        val details = root.obj("videoDetails")
        val videoId = details.str("videoId") ?: fallbackVideoId
        val title = details.str("title") ?: "Unknown Track"
        val author = details.str("author") ?: "Unknown Artist"
        val durationMs = (details.str("lengthSeconds")?.toLongOrNull() ?: 0L) * 1000L
        val isLive = details.bool("isLive") == true
        val thumb = details.obj("thumbnail").bestThumbnailUrl()
        val hlsUrl = streamingData.str("hlsManifestUrl")
        val expiresInSec = streamingData.str("expiresInSeconds")?.toLongOrNull() ?: 18_000L
        val trackingUrl = root.atPath("playbackTracking", "videostatsPlaybackUrl", "baseUrl")?.primOrNull()?.content

        val adaptive = streamingData.arr("adaptiveFormats").orEmpty()
        val muxed = streamingData.arr("formats").orEmpty()

        val audioStreams = mutableListOf<AudioStreamOption>()
        val videoStreams = mutableListOf<VideoStreamOption>()

        adaptive.forEach { fmt ->
            val rawUrl = fmt.str("url")
            val cipher = fmt.str("signatureCipher") ?: fmt.str("cipher")
            val url = if (urlDecoder != null) {
                urlDecoder(rawUrl, cipher)
            } else {
                rawUrl
            } ?: return@forEach
            val mime = fmt.str("mimeType").orEmpty()
            val itag = fmt.int("itag") ?: 0
            val bitrate = fmt.int("bitrate") ?: 0
            val avgBitrate = fmt.int("averageBitrate") ?: bitrate
            val codec = mime.substringAfter("codecs=\"", "").substringBefore('"')
            if (mime.startsWith("audio/")) {
                audioStreams.add(
                    AudioStreamOption(
                        itag = itag,
                        url = url,
                        mimeType = mime.substringBefore(';'),
                        codec = codec,
                        bitrateBps = bitrate,
                        averageBitrateKbps = (avgBitrate / 1000).coerceAtLeast(1),
                        sampleRateHz = fmt.str("audioSampleRate")?.toIntOrNull() ?: 48_000,
                    ),
                )
            } else if (mime.startsWith("video/")) {
                videoStreams.add(
                    VideoStreamOption(
                        itag = itag,
                        url = url,
                        mimeType = mime.substringBefore(';'),
                        codec = codec,
                        width = fmt.int("width") ?: 0,
                        height = fmt.int("height") ?: 0,
                        fps = fmt.int("fps") ?: 30,
                        bitrateBps = bitrate,
                        isVideoOnly = true,
                    ),
                )
            }
        }

        muxed.forEach { fmt ->
            val rawUrl = fmt.str("url")
            val cipher = fmt.str("signatureCipher") ?: fmt.str("cipher")
            val url = if (urlDecoder != null) {
                urlDecoder(rawUrl, cipher)
            } else {
                rawUrl
            } ?: return@forEach
            val mime = fmt.str("mimeType").orEmpty()
            videoStreams.add(
                VideoStreamOption(
                    itag = fmt.int("itag") ?: 0,
                    url = url,
                    mimeType = mime.substringBefore(';'),
                    codec = mime.substringAfter("codecs=\"", "").substringBefore('"'),
                    width = fmt.int("width") ?: 0,
                    height = fmt.int("height") ?: 0,
                    fps = fmt.int("fps") ?: 30,
                    bitrateBps = fmt.int("bitrate") ?: 0,
                    isVideoOnly = false,
                ),
            )
        }

        val subtitles = root.atPath("captions", "playerCaptionsTracklistRenderer", "captionTracks")
            .arrOrNull().orEmpty().mapNotNull { cap ->
                val baseUrl = cap.str("baseUrl") ?: return@mapNotNull null
                val lang = cap.str("languageCode") ?: "en"
                SubtitleOption(
                    languageTag = lang,
                    displayName = cap.obj("name").runsText().ifBlank { lang },
                    url = if (baseUrl.contains("fmt=")) baseUrl else "$baseUrl&fmt=vtt",
                    mimeType = "text/vtt",
                    isAutoGenerated = cap.str("kind") == "asr",
                )
            }

        if (audioStreams.isEmpty() && videoStreams.isEmpty() && hlsUrl.isNullOrBlank()) return null

        return StreamBundle(
            videoId = videoId,
            title = title,
            author = author,
            durationMs = durationMs,
            thumbnailUrl = upgradeYouTubeThumbnail(thumb),
            isLive = isLive,
            hlsManifestUrl = hlsUrl,
            audioStreams = audioStreams.sortedByDescending { it.averageBitrateKbps },
            videoStreams = videoStreams.sortedByDescending { it.height },
            subtitles = subtitles,
            playbackTrackingUrl = trackingUrl,
            engine = StreamSourceEngine.INNERTUBE_CLIENT,
            expiresAtEpochMs = System.currentTimeMillis() + (expiresInSec * 1000L),
        )
    }

    private fun parseSectionList(contents: JsonArray?): List<HomeSection> =
        contents.orEmpty().mapIndexedNotNull { idx, elem -> parseSection(elem, idx) }

    private fun parseSection(elem: JsonElement, index: Int): HomeSection? {
        elem.obj("musicCarouselShelfRenderer")?.let { shelf ->
            val header = shelf.atPath("header", "musicCarouselShelfBasicHeaderRenderer")
            val title = header.obj("title").runsText().ifBlank { "Featured" }
            val strapline = header.obj("strapline").runsText().takeIf { it.isNotBlank() }
            val moreBrowse = header.atPath("moreContentButton", "buttonRenderer", "navigationEndpoint", "browseEndpoint")
            val items = shelf.arr("contents").orEmpty().mapNotNull { parseShelfItem(it) }
            if (items.isEmpty()) return null
            return HomeSection(
                id = "carousel_${index}_${title.hashCode()}",
                title = title,
                strapline = strapline,
                items = items,
                browseId = moreBrowse.str("browseId"),
                params = moreBrowse.str("params"),
            )
        }

        elem.obj("musicShelfRenderer")?.let { shelf ->
            val title = shelf.obj("title").runsText().ifBlank { "Results" }
            val items = shelf.arr("contents").orEmpty().mapNotNull { parseShelfItem(it) }
            if (items.isEmpty()) return null
            return HomeSection(
                id = "shelf_${index}_${title.hashCode()}",
                title = title,
                items = items,
            )
        }

        elem.obj("musicCardShelfRenderer")?.let { card ->
            val title = card.obj("title").runsText()
            val subtitle = card.obj("subtitle").runsText()
            val videoId = card.atPath("title", "runs", 0, "navigationEndpoint", "watchEndpoint", "videoId")
                ?.primOrNull()?.content
                ?: card.atPath("onTap", "watchEndpoint", "videoId")?.primOrNull()?.content
            val browseId = card.atPath("title", "runs", 0, "navigationEndpoint", "browseEndpoint", "browseId")
                ?.primOrNull()?.content
            val thumb = card.obj("thumbnail").bestThumbnailUrl()
            val kind = when {
                videoId != null -> MediaKind.SONG
                browseId?.startsWith("UC") == true -> MediaKind.ARTIST
                browseId?.startsWith("MPRE") == true -> MediaKind.ALBUM
                else -> MediaKind.PLAYLIST
            }
            val topItem = MediaShelfItem(
                id = videoId ?: browseId ?: "card_$index",
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumb,
                kind = kind,
                videoId = videoId,
                browseId = browseId,
            )
            val subItems = card.arr("contents").orEmpty().mapNotNull { parseShelfItem(it) }
            return HomeSection(
                id = "top_result_$index",
                title = card.atPath("header", "musicCardShelfHeaderBasicRenderer", "title").runsText().ifBlank { "Top result" },
                items = listOf(topItem) + subItems,
            )
        }

        elem.obj("gridRenderer")?.let { grid ->
            val title = grid.atPath("header", "gridHeaderRenderer", "title").runsText().ifBlank { "Explore" }
            val items = grid.arr("items").orEmpty().mapNotNull { parseShelfItem(it) }
            if (items.isEmpty()) return null
            return HomeSection(
                id = "grid_${index}_${title.hashCode()}",
                title = title,
                items = items,
                isGrid = true,
            )
        }

        return null
    }

    private fun parseShelfItem(entry: JsonElement): MediaShelfItem? {
        entry.obj("musicTwoRowItemRenderer")?.let { twoRow ->
            val title = twoRow.obj("title").runsText().ifBlank { return null }
            val subtitle = twoRow.obj("subtitle").runsText()
            val thumb = twoRow.obj("thumbnailRenderer").bestThumbnailUrl()
            val nav = twoRow.obj("navigationEndpoint")
            val videoId = nav.atPath("watchEndpoint", "videoId")?.primOrNull()?.content
            val playlistId = nav.atPath("watchEndpoint", "playlistId")?.primOrNull()?.content
                ?: nav.atPath("watchPlaylistEndpoint", "playlistId")?.primOrNull()?.content
            val browseId = nav.atPath("browseEndpoint", "browseId")?.primOrNull()?.content
            val params = nav.atPath("browseEndpoint", "params")?.primOrNull()?.content
            val pageType = nav.atPath(
                "browseEndpoint", "browseEndpointContextSupportedConfigs",
                "browseEndpointContextMusicConfig", "pageType",
            )?.primOrNull()?.content
            val isLive = subtitle.contains("LIVE", ignoreCase = true) ||
                subtitle.contains("watching", ignoreCase = true)
            val kind = when {
                isLive && videoId != null -> MediaKind.LIVE_STATION
                videoId != null && pageType == null -> {
                    if (twoRow.str("aspectRatio")?.contains("16_9") == true) MediaKind.VIDEO else MediaKind.SONG
                }
                pageType == "MUSIC_PAGE_TYPE_ALBUM" || browseId?.startsWith("MPRE") == true -> MediaKind.ALBUM
                pageType == "MUSIC_PAGE_TYPE_ARTIST" || browseId?.startsWith("UC") == true -> MediaKind.ARTIST
                pageType == "MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE" -> MediaKind.PODCAST
                else -> MediaKind.PLAYLIST
            }
            return MediaShelfItem(
                id = videoId ?: browseId ?: playlistId ?: title,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumb,
                kind = kind,
                browseId = browseId,
                params = params,
                playlistId = playlistId,
                videoId = videoId,
                isLive = isLive,
                isExplicit = twoRow.obj("subtitleBadges") != null && twoRow.hasExplicitBadge(),
            )
        }

        entry.obj("musicResponsiveListItemRenderer")?.let { row ->
            val flex = row.arr("flexColumns").orEmpty()
            val title = flex.getOrNull(0)?.atPath("musicResponsiveListItemFlexColumnRenderer", "text").runsText()
                .ifBlank { return null }
            val subtitle = flex.getOrNull(1)?.atPath("musicResponsiveListItemFlexColumnRenderer", "text").runsText()
            val thumb = row.obj("thumbnail").bestThumbnailUrl()
            val videoId = row.atPath("playlistItemData", "videoId")?.primOrNull()?.content
                ?: row.atPath("overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint", "videoId")?.primOrNull()?.content
                ?: flex.getOrNull(0)?.atPath("musicResponsiveListItemFlexColumnRenderer", "text", "runs", 0, "navigationEndpoint", "watchEndpoint", "videoId")?.primOrNull()?.content
            val browseId = row.atPath("navigationEndpoint", "browseEndpoint", "browseId")?.primOrNull()?.content
            val durationText = row.arr("fixedColumns")?.firstOrNull()
                ?.atPath("musicResponsiveListItemFixedColumnRenderer", "text").runsText()
                ?: Regex("\\b\\d{1,2}:\\d{2}(?::\\d{2})?\\b").find(subtitle)?.value
            val isLive = subtitle.contains("LIVE", ignoreCase = true) ||
                subtitle.contains("watching", ignoreCase = true)
            val kind = when {
                isLive && videoId != null -> MediaKind.LIVE_STATION
                videoId != null && subtitle.contains("Video", ignoreCase = true) -> MediaKind.VIDEO
                videoId != null -> MediaKind.SONG
                browseId?.startsWith("UC") == true -> MediaKind.ARTIST
                browseId?.startsWith("MPRE") == true -> MediaKind.ALBUM
                else -> MediaKind.PLAYLIST
            }
            return MediaShelfItem(
                id = videoId ?: browseId ?: title,
                title = title,
                subtitle = subtitle,
                thumbnailUrl = thumb,
                kind = kind,
                browseId = browseId,
                videoId = videoId,
                isLive = isLive,
                isExplicit = row.hasExplicitBadge(),
                durationMs = Formatters.parseDurationTextToMs(durationText),
            )
        }

        return null
    }

    private fun parseResponsiveTrack(row: JsonObject?): Track? {
        row ?: return null
        val videoId = row.atPath("playlistItemData", "videoId")?.primOrNull()?.content
            ?: row.atPath("overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint", "videoId")?.primOrNull()?.content
            ?: return null
        val flex = row.arr("flexColumns").orEmpty()
        val title = flex.getOrNull(0)?.atPath("musicResponsiveListItemFlexColumnRenderer", "text").runsText()
            .ifBlank { return null }
        val artistCol = flex.getOrNull(1)?.atPath("musicResponsiveListItemFlexColumnRenderer", "text", "runs").arrOrNull().orEmpty()
        val artists = artistCol
            .filter { !it.str("text").isNullOrBlank() && it.str("text")?.trim() != "•" }
            .map { ArtistRef(id = it.atPath("navigationEndpoint", "browseEndpoint", "browseId")?.primOrNull()?.content, name = it.str("text").orEmpty().trim()) }
            .take(4)
        val albumRun = flex.getOrNull(2)?.atPath("musicResponsiveListItemFlexColumnRenderer", "text", "runs", 0)
        val album = albumRun?.str("text")?.let {
            AlbumRef(id = albumRun.atPath("navigationEndpoint", "browseEndpoint", "browseId")?.primOrNull()?.content, name = it)
        }
        val durationText = row.arr("fixedColumns")?.firstOrNull()
            ?.atPath("musicResponsiveListItemFixedColumnRenderer", "text").runsText()
        val thumb = row.obj("thumbnail").bestThumbnailUrl()
        return Track(
            id = videoId,
            title = title,
            artists = artists.ifEmpty { listOf(ArtistRef(null, "Unknown Artist")) },
            album = album,
            durationMs = Formatters.parseDurationTextToMs(durationText),
            thumbnailUrl = thumb,
            highResThumbnailUrl = upgradeYouTubeThumbnail(thumb),
            isExplicit = row.hasExplicitBadge(),
            setVideoId = row.atPath("playlistItemData", "playlistSetVideoId")?.primOrNull()?.content,
        )
    }
}
