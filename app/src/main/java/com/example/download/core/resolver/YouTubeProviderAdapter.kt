package com.example.download.core.resolver

import com.example.download.core.model.DownloadError
import com.example.download.core.model.DownloadErrorMapper
import com.example.download.core.model.MediaPlatform
import com.example.download.core.model.ResolveRequest
import com.example.download.core.model.ResolvedCollectionEntry
import com.example.download.core.model.ResolvedMediaFormat
import com.example.download.core.model.ResolvedMediaKind
import com.example.download.core.model.ResolvedMediaResult
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

class YouTubeProviderAdapter(
    private val httpClient: OkHttpClient,
    private val ytDlpGateway: YtDlpGateway = NoOpYtDlpGateway
) : MediaProviderAdapter {

    companion object {
        private const val CACHE_TTL_MS = 10 * 60 * 1000L
        private val singleVideoCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, ResolvedMediaResult.SingleMedia>>()
        private val videoMutexes = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.sync.Mutex>()

        private fun getCachedSingle(videoId: String): ResolvedMediaResult.SingleMedia? {
            val entry = singleVideoCache[videoId] ?: return null
            if (System.currentTimeMillis() - entry.first > CACHE_TTL_MS) {
                singleVideoCache.remove(videoId)
                return null
            }
            return entry.second
        }

        private fun putCachedSingle(videoId: String, media: ResolvedMediaResult.SingleMedia) {
            if (media.formats.isNotEmpty()) {
                singleVideoCache[videoId] = System.currentTimeMillis() to media
            }
        }
    }

    override val platform: MediaPlatform = MediaPlatform.YOUTUBE

    override fun canHandle(canonicalUrl: String, host: String): Boolean {
        val h = host.lowercase(Locale.ROOT)
        return h == "youtu.be" ||
            h == "youtube.com" ||
            h.endsWith(".youtube.com") ||
            h.contains("youtube-nocookie.com")
    }

    override suspend fun resolve(canonicalUrl: String, request: ResolveRequest): ResolvedMediaResult {
        val diag = StringBuilder()
        val listId = ResolverHttpUtils.extractQueryParam(canonicalUrl, "list")
        val videoId = extractVideoId(canonicalUrl)
        val isChannel = isChannelUrl(canonicalUrl)

        if (request.checkCollection && isChannel) {
            return resolveChannel(canonicalUrl, request, diag)
        }

        if (request.checkCollection && !listId.isNullOrBlank() && (canonicalUrl.contains("/playlist", true) || videoId.isNullOrBlank())) {
            return resolvePlaylist(canonicalUrl, listId, request, diag)
        }

        if (videoId.isNullOrBlank()) {
            val channelAttempt = if (request.checkCollection) resolveChannel(canonicalUrl, request, diag) else null
            if (channelAttempt is ResolvedMediaResult.MediaCollection) return channelAttempt
            return ResolvedMediaResult.Failure(
                error = DownloadError.UnsupportedMedia(
                    mediaType = "youtube-page",
                    technicalDetail = "Could not identify YouTube video, playlist, or channel ID in $canonicalUrl"
                ),
                diagnosticLog = diag.toString()
            )
        }

        val normalizedWatchUrl = "https://www.youtube.com/watch?v=$videoId"

        // 0. Check instant in-memory cache first to avoid slow duplicate extractions
        getCachedSingle(videoId)?.let { cached ->
            return maybeResolvePlaylistOrReturnSingle(
                cached.copy(originalUrl = request.rawUrl),
                canonicalUrl,
                listId,
                request,
                diag
            )
        }

        val mutex = videoMutexes.getOrPut(videoId) { kotlinx.coroutines.sync.Mutex() }
        return mutex.lockWith {
            // Re-check cache inside per-videoId lock
            getCachedSingle(videoId)?.let { cached ->
                return@lockWith maybeResolvePlaylistOrReturnSingle(
                    cached.copy(originalUrl = request.rawUrl),
                    canonicalUrl,
                    listId,
                    request,
                    diag
                )
            }

            var bestCandidate: ResolvedMediaResult.SingleMedia? = null

            // 1. Primary ultra-fast path: NewPipeExtractor (Native JVM + Mozilla Rhino s & n deciphering)
            val newPipeRes = NewPipeYouTubeExtractor.extractVideo(
                httpClient = httpClient,
                originalUrl = request.rawUrl,
                canonicalUrl = normalizedWatchUrl,
                videoId = videoId,
                cookiesHeader = request.cookiesHeader
            )
            newPipeRes.onSuccess { single ->
                if (single.formats.isNotEmpty()) {
                    bestCandidate = single
                }
            }.onFailure { err ->
                diag.appendLine("[newpipe] ${err.message}")
            }

            // If NewPipe succeeded with rich adaptive resolutions (>= 2 distinct video heights), complete & cache immediately
            val currentBest = bestCandidate
            if (currentBest != null && countDistinctVideoHeights(currentBest.formats) >= 2) {
                val complete = ensureFullYouTubeQualityLadder(currentBest, normalizedWatchUrl)
                putCachedSingle(videoId, complete)
                return@lockWith maybeResolvePlaylistOrReturnSingle(complete, canonicalUrl, listId, request, diag)
            }

            // 2. Fast Native JVM path: Multi-client Innertube Player API + HTML ytInitialPlayerResponse (~0.8s)
            val playerResult = fetchInnertubeOrHtmlPlayer(normalizedWatchUrl, videoId, request.cookiesHeader, diag)
            if (playerResult != null) {
                val parsed = parsePlayerJsonResult(
                    originalUrl = request.rawUrl,
                    canonicalUrl = normalizedWatchUrl,
                    videoId = videoId,
                    playerJson = playerResult.playerJson,
                    cookiesHeader = request.cookiesHeader,
                    diag = diag,
                    streamHeaders = playerResult.streamHeaders
                )
                if (parsed is ResolvedMediaResult.SingleMedia) {
                    val merged = mergeSingleMediaCandidates(bestCandidate, parsed, normalizedWatchUrl)
                    val complete = ensureFullYouTubeQualityLadder(merged, normalizedWatchUrl)
                    putCachedSingle(videoId, complete)
                    return@lockWith maybeResolvePlaylistOrReturnSingle(complete, canonicalUrl, listId, request, diag)
                }
            }

            // If NewPipe had at least 1 playable stream, enrich with full quality ladder and return fast
            if (bestCandidate != null) {
                val complete = ensureFullYouTubeQualityLadder(bestCandidate!!, normalizedWatchUrl)
                putCachedSingle(videoId, complete)
                return@lockWith maybeResolvePlaylistOrReturnSingle(complete, canonicalUrl, listId, request, diag)
            }

            // 3. Fallback path: yt-dlp gateway (embedded Python yt-dlp) only if both fast JVM paths failed
            if (ytDlpGateway.isAvailable()) {
                val ytDlpRes = ytDlpGateway.extractSingle(normalizedWatchUrl, request.cookiesFile)
                ytDlpRes.onSuccess { info ->
                    if (info.formats.isNotEmpty()) {
                        val ytSingle = ResolvedMediaResult.SingleMedia(
                            originalUrl = request.rawUrl,
                            canonicalUrl = normalizedWatchUrl,
                            title = info.title,
                            authorOrSource = info.uploader ?: "YouTube",
                            sourceDomain = "youtube.com",
                            platform = MediaPlatform.YOUTUBE,
                            kind = if (info.formats.all { it.isAudioOnly }) ResolvedMediaKind.AUDIO_ONLY else ResolvedMediaKind.SINGLE_VIDEO,
                            thumbnailUrl = info.thumbnailUrl ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg",
                            durationSeconds = info.durationSeconds,
                            formats = info.formats,
                            headers = info.baseHeaders,
                            cookiesHeader = request.cookiesHeader
                        )
                        bestCandidate = mergeSingleMediaCandidates(bestCandidate, ytSingle, normalizedWatchUrl)
                    }
                }.onFailure { err ->
                    diag.appendLine("[yt-dlp] ${err.message}")
                    val mapped = DownloadErrorMapper.fromThrowable(err, "YouTube")
                    if (mapped is DownloadError.ProtectedContent && bestCandidate == null) {
                        return@lockWith ResolvedMediaResult.Failure(mapped, diag.toString())
                    }
                }
            }

            val finalCandidate = bestCandidate
            if (finalCandidate != null) {
                val complete = ensureFullYouTubeQualityLadder(finalCandidate, normalizedWatchUrl)
                putCachedSingle(videoId, complete)
                return@lockWith maybeResolvePlaylistOrReturnSingle(complete, canonicalUrl, listId, request, diag)
            }

            val err = if (diag.contains("UnknownHostException", true) || diag.contains("ConnectException", true)) {
                DownloadError.NetworkUnavailable(diag.toString().ifBlank { "Network unreachable" })
            } else if (diag.contains("timed out", true)) {
                DownloadError.NetworkTimeout(diag.toString())
            } else {
                DownloadError.ExtractionFailed(
                    platformName = "يوتيوب",
                    technicalDetail = diag.toString().ifBlank { "No playable YouTube streams extracted for $videoId" }
                )
            }
            ResolvedMediaResult.Failure(err, diag.toString())
        }
    }

    private suspend inline fun <T> kotlinx.coroutines.sync.Mutex.lockWith(action: () -> T): T {
        this.lock()
        try {
            return action()
        } finally {
            this.unlock()
        }
    }

    private suspend fun maybeResolvePlaylistOrReturnSingle(
        single: ResolvedMediaResult.SingleMedia,
        canonicalUrl: String,
        listId: String?,
        request: ResolveRequest,
        diag: StringBuilder
    ): ResolvedMediaResult {
        if (request.checkCollection && !listId.isNullOrBlank()) {
            val pl = resolvePlaylist(canonicalUrl, listId, request, diag)
            if (pl is ResolvedMediaResult.MediaCollection && pl.entries.size >= 2) {
                return ResolvedMediaResult.MediaCollection(
                    originalUrl = request.rawUrl,
                    canonicalUrl = pl.canonicalUrl,
                    title = pl.title,
                    authorOrSource = pl.authorOrSource,
                    platform = MediaPlatform.YOUTUBE,
                    kind = ResolvedMediaKind.PLAYLIST,
                    entries = pl.entries,
                    cookiesHeader = request.cookiesHeader
                )
            }
        }
        return single
    }

    private fun countDistinctVideoHeights(formats: List<ResolvedMediaFormat>): Int =
        formats.filter { !it.isAudioOnly && it.resolutionHeight > 0 }
            .map { it.resolutionHeight }
            .distinct()
            .size

    private fun mergeSingleMediaCandidates(
        primary: ResolvedMediaResult.SingleMedia?,
        secondary: ResolvedMediaResult.SingleMedia,
        canonicalWatchUrl: String
    ): ResolvedMediaResult.SingleMedia {
        if (primary == null) return secondary
        val mergedById = LinkedHashMap<String, ResolvedMediaFormat>()
        for (fmt in primary.formats) {
            mergedById[fmt.id] = fmt
        }
        for (fmt in secondary.formats) {
            val existing = mergedById[fmt.id]
            if (existing == null) {
                mergedById[fmt.id] = fmt
            } else {
                // Prefer format with direct deciphered googlevideo URL & known exactBytes
                val existingHasDirect = existing.streamUrl.startsWith("http", true) && existing.streamUrl != canonicalWatchUrl
                val newHasDirect = fmt.streamUrl.startsWith("http", true) && fmt.streamUrl != canonicalWatchUrl
                if ((!existingHasDirect && newHasDirect) || (existing.exactBytes <= 0L && fmt.exactBytes > 0L)) {
                    mergedById[fmt.id] = fmt
                }
            }
        }
        val sorted = mergedById.values.sortedWith(
            compareBy<ResolvedMediaFormat> { it.isAudioOnly }
                .thenByDescending { it.resolutionHeight }
                .thenBy { it.isAutoDubbed }
                .thenByDescending { it.bitrateKbps }
        )
        return primary.copy(
            title = primary.title.takeIf { it.isNotBlank() && !it.startsWith("فيديو يوتيوب") } ?: secondary.title,
            authorOrSource = primary.authorOrSource.takeIf { it.isNotBlank() && it != "YouTube" } ?: secondary.authorOrSource,
            durationSeconds = if (primary.durationSeconds > 0) primary.durationSeconds else secondary.durationSeconds,
            formats = sorted
        )
    }

    /**
     * Ensures that if an extraction path only returned a partial set of resolutions (e.g. only 360p),
     * the standard YouTube quality tiers (1080p, 720p, 480p, 360p, 240p, 144p, M4A, MP3) are always
     * available in the picker using yt-dlp adaptive format expressions so the user can always choose
     * any quality.
     */
    private fun ensureFullYouTubeQualityLadder(
        single: ResolvedMediaResult.SingleMedia,
        canonicalWatchUrl: String
    ): ResolvedMediaResult.SingleMedia {
        val currentFormats = single.formats.toMutableList()
        val existingHeights = currentFormats
            .filter { !it.isAudioOnly && it.resolutionHeight > 0 }
            .map { it.resolutionHeight }
            .toSet()

        if (existingHeights.size < 3) {
            val durationSec = single.durationSeconds.coerceAtLeast(180)
            val standardLadder = listOf(
                Triple(1080, 2600, "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]"),
                Triple(720, 1400, "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]"),
                Triple(480, 800, "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]"),
                Triple(360, 500, "best[height<=360][ext=mp4]/bestvideo[height<=360]+bestaudio/best[height<=360]"),
                Triple(240, 280, "bestvideo[height<=240]+bestaudio/best[height<=240]"),
                Triple(144, 160, "bestvideo[height<=144]+bestaudio/best[height<=144]")
            )
            for ((height, estKbps, expr) in standardLadder) {
                if (height in existingHeights) continue
                val estBytes = ((estKbps * 1000L / 8L) * durationSec).coerceAtLeast(1_500_000L)
                currentFormats += ResolvedMediaFormat(
                    id = "${height}p",
                    labelAr = qualityLabelAr(height),
                    labelEn = "${height}p",
                    subLabelAr = if (height == 360) "فيديو + صوت • تحميل فائق متعدد الأجزاء" else "دمج فيديو + صوت عالي الدقة (FFmpeg)",
                    containerExt = "mp4",
                    mimeType = "video/mp4",
                    resolutionHeight = height,
                    bitrateKbps = estKbps,
                    streamUrl = canonicalWatchUrl,
                    audioStreamUrl = null,
                    formatExpression = expr,
                    exactBytes = estBytes,
                    isApproximateBytes = true,
                    isAudioOnly = false,
                    isHls = false,
                    isDash = false,
                    needsMux = height != 360,
                    headers = single.headers,
                    badgeAr = badgeArForHeight(height),
                    badgeEn = badgeEnForHeight(height),
                    width = (height * 16) / 9,
                    fps = 30,
                    languageLabel = "الأصلي",
                    hasVideo = true,
                    hasAudio = true
                )
            }
        }

        val hasAudioM4a = currentFormats.any { it.isAudioOnly && it.containerExt.equals("m4a", true) }
        val hasAudioMp3 = currentFormats.any { it.isAudioOnly && it.containerExt.equals("mp3", true) }
        val estAudioBytes = ((128_000L / 8L) * single.durationSeconds.coerceAtLeast(180)).coerceAtLeast(800_000L)

        if (!hasAudioM4a) {
            currentFormats += ResolvedMediaFormat(
                id = "audio_m4a",
                labelAr = "صوت فقط • M4A عالي النقاء",
                labelEn = "M4A",
                subLabelAr = "صوت أصلي سريع بدون فيديو",
                containerExt = "m4a",
                mimeType = "audio/mp4",
                bitrateKbps = 128,
                streamUrl = canonicalWatchUrl,
                formatExpression = "bestaudio[ext=m4a]/bestaudio/best",
                exactBytes = estAudioBytes,
                isApproximateBytes = true,
                isAudioOnly = true,
                needsMux = true,
                headers = single.headers,
                badgeAr = "صوت أصلي",
                badgeEn = "Original Audio",
                hasVideo = false,
                hasAudio = true
            )
        }
        if (!hasAudioMp3) {
            currentFormats += ResolvedMediaFormat(
                id = "audio_mp3",
                labelAr = "صوت فقط • MP3",
                labelEn = "MP3",
                subLabelAr = "تحويل تلقائي متوافق مع كل المشغلات",
                containerExt = "mp3",
                mimeType = "audio/mpeg",
                bitrateKbps = 320,
                streamUrl = canonicalWatchUrl,
                formatExpression = "bestaudio/best",
                exactBytes = estAudioBytes,
                isApproximateBytes = true,
                isAudioOnly = true,
                needsMux = true,
                headers = single.headers,
                badgeAr = "للمحاضرات",
                badgeEn = "For Lectures",
                hasVideo = false,
                hasAudio = true
            )
        }

        val sorted = currentFormats.sortedWith(
            compareBy<ResolvedMediaFormat> { it.isAudioOnly }
                .thenByDescending { it.resolutionHeight }
                .thenBy { it.isAutoDubbed }
                .thenByDescending { it.bitrateKbps }
        )
        return single.copy(formats = sorted)
    }

    private suspend fun resolvePlaylist(
        canonicalUrl: String,
        listId: String,
        request: ResolveRequest,
        diag: StringBuilder
    ): ResolvedMediaResult {
        val playlistUrl = "https://www.youtube.com/playlist?list=$listId"

        // 1. Primary path: NewPipeExtractor (supports multi-page YouTube playlists cleanly in-process)
        NewPipeYouTubeExtractor.extractPlaylist(
            httpClient = httpClient,
            originalUrl = request.rawUrl,
            playlistUrl = playlistUrl,
            cookiesHeader = request.cookiesHeader,
            maxItems = 200
        ).onSuccess { collection ->
            if (collection.entries.isNotEmpty()) {
                return collection
            }
        }.onFailure { diag.appendLine("[newpipe-playlist] ${it.message}") }

        // 2. Secondary path: yt-dlp flat-playlist
        if (ytDlpGateway.isAvailable()) {
            val entriesRes = ytDlpGateway.extractCollection(playlistUrl, request.cookiesFile, maxItems = 200)
            entriesRes.onSuccess { entries ->
                if (entries.isNotEmpty()) {
                    return ResolvedMediaResult.MediaCollection(
                        originalUrl = request.rawUrl,
                        canonicalUrl = playlistUrl,
                        title = "قائمة تشغيل (${entries.size} عنصر)",
                        authorOrSource = "YouTube Playlist",
                        platform = MediaPlatform.YOUTUBE,
                        kind = ResolvedMediaKind.PLAYLIST,
                        entries = entries,
                        cookiesHeader = request.cookiesHeader
                    )
                }
            }.onFailure { diag.appendLine("[yt-dlp-playlist] ${it.message}") }
        }

        val resp = ResolverHttpUtils.fetchTextWithStatus(
            client = httpClient,
            url = playlistUrl,
            cookiesHeader = request.cookiesHeader,
            userAgent = ResolverHttpUtils.DESKTOP_UA
        ) ?: return ResolvedMediaResult.Failure(
            DownloadError.NetworkUnavailable("Failed to fetch YouTube playlist page $playlistUrl"),
            diag.toString()
        )

        if (resp.statusCode >= 400) {
            return ResolvedMediaResult.Failure(
                DownloadErrorMapper.fromHttpStatus(resp.statusCode, playlistUrl),
                diag.toString()
            )
        }

        val initialData = ResolverHttpUtils.extractJsonObjectFromHtml(resp.body, "var ytInitialData = ")
            ?: ResolverHttpUtils.extractJsonObjectFromHtml(resp.body, "ytInitialData = ")
            ?: return ResolvedMediaResult.Failure(
                DownloadError.ExtractionFailed("يوتيوب", "Missing ytInitialData in playlist page"),
                diag.toString()
            )

        return parsePlaylistInitialData(request.rawUrl, playlistUrl, listId, initialData, request.cookiesHeader)
    }

    private suspend fun resolveChannel(
        canonicalUrl: String,
        request: ResolveRequest,
        diag: StringBuilder
    ): ResolvedMediaResult {
        val channelUrl = normalizeChannelVideosUrl(canonicalUrl)

        // 1. Primary path: NewPipeExtractor channel extraction
        NewPipeYouTubeExtractor.extractChannel(
            httpClient = httpClient,
            originalUrl = request.rawUrl,
            channelUrl = channelUrl,
            cookiesHeader = request.cookiesHeader,
            maxItems = 100
        ).onSuccess { collection ->
            if (collection.entries.isNotEmpty()) {
                return collection
            }
        }.onFailure { diag.appendLine("[newpipe-channel] ${it.message}") }

        // 2. Secondary path: yt-dlp flat-playlist
        if (ytDlpGateway.isAvailable()) {
            val entriesRes = ytDlpGateway.extractCollection(channelUrl, request.cookiesFile, maxItems = 100)
            entriesRes.onSuccess { entries ->
                if (entries.isNotEmpty()) {
                    return ResolvedMediaResult.MediaCollection(
                        originalUrl = request.rawUrl,
                        canonicalUrl = channelUrl,
                        title = "قناة يوتيوب (${entries.size} فيديو)",
                        authorOrSource = "YouTube Channel",
                        platform = MediaPlatform.YOUTUBE,
                        kind = ResolvedMediaKind.CHANNEL,
                        entries = entries,
                        cookiesHeader = request.cookiesHeader
                    )
                }
            }.onFailure { diag.appendLine("[yt-dlp-channel] ${it.message}") }
        }

        val resp = ResolverHttpUtils.fetchTextWithStatus(
            client = httpClient,
            url = channelUrl,
            cookiesHeader = request.cookiesHeader,
            userAgent = ResolverHttpUtils.DESKTOP_UA
        ) ?: return ResolvedMediaResult.Failure(
            DownloadError.NetworkUnavailable("Failed to fetch YouTube channel page $channelUrl"),
            diag.toString()
        )

        if (resp.statusCode >= 400) {
            return ResolvedMediaResult.Failure(
                DownloadErrorMapper.fromHttpStatus(resp.statusCode, channelUrl),
                diag.toString()
            )
        }

        val initialData = ResolverHttpUtils.extractJsonObjectFromHtml(resp.body, "var ytInitialData = ")
            ?: ResolverHttpUtils.extractJsonObjectFromHtml(resp.body, "ytInitialData = ")
            ?: return ResolvedMediaResult.Failure(
                DownloadError.ExtractionFailed("يوتيوب", "Missing ytInitialData in channel page"),
                diag.toString()
            )

        return parseChannelInitialData(request.rawUrl, channelUrl, initialData, request.cookiesHeader)
    }

    fun parsePlaylistInitialData(
        originalUrl: String,
        canonicalUrl: String,
        listId: String,
        initialData: JSONObject,
        cookiesHeader: String? = null
    ): ResolvedMediaResult {
        val title = initialData.optJSONObject("metadata")
            ?.optJSONObject("playlistMetadataRenderer")
            ?.optString("title")
            ?.takeIf { it.isNotBlank() } ?: "قائمة تشغيل يوتيوب ($listId)"

        val entries = mutableListOf<ResolvedCollectionEntry>()
        collectVideoRenderers(initialData, entries, includePlaylistRenderer = true, includeChannelRenderers = false)
        if (entries.isEmpty()) {
            return ResolvedMediaResult.Failure(
                DownloadError.PrivateContent("يوتيوب", "Playlist $listId is empty or private"),
                "Empty playlistVideoRenderer list"
            )
        }
        return ResolvedMediaResult.MediaCollection(
            originalUrl = originalUrl,
            canonicalUrl = canonicalUrl,
            title = title,
            authorOrSource = "YouTube Playlist • ${entries.size}",
            platform = MediaPlatform.YOUTUBE,
            kind = ResolvedMediaKind.PLAYLIST,
            entries = entries,
            cookiesHeader = cookiesHeader
        )
    }

    fun parseChannelInitialData(
        originalUrl: String,
        canonicalUrl: String,
        initialData: JSONObject,
        cookiesHeader: String? = null
    ): ResolvedMediaResult {
        val title = initialData.optJSONObject("metadata")
            ?.optJSONObject("channelMetadataRenderer")
            ?.optString("title")
            ?.takeIf { it.isNotBlank() } ?: "قناة يوتيوب"

        val entries = mutableListOf<ResolvedCollectionEntry>()
        collectVideoRenderers(initialData, entries, includePlaylistRenderer = true, includeChannelRenderers = true)
        if (entries.isEmpty()) {
            return ResolvedMediaResult.Failure(
                DownloadError.ExtractionFailed("يوتيوب", "No videos found on channel page $canonicalUrl"),
                "Empty channel video renderers"
            )
        }
        return ResolvedMediaResult.MediaCollection(
            originalUrl = originalUrl,
            canonicalUrl = canonicalUrl,
            title = "$title (${entries.size} فيديو)",
            authorOrSource = title,
            platform = MediaPlatform.YOUTUBE,
            kind = ResolvedMediaKind.CHANNEL,
            entries = entries,
            cookiesHeader = cookiesHeader
        )
    }

    fun parsePlayerJsonResult(
        originalUrl: String,
        canonicalUrl: String,
        videoId: String,
        playerJson: JSONObject,
        cookiesHeader: String? = null,
        diag: StringBuilder = StringBuilder(),
        streamHeaders: Map<String, String> = emptyMap()
    ): ResolvedMediaResult {
        val effectiveHeaders = buildMap {
            putAll(streamHeaders)
            if (keys.none { it.equals("Accept", true) }) put("Accept", "*/*")
            if (keys.none { it.equals("Accept-Encoding", true) }) put("Accept-Encoding", "identity")
            if (!cookiesHeader.isNullOrBlank() && keys.none { it.equals("Cookie", true) }) {
                put("Cookie", cookiesHeader)
            }
        }
        val playability = playerJson.optJSONObject("playabilityStatus")
        val status = playability?.optString("status").orEmpty().uppercase(Locale.ROOT)
        val reason = playability?.optString("reason").orEmpty()
        if (status == "LOGIN_REQUIRED" || reason.contains("sign in", true)) {
            return ResolvedMediaResult.Failure(
                DownloadError.AuthenticationRequired("يوتيوب", reason.ifBlank { "LOGIN_REQUIRED" }),
                diag.toString()
            )
        }
        if (status == "ERROR" || status == "UNPLAYABLE") {
            val lowerReason = reason.lowercase(Locale.ROOT)
            val err = when {
                lowerReason.contains("private") || lowerReason.contains("unavailable") || lowerReason.contains("removed") ->
                    DownloadError.PrivateContent("يوتيوب", reason)
                lowerReason.contains("members") || lowerReason.contains("purchase") || lowerReason.contains("paid") ->
                    DownloadError.ProtectedContent(reason)
                else ->
                    DownloadError.ExtractionFailed("يوتيوب", reason.ifBlank { status })
            }
            return ResolvedMediaResult.Failure(err, diag.toString())
        }

        val streamingData = playerJson.optJSONObject("streamingData")
        if (streamingData == null) {
            return ResolvedMediaResult.Failure(
                DownloadError.ExtractionFailed("يوتيوب", "Missing streamingData for video $videoId"),
                diag.toString()
            )
        }

        val videoDetails = playerJson.optJSONObject("videoDetails")
        val title = videoDetails?.optString("title")?.takeIf { it.isNotBlank() } ?: "فيديو يوتيوب ($videoId)"
        val author = videoDetails?.optString("author")?.takeIf { it.isNotBlank() } ?: "YouTube"
        val durationSec = videoDetails?.optString("lengthSeconds")?.toIntOrNull()
            ?: videoDetails?.optInt("lengthSeconds", 0) ?: 0
        val thumbnails = videoDetails?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val thumbUrl = if (thumbnails != null && thumbnails.length() > 0) {
            thumbnails.optJSONObject(thumbnails.length() - 1)?.optString("url")
        } else {
            "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
        }

        val muxedFormats = streamingData.optJSONArray("formats") ?: JSONArray()
        val adaptiveFormats = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()

        data class InnertubeAudioCandidate(
            val json: JSONObject,
            val url: String,
            val bytes: Long,
            val bitrate: Int,
            val isMp4: Boolean,
            val langCode: String,
            val displayName: String,
            val isDefault: Boolean,
            val isDubbed: Boolean,
            val codec: String
        )

        val audioStreams = mutableListOf<InnertubeAudioCandidate>()
        for (i in 0 until adaptiveFormats.length()) {
            val f = adaptiveFormats.optJSONObject(i) ?: continue
            val mime = f.optString("mimeType")
            if (!mime.startsWith("audio/mp4") && !mime.startsWith("audio/webm")) continue
            val resolvedUrl = resolveDirectStreamUrl(f) ?: continue
            f.put("_resolvedUrl", resolvedUrl)
            val audioTrack = f.optJSONObject("audioTrack")
            val rawTrackId = audioTrack?.optString("id").orEmpty()
            val langCode = rawTrackId.substringBefore('.').trim().lowercase(Locale.ROOT)
            val displayName = audioTrack?.optString("displayName").orEmpty().trim()
            val isDefault = audioTrack?.optBoolean("audioIsDefault", false) ?: false
            val isAutoDubbed = f.optBoolean("isAutoDubbed", false) ||
                displayName.contains("dubbed", ignoreCase = true) ||
                displayName.contains("تلقائي", ignoreCase = true) ||
                rawTrackId.contains(".auto", ignoreCase = true)
            val codec = mime.substringAfter("codecs=\"").substringBefore("\"").ifBlank { mime.substringAfter('/') }
            audioStreams.add(
                InnertubeAudioCandidate(
                    json = f,
                    url = resolvedUrl,
                    bytes = f.optString("contentLength").toLongOrNull() ?: -1L,
                    bitrate = f.optInt("bitrate", 0),
                    isMp4 = mime.startsWith("audio/mp4"),
                    langCode = langCode,
                    displayName = displayName,
                    isDefault = isDefault,
                    isDubbed = isAutoDubbed,
                    codec = codec
                )
            )
        }

        val distinctAudioByLang = audioStreams
            .groupBy { "${it.langCode.ifBlank { "default" }}_${it.isDubbed}" }
            .values
            .mapNotNull { list ->
                list.maxByOrNull { (if (it.isMp4) 1_000_000 else 0) + it.bitrate }
            }
            .sortedWith(
                compareByDescending<InnertubeAudioCandidate> { it.isDefault }
                    .thenByDescending { !it.isDubbed }
                    .thenByDescending { it.langCode == "ar" }
                    .thenByDescending { it.isMp4 }
                    .thenByDescending { it.bitrate }
            )

        val primaryAudio = distinctAudioByLang.firstOrNull()
        val bestAudioUrl = primaryAudio?.url?.takeIf { it.isNotBlank() }
        val bestAudioBytes = primaryAudio?.bytes ?: -1L

        fun audioLanguageLabel(track: InnertubeAudioCandidate?): String {
            if (track == null) return "الأصلي"
            val base = track.displayName.takeIf { it.isNotBlank() }
                ?: when {
                    track.langCode.startsWith("ar") -> "العربية"
                    track.langCode.startsWith("en") -> "الإنجليزية"
                    track.langCode.isNotBlank() -> track.langCode.uppercase(Locale.ROOT)
                    else -> "الأصلي"
                }
            return if (track.isDubbed && !base.contains("مدبلج")) "$base (مدبلج)" else base
        }

        val optionsList = mutableListOf<ResolvedMediaFormat>()
        val heightsSeen = linkedSetOf<Int>()

        if (!bestAudioUrl.isNullOrBlank()) {
            val adaptiveVideoCandidates = buildList {
                for (i in 0 until adaptiveFormats.length()) {
                    val f = adaptiveFormats.optJSONObject(i) ?: continue
                    val mime = f.optString("mimeType")
                    if (!mime.startsWith("video/")) continue
                    val streamUrl = f.optString("_resolvedUrl").ifBlank { resolveDirectStreamUrl(f) ?: continue }
                    val height = computeEffectiveHeight(f)
                    if (height <= 0) continue
                    add(Triple(f, streamUrl, height))
                }
            }.sortedWith(
                compareByDescending<Triple<JSONObject, String, Int>> { it.third }
                    .thenByDescending { triple ->
                        val mime = triple.first.optString("mimeType").lowercase(Locale.ROOT)
                        when {
                            triple.third <= 1080 && mime.contains("avc") -> 4
                            mime.startsWith("video/mp4") && !mime.contains("av01") -> 3
                            mime.contains("vp9") || mime.contains("vp09") -> 2
                            mime.contains("av01") -> 1
                            else -> 0
                        }
                    }
                    .thenByDescending { it.first.optInt("fps", 0) }
                    .thenByDescending { it.first.optInt("bitrate", 0) }
            )

            for ((f, streamUrl, height) in adaptiveVideoCandidates) {
                if (!heightsSeen.add(height)) continue
                val mime = f.optString("mimeType")
                val vcodec = mime.substringAfter("codecs=\"").substringBefore("\"").ifBlank { mime.substringAfter('/') }
                val vSize = f.optString("contentLength").toLongOrNull() ?: -1L
                val combinedSize = when {
                    vSize > 0L && bestAudioBytes > 0L -> vSize + bestAudioBytes
                    vSize > 0L -> vSize
                    else -> -1L
                }
                val primaryLang = audioLanguageLabel(primaryAudio)
                optionsList += ResolvedMediaFormat(
                    id = "${height}p",
                    labelAr = qualityLabelAr(height),
                    labelEn = "${height}p",
                    subLabelAr = "دمج فيديو + صوت (FFmpeg)",
                    containerExt = "mp4",
                    mimeType = "video/mp4",
                    resolutionHeight = height,
                    bitrateKbps = f.optInt("bitrate", 0) / 1000,
                    streamUrl = streamUrl,
                    audioStreamUrl = bestAudioUrl,
                    formatExpression = "${f.optInt("itag", 0).takeIf { it > 0 } ?: "bestvideo[height<=$height]"}+${primaryAudio?.json?.optInt("itag", 0)?.takeIf { it > 0 } ?: "bestaudio"}",
                    exactBytes = combinedSize,
                    isApproximateBytes = combinedSize <= 0L,
                    isAudioOnly = false,
                    needsMux = true,
                    headers = effectiveHeaders,
                    badgeAr = badgeArForHeight(height),
                    badgeEn = badgeEnForHeight(height),
                    width = f.optInt("width", 0),
                    fps = f.optInt("fps", 0),
                    vcodec = vcodec,
                    acodec = primaryAudio?.codec.orEmpty(),
                    languageCode = primaryAudio?.langCode.orEmpty(),
                    languageLabel = primaryLang,
                    isAutoDubbed = primaryAudio?.isDubbed ?: false,
                    isOriginalAudio = primaryAudio?.isDefault ?: true,
                    hasVideo = true,
                    hasAudio = true
                )

                if (distinctAudioByLang.size > 1 && height >= 720) {
                    for (altTrack in distinctAudioByLang.drop(1)) {
                        val altCode = altTrack.langCode.ifBlank { "alt" }
                        val altLabel = audioLanguageLabel(altTrack)
                        val altBytes = if (vSize > 0L && altTrack.bytes > 0L) vSize + altTrack.bytes else vSize
                        optionsList += ResolvedMediaFormat(
                            id = "${height}p_${altCode}",
                            labelAr = "${qualityLabelAr(height)} • $altLabel",
                            labelEn = "${height}p ($altCode)",
                            subLabelAr = "دمج فيديو + صوت $altLabel (FFmpeg)",
                            containerExt = "mp4",
                            mimeType = "video/mp4",
                            resolutionHeight = height,
                            bitrateKbps = f.optInt("bitrate", 0) / 1000,
                            streamUrl = streamUrl,
                            audioStreamUrl = altTrack.url,
                            formatExpression = "${f.optInt("itag", 0).takeIf { it > 0 } ?: "bestvideo[height<=$height]"}+${altTrack.json.optInt("itag", 0).takeIf { it > 0 } ?: "bestaudio"}",
                            exactBytes = altBytes,
                            isApproximateBytes = altBytes <= 0L,
                            isAudioOnly = false,
                            needsMux = true,
                            headers = effectiveHeaders,
                            badgeAr = if (altCode.startsWith("ar")) "مدبلج عربي" else altCode.uppercase(Locale.ROOT),
                            badgeEn = altCode.uppercase(Locale.ROOT),
                            width = f.optInt("width", 0),
                            fps = f.optInt("fps", 0),
                            vcodec = vcodec,
                            acodec = altTrack.codec,
                            languageCode = altCode,
                            languageLabel = altLabel,
                            isAutoDubbed = altTrack.isDubbed,
                            isOriginalAudio = altTrack.isDefault,
                            hasVideo = true,
                            hasAudio = true
                        )
                    }
                }
            }
        }

        for (i in 0 until muxedFormats.length()) {
            val f = muxedFormats.optJSONObject(i) ?: continue
            val mime = f.optString("mimeType")
            if (!mime.startsWith("video/")) continue
            val streamUrl = resolveDirectStreamUrl(f) ?: continue
            val height = computeEffectiveHeight(f)
            if (height <= 0) continue
            val muxFps = f.optInt("fps", 0)
            val existingAdaptive = optionsList.firstOrNull { it.id == "${height}p" }
            if (existingAdaptive != null && existingAdaptive.fps >= 48 && muxFps < 48) {
                continue
            }
            val size = f.optString("contentLength").toLongOrNull() ?: -1L
            optionsList.removeAll { it.id == "${height}p" }
            optionsList += ResolvedMediaFormat(
                id = "${height}p",
                labelAr = qualityLabelAr(height),
                labelEn = "${height}p",
                subLabelAr = "فيديو + صوت • تحميل فائق متعدد الأجزاء",
                containerExt = "mp4",
                mimeType = "video/mp4",
                resolutionHeight = height,
                bitrateKbps = f.optInt("bitrate", 0) / 1000,
                streamUrl = streamUrl,
                audioStreamUrl = null,
                formatExpression = f.optInt("itag", 0).takeIf { it > 0 }?.toString() ?: "best[height<=$height]",
                exactBytes = size,
                isApproximateBytes = size <= 0L,
                isAudioOnly = false,
                needsMux = false,
                headers = effectiveHeaders,
                badgeAr = badgeArForHeight(height),
                badgeEn = badgeEnForHeight(height),
                width = f.optInt("width", 0),
                fps = muxFps,
                languageLabel = "الأصلي",
                hasVideo = true,
                hasAudio = true
            )
        }

        val hlsManifest = streamingData.optString("hlsManifestUrl").takeIf { it.startsWith("http") }
        if (!hlsManifest.isNullOrBlank() && countDistinctVideoHeights(optionsList) < 3) {
            val hlsVariants = fetchAndParseHlsMasterVariants(hlsManifest, effectiveHeaders, durationSec)
            val existingHeights = optionsList.filter { !it.isAudioOnly }.map { it.resolutionHeight }.toMutableSet()
            for (variant in hlsVariants) {
                if (variant.resolutionHeight <= 0 || existingHeights.add(variant.resolutionHeight)) {
                    optionsList += variant
                }
            }
        }

        val sortedFormats = optionsList.sortedWith(
            compareByDescending<ResolvedMediaFormat> { it.resolutionHeight }
                .thenBy { it.isAutoDubbed }
        ).toMutableList()

        if (sortedFormats.isEmpty() && !hlsManifest.isNullOrBlank()) {
            sortedFormats += ResolvedMediaFormat(
                id = "best",
                labelAr = "بث مباشر متكيف (HLS)",
                labelEn = "HLS Adaptive",
                subLabelAr = "بث مجزأ + دمج تلقائي",
                containerExt = "mp4",
                mimeType = "video/mp4",
                resolutionHeight = 0,
                streamUrl = hlsManifest,
                isHls = true,
                needsMux = true,
                headers = effectiveHeaders
            )
        }

        if (!bestAudioUrl.isNullOrBlank()) {
            sortedFormats += ResolvedMediaFormat(
                id = "audio_m4a",
                labelAr = "صوت فقط • M4A عالي النقاء",
                labelEn = "M4A",
                subLabelAr = "صوت أصلي سريع بدون فيديو",
                containerExt = "m4a",
                mimeType = "audio/mp4",
                bitrateKbps = (primaryAudio?.bitrate ?: 128000) / 1000,
                streamUrl = bestAudioUrl,
                formatExpression = "bestaudio/best",
                exactBytes = bestAudioBytes,
                isAudioOnly = true,
                needsMux = false,
                headers = effectiveHeaders,
                badgeAr = "صوت أصلي",
                badgeEn = "Original Audio",
                acodec = primaryAudio?.codec.orEmpty(),
                languageCode = primaryAudio?.langCode.orEmpty(),
                languageLabel = audioLanguageLabel(primaryAudio),
                hasVideo = false,
                hasAudio = true
            )
            distinctAudioByLang.drop(1).forEach { altAudio ->
                val altLabel = audioLanguageLabel(altAudio)
                val altCode = altAudio.langCode.ifBlank { "alt" }
                sortedFormats += ResolvedMediaFormat(
                    id = "audio_m4a_$altCode",
                    labelAr = "صوت ($altLabel) • M4A",
                    labelEn = "M4A ($altCode)",
                    subLabelAr = "مسار صوتي بلغة $altLabel",
                    containerExt = "m4a",
                    mimeType = "audio/mp4",
                    bitrateKbps = altAudio.bitrate / 1000,
                    streamUrl = altAudio.url,
                    formatExpression = altAudio.json.optInt("itag", 0).takeIf { it > 0 }?.toString() ?: "bestaudio/best",
                    exactBytes = altAudio.bytes,
                    isAudioOnly = true,
                    needsMux = false,
                    headers = effectiveHeaders,
                    badgeAr = altLabel,
                    badgeEn = altCode.uppercase(Locale.ROOT),
                    acodec = altAudio.codec,
                    languageCode = altCode,
                    languageLabel = altLabel,
                    isAutoDubbed = altAudio.isDubbed,
                    isOriginalAudio = altAudio.isDefault,
                    hasVideo = false,
                    hasAudio = true
                )
            }
            sortedFormats += ResolvedMediaFormat(
                id = "audio_mp3",
                labelAr = "صوت فقط • MP3",
                labelEn = "MP3",
                subLabelAr = "تحويل تلقائي متوافق مع كل المشغلات",
                containerExt = "mp3",
                mimeType = "audio/mpeg",
                bitrateKbps = 320,
                streamUrl = bestAudioUrl,
                formatExpression = "bestaudio/best",
                exactBytes = bestAudioBytes,
                isApproximateBytes = true,
                isAudioOnly = true,
                needsMux = true,
                headers = effectiveHeaders,
                badgeAr = "للمحاضرات",
                badgeEn = "For Lectures",
                languageCode = primaryAudio?.langCode.orEmpty(),
                languageLabel = audioLanguageLabel(primaryAudio),
                hasVideo = false,
                hasAudio = true
            )
        }

        if (sortedFormats.isEmpty()) {
            return ResolvedMediaResult.Failure(
                DownloadError.ExtractionFailed(
                    "يوتيوب",
                    "streamingData contained no decipherable direct URLs (cipher requires JS yt-dlp engine)"
                ),
                diag.toString()
            )
        }

        return ResolvedMediaResult.SingleMedia(
            originalUrl = originalUrl,
            canonicalUrl = canonicalUrl,
            title = title,
            authorOrSource = author,
            sourceDomain = "youtube.com",
            platform = MediaPlatform.YOUTUBE,
            kind = if (sortedFormats.any { it.isHls }) ResolvedMediaKind.HLS_STREAM else ResolvedMediaKind.SINGLE_VIDEO,
            thumbnailUrl = thumbUrl,
            durationSeconds = durationSec,
            formats = sortedFormats,
            headers = effectiveHeaders,
            cookiesHeader = cookiesHeader
        )
    }

    private fun fetchAndParseHlsMasterVariants(
        hlsMasterUrl: String,
        headers: Map<String, String>,
        durationSec: Int
    ): List<ResolvedMediaFormat> = runCatching {
        val req = Request.Builder()
            .url(hlsMasterUrl)
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .build()
        val body = httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching emptyList()
            resp.body?.string().orEmpty()
        }
        if (!body.contains("#EXT-X-STREAM-INF")) return@runCatching emptyList()

        val variants = mutableListOf<ResolvedMediaFormat>()
        val seenHeights = HashSet<Int>()
        val lines = body.lines().map { it.trim() }.filter { it.isNotBlank() }
        var pendingInfo: String? = null

        for (line in lines) {
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                pendingInfo = line
            } else if (!line.startsWith("#") && pendingInfo != null) {
                val info = pendingInfo
                pendingInfo = null
                val resMatch = Regex("""RESOLUTION=(\d+)x(\d+)""").find(info)
                val bwMatch = Regex("""BANDWIDTH=(\d+)""").find(info)
                val fpsMatch = Regex("""FRAME-RATE=([\d.]+)""").find(info)
                val w = resMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                val h = resMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: 0
                val effH = if (w > 0 && h > 0) minOf(w, h) else h
                if (effH <= 0 || !seenHeights.add(effH)) continue

                val bwKbps = ((bwMatch?.groupValues?.getOrNull(1)?.toLongOrNull() ?: 0L) / 1000L).toInt()
                val fps = fpsMatch?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.toInt() ?: 30
                val resolvedUrl = if (line.startsWith("http", true)) {
                    line
                } else {
                    runCatching { URI(hlsMasterUrl).resolve(line).toString() }.getOrDefault(line)
                }
                val estBytes = if (bwKbps > 0 && durationSec > 0) {
                    ((bwKbps * 1000L / 8L) * durationSec)
                } else -1L

                variants += ResolvedMediaFormat(
                    id = "${effH}p",
                    labelAr = qualityLabelAr(effH),
                    labelEn = "${effH}p",
                    subLabelAr = "بث مجزأ سريع + دمج تلقائي (FFmpeg)",
                    containerExt = "mp4",
                    mimeType = "video/mp4",
                    resolutionHeight = effH,
                    bitrateKbps = bwKbps,
                    streamUrl = resolvedUrl,
                    formatExpression = "bestvideo[height<=$effH]+bestaudio/best[height<=$effH]",
                    exactBytes = estBytes,
                    isApproximateBytes = true,
                    isAudioOnly = false,
                    isHls = true,
                    needsMux = true,
                    headers = headers,
                    badgeAr = badgeArForHeight(effH),
                    badgeEn = badgeEnForHeight(effH),
                    width = w,
                    fps = fps,
                    languageLabel = "الأصلي",
                    hasVideo = true,
                    hasAudio = true
                )
            }
        }
        variants.sortedByDescending { it.resolutionHeight }
    }.getOrDefault(emptyList())

    private data class InnertubeClientSpec(
        val name: String,
        val payload: String,
        val requestHeaders: Map<String, String>,
        val streamHeaders: Map<String, String>
    )

    private data class InnertubePlayerResult(
        val playerJson: JSONObject,
        val streamHeaders: Map<String, String>
    )

    private fun hasRichAdaptiveStreamingData(obj: JSONObject): Boolean {
        val sd = obj.optJSONObject("streamingData") ?: return false
        if (sd.optString("hlsManifestUrl").startsWith("http")) return true
        val adaptive = sd.optJSONArray("adaptiveFormats") ?: return false
        var directVideoCount = 0
        var directAudioCount = 0
        for (i in 0 until adaptive.length()) {
            val f = adaptive.optJSONObject(i) ?: continue
            if (resolveDirectStreamUrl(f) == null) continue
            val mime = f.optString("mimeType")
            if (mime.startsWith("video/")) directVideoCount++
            else if (mime.startsWith("audio/")) directAudioCount++
        }
        return directVideoCount >= 2 && directAudioCount >= 1
    }

    private fun hasPlayableDirectStreamingData(obj: JSONObject): Boolean {
        if (hasRichAdaptiveStreamingData(obj)) return true
        val sd = obj.optJSONObject("streamingData") ?: return false
        val fmts = sd.optJSONArray("formats")
        if (fmts != null) {
            for (i in 0 until fmts.length()) {
                val f = fmts.optJSONObject(i) ?: continue
                if (resolveDirectStreamUrl(f) != null) return true
            }
        }
        val adaptive = sd.optJSONArray("adaptiveFormats")
        if (adaptive != null) {
            for (i in 0 until adaptive.length()) {
                val f = adaptive.optJSONObject(i) ?: continue
                if (resolveDirectStreamUrl(f) != null) return true
            }
        }
        return false
    }

    private fun fetchVisitorData(webUa: String, cookiesHeader: String?): String? = runCatching {
        val payload = """{"context":{"client":{"clientName":"WEB","clientVersion":"2.20250215.01.00","hl":"ar","gl":"EG"}}}"""
        val req = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
            .post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .header("User-Agent", webUa)
            .header("Content-Type", "application/json")
            .apply { if (!cookiesHeader.isNullOrBlank()) header("Cookie", cookiesHeader) }
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            val body = resp.body?.string().orEmpty()
            JSONObject(body).optJSONObject("responseContext")?.optString("visitorData")?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    private fun fetchInnertubeOrHtmlPlayer(
        canonicalUrl: String,
        videoId: String,
        cookiesHeader: String?,
        diag: StringBuilder
    ): InnertubePlayerResult? {
        val androidVrUa = ResolverHttpUtils.ANDROID_VR_YT_UA
        val androidUa = ResolverHttpUtils.ANDROID_YT_UA
        val androidTestSuiteUa = ResolverHttpUtils.ANDROID_TESTSUITE_YT_UA
        val iosUa = ResolverHttpUtils.IOS_YT_UA
        val tvUa = ResolverHttpUtils.TVHTML5_YT_UA
        val webUa = ResolverHttpUtils.PIXEL8_ANDROID14_CHROME128_UA

        val visitorData = fetchVisitorData(webUa, cookiesHeader)
        val visitorField = if (!visitorData.isNullOrBlank()) ""","visitorData":"$visitorData"""" else ""

        val clients = listOf(
            InnertubeClientSpec(
                name = "IOS",
                payload = """{"context":{"client":{"clientName":"IOS","clientVersion":"20.10.4","deviceMake":"Apple","deviceModel":"iPhone16,2","osName":"iPhone","osVersion":"18.3.2.22D82","userAgent":"$iosUa","hl":"ar","gl":"EG"$visitorField}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                requestHeaders = buildMap {
                    put("User-Agent", iosUa)
                    put("X-YouTube-Client-Name", "5")
                    put("X-YouTube-Client-Version", "20.10.4")
                    put("Content-Type", "application/json")
                    if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
                },
                streamHeaders = mapOf(
                    "User-Agent" to iosUa,
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
            ),
            InnertubeClientSpec(
                name = "ANDROID_VR",
                payload = """{"context":{"client":{"clientName":"ANDROID_VR","clientVersion":"1.62.27","deviceMake":"Oculus","deviceModel":"Quest 3","androidSdkVersion":32,"osName":"Android","osVersion":"12L","userAgent":"$androidVrUa","hl":"ar","gl":"EG"$visitorField}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                requestHeaders = buildMap {
                    put("User-Agent", androidVrUa)
                    put("X-YouTube-Client-Name", "28")
                    put("X-YouTube-Client-Version", "1.62.27")
                    put("Content-Type", "application/json")
                    if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
                },
                streamHeaders = mapOf(
                    "User-Agent" to androidVrUa,
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
            ),
            InnertubeClientSpec(
                name = "ANDROID_TESTSUITE",
                payload = """{"context":{"client":{"clientName":"ANDROID_TESTSUITE","clientVersion":"1.9","androidSdkVersion":31,"osName":"Android","osVersion":"12","userAgent":"$androidTestSuiteUa","hl":"ar","gl":"EG"$visitorField}},"videoId":"$videoId","params":"2AMB","contentCheckOk":true,"racyCheckOk":true}""",
                requestHeaders = buildMap {
                    put("User-Agent", androidTestSuiteUa)
                    put("X-YouTube-Client-Name", "30")
                    put("X-YouTube-Client-Version", "1.9")
                    put("Content-Type", "application/json")
                    if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
                },
                streamHeaders = mapOf(
                    "User-Agent" to androidTestSuiteUa,
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
            ),
            InnertubeClientSpec(
                name = "ANDROID",
                payload = """{"context":{"client":{"clientName":"ANDROID","clientVersion":"20.10.38","androidSdkVersion":34,"osName":"Android","osVersion":"14","userAgent":"$androidUa","hl":"ar","gl":"EG"$visitorField}},"videoId":"$videoId","params":"CgIQBg==","contentCheckOk":true,"racyCheckOk":true}""",
                requestHeaders = buildMap {
                    put("User-Agent", androidUa)
                    put("X-YouTube-Client-Name", "3")
                    put("X-YouTube-Client-Version", "20.10.38")
                    put("Content-Type", "application/json")
                    if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
                },
                streamHeaders = mapOf(
                    "User-Agent" to androidUa,
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
            ),
            InnertubeClientSpec(
                name = "TVHTML5_EMBEDDED",
                payload = """{"context":{"client":{"clientName":"TVHTML5_SIMPLY_EMBEDDED_PLAYER","clientVersion":"2.0","hl":"ar","gl":"EG"$visitorField},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                requestHeaders = buildMap {
                    put("User-Agent", tvUa)
                    put("X-YouTube-Client-Name", "85")
                    put("X-YouTube-Client-Version", "2.0")
                    put("Referer", "https://www.youtube.com/embed/$videoId")
                    put("Origin", "https://www.youtube.com")
                    put("Content-Type", "application/json")
                    if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
                },
                streamHeaders = mapOf(
                    "User-Agent" to tvUa,
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
            ),
            InnertubeClientSpec(
                name = "WEB_EMBEDDED",
                payload = """{"context":{"client":{"clientName":"WEB_EMBEDDED_PLAYER","clientVersion":"1.20250215.01.00","hl":"ar","gl":"EG"$visitorField},"thirdParty":{"embedUrl":"https://www.youtube.com/"}},"videoId":"$videoId","contentCheckOk":true,"racyCheckOk":true}""",
                requestHeaders = buildMap {
                    put("User-Agent", webUa)
                    put("X-YouTube-Client-Name", "56")
                    put("X-YouTube-Client-Version", "1.20250215.01.00")
                    put("Referer", "https://www.youtube.com/embed/$videoId")
                    put("Origin", "https://www.youtube.com")
                    put("Content-Type", "application/json")
                    if (!visitorData.isNullOrBlank()) put("X-Goog-Visitor-Id", visitorData)
                },
                streamHeaders = mapOf(
                    "User-Agent" to webUa,
                    "Referer" to "https://www.youtube.com/",
                    "Origin" to "https://www.youtube.com",
                    "Accept" to "*/*",
                    "Accept-Encoding" to "identity"
                )
            )
        )

        var fallbackStatusObj: InnertubePlayerResult? = null
        var bestPartialPlayableObj: InnertubePlayerResult? = null

        for (clientSpec in clients) {
            val req = Request.Builder()
                .url("https://www.youtube.com/youtubei/v1/player?prettyPrint=false")
                .post(clientSpec.payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .apply {
                    clientSpec.requestHeaders.forEach { (k, v) -> header(k, v) }
                    if (!cookiesHeader.isNullOrBlank()) header("Cookie", cookiesHeader)
                }
                .build()
            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) {
                            val obj = JSONObject(body)
                            if (hasRichAdaptiveStreamingData(obj)) {
                                return InnertubePlayerResult(obj, clientSpec.streamHeaders)
                            }
                            if (bestPartialPlayableObj == null && hasPlayableDirectStreamingData(obj)) {
                                bestPartialPlayableObj = InnertubePlayerResult(obj, clientSpec.streamHeaders)
                            }
                            if (fallbackStatusObj == null &&
                                obj.optJSONObject("playabilityStatus")?.optString("status") in listOf("LOGIN_REQUIRED", "ERROR", "UNPLAYABLE")
                            ) {
                                fallbackStatusObj = InnertubePlayerResult(obj, clientSpec.streamHeaders)
                            }
                        }
                    } else {
                        diag.appendLine("[innertube-${clientSpec.name}] HTTP ${resp.code}")
                    }
                }
            } catch (t: Throwable) {
                diag.appendLine("[innertube-${clientSpec.name}] ${t.javaClass.simpleName}: ${t.message}")
            }
        }

        if (bestPartialPlayableObj != null) {
            return bestPartialPlayableObj
        }

        val htmlStreamHeaders = mapOf(
            "User-Agent" to webUa,
            "Referer" to "https://www.youtube.com/",
            "Origin" to "https://www.youtube.com",
            "Accept" to "*/*",
            "Accept-Encoding" to "identity"
        )
        for (pageUrl in listOf(canonicalUrl, "https://www.youtube.com/embed/$videoId")) {
            val htmlResp = ResolverHttpUtils.fetchTextWithStatus(
                client = httpClient,
                url = pageUrl,
                cookiesHeader = cookiesHeader,
                userAgent = webUa,
                extraHeaders = mapOf("Referer" to "https://www.youtube.com/")
            )
            if (htmlResp != null) {
                if (htmlResp.statusCode >= 400) {
                    diag.appendLine("[yt-html] HTTP ${htmlResp.statusCode}")
                } else {
                    val player = ResolverHttpUtils.extractJsonObjectFromHtml(htmlResp.body, "var ytInitialPlayerResponse = ")
                        ?: ResolverHttpUtils.extractJsonObjectFromHtml(htmlResp.body, "ytInitialPlayerResponse = ")
                    if (player != null && hasPlayableDirectStreamingData(player)) {
                        return InnertubePlayerResult(player, htmlStreamHeaders)
                    } else if (player != null && fallbackStatusObj == null) {
                        fallbackStatusObj = InnertubePlayerResult(player, htmlStreamHeaders)
                    }
                }
            }
        }
        return fallbackStatusObj
    }

    private fun resolveDirectStreamUrl(formatObj: JSONObject): String? {
        val direct = formatObj.optString("url")
        if (direct.isNotBlank()) return direct
        val cipher = formatObj.optString("signatureCipher").ifBlank { formatObj.optString("cipher") }
        if (cipher.isNotBlank()) {
            val params = cipher.split("&").mapNotNull { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    runCatching {
                        URLDecoder.decode(part.substring(0, idx), "UTF-8") to
                            URLDecoder.decode(part.substring(idx + 1), "UTF-8")
                    }.getOrNull()
                } else null
            }.toMap()
            val baseUrl = params["url"]
            if (!baseUrl.isNullOrBlank() && params["s"].isNullOrBlank()) {
                return baseUrl
            }
        }
        return null
    }

    private fun collectVideoRenderers(
        node: Any?,
        out: MutableList<ResolvedCollectionEntry>,
        includePlaylistRenderer: Boolean,
        includeChannelRenderers: Boolean
    ) {
        when (node) {
            is JSONObject -> {
                if (includePlaylistRenderer) {
                    node.optJSONObject("playlistVideoRenderer")?.let { r ->
                        addRendererEntry(r, out)
                    }
                }
                if (includeChannelRenderers) {
                    node.optJSONObject("videoRenderer")?.let { r -> addRendererEntry(r, out) }
                    node.optJSONObject("gridVideoRenderer")?.let { r -> addRendererEntry(r, out) }
                    node.optJSONObject("reelItemRenderer")?.let { r ->
                        val vId = r.optString("videoId")
                        if (vId.isNotBlank() && out.none { it.itemId == vId }) {
                            val title = r.optJSONObject("headline")?.optString("simpleText")
                                ?: "Short ${out.size + 1}"
                            out += ResolvedCollectionEntry(
                                index = out.size + 1,
                                itemId = vId,
                                title = title,
                                url = "https://www.youtube.com/shorts/$vId",
                                thumbnailUrl = "https://i.ytimg.com/vi/$vId/hqdefault.jpg"
                            )
                        }
                    }
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectVideoRenderers(node.opt(keys.next()), out, includePlaylistRenderer, includeChannelRenderers)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectVideoRenderers(node.opt(i), out, includePlaylistRenderer, includeChannelRenderers)
                }
            }
        }
    }

    private fun addRendererEntry(r: JSONObject, out: MutableList<ResolvedCollectionEntry>) {
        val vId = r.optString("videoId")
        if (vId.isBlank() || out.any { it.itemId == vId }) return
        val runs = r.optJSONObject("title")?.optJSONArray("runs")
        val vTitle = runs?.optJSONObject(0)?.optString("text")
            ?: r.optJSONObject("title")?.optString("simpleText")
            ?: "Video ${out.size + 1}"
        val lenSec = r.optString("lengthSeconds").toIntOrNull() ?: 0
        val thumb = r.optJSONObject("thumbnail")?.optJSONArray("thumbnails")?.let { arr ->
            if (arr.length() > 0) arr.optJSONObject(arr.length() - 1)?.optString("url") else null
        } ?: "https://i.ytimg.com/vi/$vId/hqdefault.jpg"
        out += ResolvedCollectionEntry(
            index = out.size + 1,
            itemId = vId,
            title = vTitle,
            url = "https://www.youtube.com/watch?v=$vId",
            durationSeconds = lenSec,
            thumbnailUrl = thumb
        )
    }

    fun extractVideoId(url: String): String? {
        return runCatching {
            val uri = URI(url)
            val host = (uri.host ?: "").lowercase(Locale.ROOT)
            val path = uri.path.orEmpty()
            when {
                host == "youtu.be" -> path.trim('/').substringBefore('/').takeIf { it.isNotBlank() }
                path.startsWith("/shorts/") -> path.removePrefix("/shorts/").substringBefore('/').takeIf { it.isNotBlank() }
                path.startsWith("/embed/") -> path.removePrefix("/embed/").substringBefore('/').takeIf { it.isNotBlank() }
                path.startsWith("/live/") -> path.removePrefix("/live/").substringBefore('/').takeIf { it.isNotBlank() }
                else -> ResolverHttpUtils.extractQueryParam(url, "v")
            }
        }.getOrNull()
    }

    fun isChannelUrl(url: String): Boolean {
        val path = runCatching { URI(url).path.orEmpty().lowercase(Locale.ROOT) }.getOrDefault("")
        return path.startsWith("/@") ||
            path.startsWith("/channel/") ||
            path.startsWith("/c/") ||
            path.startsWith("/user/")
    }

    private fun normalizeChannelVideosUrl(url: String): String {
        val clean = url.substringBefore('?').trimEnd('/')
        return if (clean.endsWith("/videos") || clean.endsWith("/shorts") || clean.endsWith("/streams")) {
            clean
        } else {
            "$clean/videos"
        }
    }

    private fun computeEffectiveHeight(f: JSONObject): Int {
        val w = f.optInt("width", 0)
        val h = f.optInt("height", 0)
        if (w > 0 && h > 0) return minOf(w, h)
        if (h > 0) return h
        val qLabel = f.optString("qualityLabel")
        val parsed = Regex("""(\d{3,4})p""").find(qLabel)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        return if (parsed > 0) parsed else 0
    }

    private fun qualityLabelAr(h: Int): String = when (h) {
        2160 -> "2160p • 4K فائقة الدقة"
        1440 -> "1440p • 2K QHD"
        1080 -> "1080p • Full HD"
        720 -> "720p • HD"
        540 -> "540p • متوسطة"
        480 -> "480p • متوسطة"
        360 -> "360p • اقتصادية"
        240 -> "240p • منخفضة"
        144 -> "144p • أقل بيانات"
        else -> if (h > 0) "${h}p" else "الجودة المتاحة"
    }

    private fun badgeArForHeight(h: Int): String? = when {
        h >= 2160 -> "الأوضح"
        h == 1440 -> "2K فائق"
        h == 1080 -> "Full HD"
        h == 720 -> "HD"
        h <= 144 -> "أقل استهلاكاً للبيانات"
        else -> null
    }

    private fun badgeEnForHeight(h: Int): String? = when {
        h >= 2160 -> "Highest"
        h == 1440 -> "2K QHD"
        h == 1080 -> "Full HD"
        h == 720 -> "HD"
        h <= 144 -> "Data Saver"
        else -> null
    }
}
