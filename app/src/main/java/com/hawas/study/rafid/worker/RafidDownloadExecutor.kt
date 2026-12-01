package com.hawas.study.rafid.worker

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.download.core.downloader.ChunkMetadataStore
import com.example.download.core.downloader.DownloadJobSpec
import com.example.download.core.downloader.SegmentChunk
import com.example.download.core.downloader.SegmentedDownloadEngine
import com.example.download.core.media.MediaMergeEngine
import com.example.download.core.model.DiagnosticRedactor
import com.example.download.core.model.DownloadEngineException
import com.example.download.core.model.DownloadError
import com.example.download.core.model.DownloadErrorMapper
import com.example.download.core.model.EngineDownloadState
import com.example.download.core.resolver.AndroidWebViewSniffGateway
import com.example.download.core.resolver.AndroidYtDlpGateway
import com.example.download.core.resolver.ResolverHttpUtils
import com.example.download.service.DownloadForegroundService
import com.example.download.service.DownloadNotificationManager
import com.hawas.study.rafid.data.RafidDao
import com.hawas.study.rafid.data.RafidDatabase
import com.hawas.study.rafid.data.RafidPreferencesRepository
import com.hawas.study.rafid.engine.AdAndTrackerShield
import com.hawas.study.rafid.engine.RafidMediaStoreSaver
import com.hawas.study.rafid.engine.UniversalLinkResolver
import com.hawas.study.rafid.engine.UniversalMediaExtractor
import com.hawas.study.rafid.models.RafidDownloadStatus
import com.hawas.study.rafid.models.RafidMediaCategory
import com.hawas.study.rafid.models.RafidPlatform
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Protocol
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class RafidExecutionOutcome {
    SUCCESS,
    RETRY,
    FAILURE
}

/**
 * Direct coroutine download executor used both immediately by [DownloadForegroundService]
 * (via [DownloadQueueManager.processQueueInService]) and by [RafidDownloadWorker] as WorkManager
 * background fallback/constraint handler.
 *
 * Uses [DownloadQueueManager.tryClaimExecution] so each downloadId runs in at most one executor
 * at any instant, eliminating duplicate work while never letting tasks stall in QUEUED.
 */
object RafidDownloadExecutor {

    private val sharedHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 24
                }
            )
            .connectionPool(ConnectionPool(24, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_1_1))
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    suspend fun execute(
        context: Context,
        downloadId: String,
        isWorkerStopped: () -> Boolean = { false }
    ): RafidExecutionOutcome = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (!DownloadQueueManager.tryClaimExecution(downloadId)) {
            return@withContext RafidExecutionOutcome.SUCCESS
        }

        val dao = RafidDatabase.getInstance(appContext).rafidDao()
        val prefs = RafidPreferencesRepository(appContext).getSnapshot()
        val record = dao.getDownloadById(downloadId)
        if (record == null) {
            DownloadQueueManager.releaseExecution(downloadId)
            return@withContext RafidExecutionOutcome.FAILURE
        }

        if (record.status == RafidDownloadStatus.PAUSED.name ||
            record.status == RafidDownloadStatus.CANCELLED.name ||
            record.status == RafidDownloadStatus.COMPLETED.name ||
            prefs.isQueuePaused
        ) {
            DownloadQueueManager.releaseExecution(downloadId)
            return@withContext RafidExecutionOutcome.SUCCESS
        }

        if (prefs.wifiOnly && !isOnUnmeteredNetwork(appContext)) {
            dao.updateDownloadStatus(downloadId, RafidDownloadStatus.QUEUED.name, null)
            dao.updateEngineState(downloadId, "QUEUED")
            DownloadQueueManager.releaseExecution(downloadId)
            return@withContext RafidExecutionOutcome.RETRY
        }

        val tempDir = File(appContext.cacheDir, "rafid_tmp/$downloadId").apply { mkdirs() }
        val primaryTemp = File(tempDir, "primary.${record.containerExt.ifBlank { "mp4" }}")
        val progressScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        var currentStage = "RESOLVING"

        try {
            DownloadForegroundService.startQueue(appContext, downloadId)

            val ytDlpGateway = AndroidYtDlpGateway(appContext)
            val extractor = UniversalMediaExtractor(
                httpClient = sharedHttpClient,
                ytDlpGateway = ytDlpGateway,
                webViewSniffGateway = AndroidWebViewSniffGateway(appContext)
            )

            var resolvedStreamUrl = record.videoStreamUrl
            var resolvedAudioUrl = record.audioStreamUrl
            var activeCookies = record.cookiesHeader
            var activeHeaders = buildEffectiveHeaders(
                streamUrl = resolvedStreamUrl,
                headersJson = record.headersJson,
                userAgent = record.userAgent,
                fallbackReferer = record.resolvedUrl,
                cookiesHeader = activeCookies
            )

            val isImageOrDoc = record.categoryName == RafidMediaCategory.IMAGE.name ||
                record.categoryName == RafidMediaCategory.DOCUMENT.name

            val lastPausedDbCheckMs = AtomicLong(0L)
            val cachedPausedOrCancelled = AtomicBoolean(false)
            val isPausedCheck = {
                if (isWorkerStopped() || cachedPausedOrCancelled.get()) {
                    true
                } else {
                    val now = System.currentTimeMillis()
                    val prev = lastPausedDbCheckMs.get()
                    if (now - prev >= 500L && lastPausedDbCheckMs.compareAndSet(prev, now)) {
                        val stopped = runBlocking(Dispatchers.IO) {
                            val r = dao.getDownloadById(downloadId)
                            r == null ||
                                r.status == RafidDownloadStatus.PAUSED.name ||
                                r.status == RafidDownloadStatus.CANCELLED.name
                        }
                        if (stopped) cachedPausedOrCancelled.set(true)
                        stopped
                    } else {
                        false
                    }
                }
            }

            val streamRefreshMutex = Mutex()
            var lastStreamRefreshAtMs = 0L

            suspend fun refreshStreamsFromSource(force: Boolean = false): Pair<String, Map<String, String>>? = streamRefreshMutex.withLock {
                val now = System.currentTimeMillis()
                if (!force && resolvedStreamUrl != record.resolvedUrl && now - lastStreamRefreshAtMs < 4000L) {
                    return@withLock resolvedStreamUrl to activeHeaders
                }
                dao.updateEngineState(downloadId, "RESOLVING")
                val reExtracted = extractor.extract(record.resolvedUrl, activeCookies, record.userAgent, checkCollection = false).getOrNull()
                    ?: extractor.extract(record.originalUrl, activeCookies, record.userAgent, checkCollection = false).getOrNull()
                    ?: return@withLock null

                val targetMaxHeight = Regex("""(\d{3,4})p""").find(record.qualityLabel)
                    ?.groupValues?.getOrNull(1)?.toIntOrNull()
                val preferDubbedArabic = record.audioLanguage.equals("ar", ignoreCase = true) ||
                    record.audioLanguage?.contains("مدبلج") == true

                val sameKindFormats = reExtracted.formats.filter {
                    !it.videoUrl.isNullOrBlank() &&
                        it.videoUrl != record.resolvedUrl &&
                        it.isAudioOnly == record.isAudioOnly
                }

                val candidate = if (record.isAudioOnly) {
                    val langMatched = if (preferDubbedArabic) {
                        sameKindFormats.filter { it.isAutoDubbed || it.languageCode.startsWith("ar", true) }.ifEmpty { sameKindFormats }
                    } else {
                        sameKindFormats.filter { !it.isAutoDubbed }.ifEmpty { sameKindFormats }
                    }
                    langMatched.firstOrNull { it.containerExt.equals(record.containerExt, true) }
                        ?: langMatched.firstOrNull()
                } else {
                    val exactMatch = sameKindFormats.firstOrNull { fmt ->
                        fmt.label == record.qualityLabel &&
                            (record.audioLanguage.isNullOrBlank() || fmt.languageCode == record.audioLanguage)
                    }
                    exactMatch ?: run {
                        val langMatched = if (preferDubbedArabic) {
                            sameKindFormats.filter { it.isAutoDubbed || it.languageCode.startsWith("ar", true) }.ifEmpty { sameKindFormats }
                        } else {
                            sameKindFormats.filter { !it.isAutoDubbed }.ifEmpty { sameKindFormats }
                        }
                        if (targetMaxHeight != null) {
                            val withinCap = langMatched.filter { (it.resolutionHeight ?: 0) in 1..targetMaxHeight }
                            val bestHeight = withinCap.maxOfOrNull { it.resolutionHeight ?: 0 }
                            if (bestHeight != null) {
                                val atBestHeight = withinCap.filter { (it.resolutionHeight ?: 0) == bestHeight }
                                atBestHeight.firstOrNull { it.hasAudio && it.containerExt.equals("mp4", true) }
                                    ?: atBestHeight.firstOrNull { it.hasAudio }
                                    ?: atBestHeight.firstOrNull { it.containerExt.equals("mp4", true) }
                                    ?: atBestHeight.firstOrNull()
                            } else {
                                langMatched.minByOrNull { it.resolutionHeight ?: Int.MAX_VALUE }
                            }
                        } else {
                            langMatched.firstOrNull { it.hasAudio } ?: langMatched.firstOrNull()
                        }
                    }
                } ?: return@withLock null

                val newVideoUrl = candidate.videoUrl ?: return@withLock null
                val newAudioUrl = if (!record.isAudioOnly && candidate.audioUrl.isNullOrBlank() && !candidate.hasAudio) {
                    val audioPool = reExtracted.formats.filter {
                        it.isAudioOnly && !it.videoUrl.isNullOrBlank() && it.videoUrl != record.resolvedUrl
                    }
                    val preferredPool = if (preferDubbedArabic) {
                        audioPool.filter { it.isAutoDubbed || it.languageCode.startsWith("ar", true) }.ifEmpty { audioPool }
                    } else {
                        audioPool.filter { !it.isAutoDubbed }.ifEmpty { audioPool }
                    }
                    preferredPool.firstOrNull { it.containerExt.equals("m4a", true) }?.videoUrl
                        ?: preferredPool.firstOrNull()?.videoUrl
                } else {
                    candidate.audioUrl
                }

                activeCookies = ResolverHttpUtils.mergeCookieStrings(activeCookies, reExtracted.cookiesHeader)
                val mergedMap = buildMap {
                    putAll(activeHeaders)
                    putAll(candidate.headers)
                    if (!activeCookies.isNullOrBlank()) put("Cookie", activeCookies!!)
                }
                val refreshedHeaders = ResolverHttpUtils.defaultHeadersForUrl(newVideoUrl, mergedMap, activeCookies)
                activeHeaders = refreshedHeaders
                resolvedStreamUrl = newVideoUrl
                if (!newAudioUrl.isNullOrBlank()) resolvedAudioUrl = newAudioUrl
                lastStreamRefreshAtMs = System.currentTimeMillis()
                dao.updateRefreshedStreams(
                    id = downloadId,
                    videoStreamUrl = newVideoUrl,
                    audioStreamUrl = resolvedAudioUrl,
                    headersJson = JSONObject(refreshedHeaders).toString(),
                    cookiesHeader = activeCookies
                )
                return@withLock newVideoUrl to refreshedHeaders
            }

            // Immediately transition DB status to DOWNLOADING so UI replaces "في الانتظار" in <1s
            dao.updateEngineState(downloadId, "RESOLVING")
            dao.updateDownloadProgress(
                id = downloadId,
                status = RafidDownloadStatus.DOWNLOADING.name,
                downloadedBytes = primaryTemp.length(),
                totalBytes = record.totalBytes,
                speedBytesPerSec = 0L,
                etaSeconds = 0L
            )

            if (resolvedStreamUrl == record.resolvedUrl && !ResolverHttpUtils.isManifestUrl(resolvedStreamUrl)) {
                refreshStreamsFromSource()
            }

            currentStage = if (record.isAudioOnly) "DOWNLOADING_AUDIO" else "DOWNLOADING_VIDEO"
            dao.updateEngineState(downloadId, currentStage)
            dao.updateDownloadProgress(
                id = downloadId,
                status = RafidDownloadStatus.DOWNLOADING.name,
                downloadedBytes = primaryTemp.length(),
                totalBytes = record.totalBytes,
                speedBytesPerSec = 0L,
                etaSeconds = 0L
            )

            val mustRequireVideoAndAudio = !record.isAudioOnly && !isImageOrDoc &&
                (record.isMuxRequired || record.platformName == RafidPlatform.TIKTOK.name || record.isPlaylistItem)

            suspend fun executeYtDlpNativeFallbackAndComplete(targetUrl: String): RafidExecutionOutcome {
                val fallbackFile = downloadManifestWithYtDlp(
                    appContext = appContext,
                    downloadId = downloadId,
                    url = targetUrl,
                    outDir = tempDir,
                    isAudioOnly = record.isAudioOnly,
                    targetExt = record.containerExt.ifBlank { if (record.isAudioOnly) "m4a" else "mp4" },
                    formatExpression = record.formatExpression,
                    qualityLabel = record.qualityLabel,
                    audioLanguage = record.audioLanguage,
                    cookiesHeader = activeCookies,
                    headers = activeHeaders,
                    knownTotalBytes = record.totalBytes,
                    ytDlpGateway = ytDlpGateway,
                    dao = dao
                )
                currentStage = "VERIFYING"
                dao.updateEngineState(downloadId, "VERIFYING")
                val manifestExt = fallbackFile.extension.ifBlank { record.containerExt.ifBlank { "mp4" } }
                val manifestMime = MediaMergeEngine.mimeForExt(manifestExt, record.isAudioOnly)
                MediaMergeEngine.verifyFinalArtifact(
                    context = appContext,
                    file = fallbackFile,
                    requireVideo = !record.isAudioOnly && !isImageOrDoc,
                    requireAudio = record.isAudioOnly || mustRequireVideoAndAudio,
                    isImageOrDocument = isImageOrDoc
                )
                val category = AdAndTrackerShield.categoryFromMimeOrExt(manifestMime, manifestExt)
                val saved = RafidMediaStoreSaver.saveFileToRafidDownloads(
                    context = appContext,
                    sourceFile = fallbackFile,
                    title = record.title,
                    extension = manifestExt,
                    mimeType = manifestMime,
                    category = category,
                    saveToStudyFolder = record.saveToStudyFolder
                )
                progressScope.cancel()
                DownloadQueueManager.releaseExecution(downloadId)
                dao.markDownloadCompleted(
                    id = downloadId,
                    finalSize = saved.fileSizeBytes,
                    mediaStoreUri = saved.uriString,
                    displayPath = saved.displayPath
                )
                DownloadNotificationManager.notifyDownloadCompleted(
                    context = appContext,
                    downloadId = downloadId,
                    source = DownloadNotificationManager.SOURCE_RAFID,
                    videoTitle = record.title,
                    totalBytes = saved.fileSizeBytes,
                    mimeType = manifestMime,
                    savedUriString = saved.uriString,
                    displayPath = saved.displayPath,
                    thumbnailUrl = record.thumbnailUrl
                )
                runCatching { tempDir.deleteRecursively() }
                return RafidExecutionOutcome.SUCCESS
            }

            // Handle HLS / DASH manifests or unresolved page/watch URLs cleanly through yt-dlp + FFmpeg
            val shouldUseYtDlpManifestPath = !isImageOrDoc && (
                ResolverHttpUtils.isManifestUrl(resolvedStreamUrl) ||
                    resolvedStreamUrl == record.resolvedUrl ||
                    (record.isMuxRequired && resolvedAudioUrl.isNullOrBlank() && !record.formatExpression.isNullOrBlank() && !record.isAudioOnly)
                )

            if (shouldUseYtDlpManifestPath) {
                val manifestDownloadUrl = if (resolvedStreamUrl == record.resolvedUrl ||
                    record.formatExpression?.contains("+") == true ||
                    (record.isAudioOnly && record.resolvedUrl.startsWith("http", true))
                ) {
                    record.resolvedUrl.ifBlank { resolvedStreamUrl }
                } else {
                    resolvedStreamUrl
                }
                return@withContext executeYtDlpNativeFallbackAndComplete(manifestDownloadUrl)
            }

            // Pre-flight check for non-googlevideo URLs to ensure direct candidate does not point to text/html
            if (!isImageOrDoc && !ResolverHttpUtils.isGoogleVideoStreamUrl(resolvedStreamUrl)) {
                val preProbe = ResolverHttpUtils.probeStreamMedia(sharedHttpClient, resolvedStreamUrl, activeHeaders)
                if (preProbe.reachable && preProbe.isHtmlPage) {
                    val refreshed = refreshStreamsFromSource(force = true)
                    val postProbe = refreshed?.let { ResolverHttpUtils.probeStreamMedia(sharedHttpClient, it.first, it.second) }
                    if (postProbe == null || (postProbe.reachable && postProbe.isHtmlPage)) {
                        if (record.resolvedUrl.startsWith("http", ignoreCase = true)) {
                            return@withContext executeYtDlpNativeFallbackAndComplete(record.resolvedUrl)
                        }
                        throw DownloadEngineException(
                            DownloadError.UnsupportedMedia(
                                mediaType = "text/html",
                                technicalDetail = "Stream URL returned ${preProbe.contentType.ifBlank { "text/html" }} before download"
                            )
                        )
                    }
                }
            }

            val hasSeparateAudio = !resolvedAudioUrl.isNullOrBlank()
            val chunkStore = RafidFileChunkStore(
                metaFile = File(tempDir, "chunks.meta"),
                dao = dao
            )
            val engine = SegmentedDownloadEngine(chunkStore, sharedHttpClient)

            val videoDoneAtomic = AtomicLong(0L)
            // When hasSeparateAudio is true, record.totalBytes is already (video + audio), so initialize videoTotalAtomic to 0L
            // until the video probe reports the exact video track byte length (fixes the 89% stuck progress bug!).
            val videoTotalAtomic = AtomicLong(if (hasSeparateAudio) 0L else maxOf(0L, record.totalBytes))
            val videoSpeedAtomic = AtomicLong(0L)
            val audioDoneAtomic = AtomicLong(0L)
            val audioTotalAtomic = AtomicLong(0L)
            val audioSpeedAtomic = AtomicLong(0L)
            val lastCombinedEmitMs = AtomicLong(0L)

            fun emitCombinedProgress(force: Boolean = false) {
                val now = System.currentTimeMillis()
                val prev = lastCombinedEmitMs.get()
                if (!force && now - prev < 400L) return
                if (!force && !lastCombinedEmitMs.compareAndSet(prev, now)) return

                val done = videoDoneAtomic.get() + audioDoneAtomic.get()
                val vTotal = videoTotalAtomic.get().coerceAtLeast(0L)
                val aTotal = audioTotalAtomic.get().coerceAtLeast(0L)
                val knownTotal = if (hasSeparateAudio) {
                    if (vTotal > 0L && aTotal > 0L) {
                        vTotal + aTotal
                    } else {
                        maxOf(record.totalBytes, vTotal + aTotal)
                    }
                } else {
                    if (vTotal > 0L) vTotal else maxOf(0L, record.totalBytes)
                }
                val total = if (knownTotal > 0L) knownTotal.coerceAtLeast(done) else 0L
                val speed = videoSpeedAtomic.get() + audioSpeedAtomic.get()
                val eta = if (speed > 0L && total > done) (total - done) / speed else 0L
                progressScope.launch {
                    dao.updateDownloadProgress(
                        id = downloadId,
                        status = RafidDownloadStatus.DOWNLOADING.name,
                        downloadedBytes = done,
                        totalBytes = total,
                        speedBytesPerSec = speed,
                        etaSeconds = eta
                    )
                }
            }

            val segmentedPair = try {
                coroutineScope {
                    val isGoogleVideoPrimary = ResolverHttpUtils.isGoogleVideoStreamUrl(resolvedStreamUrl)
                    val videoJob = async(Dispatchers.IO) {
                        engine.download(
                            DownloadJobSpec(
                                downloadId = downloadId,
                                url = resolvedStreamUrl,
                                headers = ResolverHttpUtils.defaultHeadersForUrl(resolvedStreamUrl, activeHeaders, activeCookies),
                                targetPartFile = primaryTemp,
                                expectedMimeType = record.mimeType,
                                requestedChunks = if (isGoogleVideoPrimary) 8 else 8,
                                savedTotalBytes = if (hasSeparateAudio) -1L else record.totalBytes,
                                isPausedOrCanceled = isPausedCheck,
                                onRefreshExpiredUrl = { refreshStreamsFromSource(force = true) },
                                onProgress = { done, total, snap ->
                                    videoDoneAtomic.set(done)
                                    if (total > 0L) videoTotalAtomic.set(total)
                                    videoSpeedAtomic.set(snap.speedBytesPerSec)
                                    emitCombinedProgress()
                                }
                            )
                        )
                    }

                    val audioJob = if (hasSeparateAudio) {
                        async(Dispatchers.IO) {
                            val audioUrlValue = resolvedAudioUrl!!
                            val isGoogleVideoAudio = ResolverHttpUtils.isGoogleVideoStreamUrl(audioUrlValue)
                            val inferredAudioExt = when {
                                audioUrlValue.contains("mime=audio/webm", ignoreCase = true) ||
                                    audioUrlValue.contains("mime=audio%2Fwebm", ignoreCase = true) ||
                                    audioUrlValue.contains(".webm", ignoreCase = true) -> "webm"
                                audioUrlValue.contains(".mp3", ignoreCase = true) -> "mp3"
                                else -> "m4a"
                            }
                            val audioFile = File(tempDir, "audio_track.$inferredAudioExt")
                            val audioStore = RafidFileChunkStore(
                                metaFile = File(tempDir, "audio_chunks.meta"),
                                dao = dao
                            )
                            val audioEngine = SegmentedDownloadEngine(audioStore, sharedHttpClient)
                            val audioHeaders = ResolverHttpUtils.defaultHeadersForUrl(audioUrlValue, activeHeaders, activeCookies)
                            audioEngine.download(
                                DownloadJobSpec(
                                    downloadId = "${downloadId}_audio",
                                    url = audioUrlValue,
                                    headers = audioHeaders,
                                    targetPartFile = audioFile,
                                    expectedMimeType = if (inferredAudioExt == "webm") "audio/webm" else "audio/mp4",
                                    requestedChunks = if (isGoogleVideoAudio) 4 else 8,
                                    isPausedOrCanceled = isPausedCheck,
                                    onRefreshExpiredUrl = {
                                        refreshStreamsFromSource(force = true)?.let { refreshed ->
                                            val latestAudio = resolvedAudioUrl
                                            if (!latestAudio.isNullOrBlank()) {
                                                latestAudio to ResolverHttpUtils.defaultHeadersForUrl(latestAudio, refreshed.second, activeCookies)
                                            } else null
                                        }
                                    },
                                    onProgress = { done, total, snap ->
                                        audioDoneAtomic.set(done)
                                        if (total > 0L) audioTotalAtomic.set(total)
                                        audioSpeedAtomic.set(snap.speedBytesPerSec)
                                        emitCombinedProgress()
                                    }
                                )
                            )
                            audioFile
                        }
                    } else {
                        null
                    }

                    val primaryResult = videoJob.await()
                    val audioResult = audioJob?.await()
                    if (primaryResult.exists()) {
                        val len = primaryResult.length()
                        videoDoneAtomic.set(len)
                        videoTotalAtomic.set(len)
                    }
                    if (audioResult != null && audioResult.exists()) {
                        val len = audioResult.length()
                        audioDoneAtomic.set(len)
                        audioTotalAtomic.set(len)
                    }
                    primaryResult to audioResult
                }
            } catch (cancelEx: CancellationException) {
                throw cancelEx
            } catch (directFailure: Throwable) {
                if (!isPausedCheck() && !isImageOrDoc && record.resolvedUrl.startsWith("http", ignoreCase = true)) {
                    return@withContext executeYtDlpNativeFallbackAndComplete(record.resolvedUrl)
                }
                throw directFailure
            }

            // Stop async progress scope before transitioning to MUXING/COMPLETED so no late emission overwrites state
            progressScope.cancel()

            val (downloadedPrimary, secondaryAudioTemp) = segmentedPair
            val exactDownloadedTotal = downloadedPrimary.length() + (secondaryAudioTemp?.length() ?: 0L)
            if (exactDownloadedTotal > 0L) {
                dao.updateDownloadProgress(
                    id = downloadId,
                    status = RafidDownloadStatus.DOWNLOADING.name,
                    downloadedBytes = exactDownloadedTotal,
                    totalBytes = exactDownloadedTotal,
                    speedBytesPerSec = 0L,
                    etaSeconds = 0L
                )
            }

            if (record.isMuxRequired || secondaryAudioTemp != null) {
                currentStage = "MERGING"
                dao.updateEngineState(downloadId, "MERGING")
                dao.updateDownloadStatus(downloadId, RafidDownloadStatus.MUXING.name, null)

                val targetExt = if (record.isAudioOnly) {
                    if (record.containerExt.equals("mp3", ignoreCase = true)) "mp3" else "m4a"
                } else {
                    record.containerExt.ifBlank { "mp4" }
                }
                val muxedOutput = File(tempDir, "muxed_output.$targetExt")

                val mergeExecution = try {
                    val merged = SerialFFmpegMuxerWorker.runSerializedMux(
                        context = appContext,
                        primaryMediaFile = downloadedPrimary,
                        secondaryAudioFile = secondaryAudioTemp,
                        desiredOutputFile = muxedOutput,
                        desiredExtension = targetExt,
                        audioOnly = record.isAudioOnly
                    )
                    currentStage = "VERIFYING"
                    dao.updateEngineState(downloadId, "VERIFYING")
                    MediaMergeEngine.verifyFinalArtifact(
                        context = appContext,
                        file = merged.outputFile,
                        requireVideo = !record.isAudioOnly && !isImageOrDoc,
                        requireAudio = record.isAudioOnly || mustRequireVideoAndAudio,
                        isImageOrDocument = isImageOrDoc
                    )
                    merged.outputFile to (merged.finalExtension to merged.finalMimeType)
                } catch (mergeFailure: Throwable) {
                    if (record.resolvedUrl.startsWith("http", ignoreCase = true) && !isImageOrDoc) {
                        val fallbackFile = downloadManifestWithYtDlp(
                            appContext = appContext,
                            downloadId = downloadId,
                            url = record.resolvedUrl,
                            outDir = tempDir,
                            isAudioOnly = record.isAudioOnly,
                            targetExt = targetExt,
                            formatExpression = record.formatExpression,
                            qualityLabel = record.qualityLabel,
                            audioLanguage = record.audioLanguage,
                            cookiesHeader = activeCookies,
                            headers = activeHeaders,
                            knownTotalBytes = record.totalBytes,
                            ytDlpGateway = ytDlpGateway,
                            dao = dao
                        )
                        currentStage = "VERIFYING"
                        dao.updateEngineState(downloadId, "VERIFYING")
                        val fbExt = fallbackFile.extension.ifBlank { targetExt }
                        val fbMime = MediaMergeEngine.mimeForExt(fbExt, record.isAudioOnly)
                        MediaMergeEngine.verifyFinalArtifact(
                            context = appContext,
                            file = fallbackFile,
                            requireVideo = !record.isAudioOnly,
                            requireAudio = record.isAudioOnly || mustRequireVideoAndAudio,
                            isImageOrDocument = false
                        )
                        fallbackFile to (fbExt to fbMime)
                    } else {
                        throw mergeFailure
                    }
                }

                val (finalMergedFile, extAndMime) = mergeExecution
                val (finalExt, finalMime) = extAndMime
                val category = AdAndTrackerShield.categoryFromMimeOrExt(finalMime, finalExt)
                val saved = RafidMediaStoreSaver.saveFileToRafidDownloads(
                    context = appContext,
                    sourceFile = finalMergedFile,
                    title = record.title,
                    extension = finalExt,
                    mimeType = finalMime,
                    category = category,
                    saveToStudyFolder = record.saveToStudyFolder
                )
                DownloadQueueManager.releaseExecution(downloadId)
                dao.markDownloadCompleted(
                    id = downloadId,
                    finalSize = saved.fileSizeBytes,
                    mediaStoreUri = saved.uriString,
                    displayPath = saved.displayPath
                )
                DownloadNotificationManager.notifyDownloadCompleted(
                    context = appContext,
                    downloadId = downloadId,
                    source = DownloadNotificationManager.SOURCE_RAFID,
                    videoTitle = record.title,
                    totalBytes = saved.fileSizeBytes,
                    mimeType = finalMime,
                    savedUriString = saved.uriString,
                    displayPath = saved.displayPath,
                    thumbnailUrl = record.thumbnailUrl
                )
                runCatching { tempDir.deleteRecursively() }
            } else {
                currentStage = "VERIFYING"
                dao.updateEngineState(downloadId, "VERIFYING")
                MediaMergeEngine.verifyFinalArtifact(
                    context = appContext,
                    file = downloadedPrimary,
                    requireVideo = !record.isAudioOnly && !isImageOrDoc,
                    requireAudio = record.isAudioOnly || mustRequireVideoAndAudio,
                    isImageOrDocument = isImageOrDoc
                )
                val category = AdAndTrackerShield.categoryFromMimeOrExt(record.mimeType, record.containerExt)
                val saved = RafidMediaStoreSaver.saveFileToRafidDownloads(
                    context = appContext,
                    sourceFile = downloadedPrimary,
                    title = record.title,
                    extension = record.containerExt,
                    mimeType = record.mimeType,
                    category = category,
                    saveToStudyFolder = record.saveToStudyFolder
                )
                DownloadQueueManager.releaseExecution(downloadId)
                dao.markDownloadCompleted(
                    id = downloadId,
                    finalSize = saved.fileSizeBytes,
                    mediaStoreUri = saved.uriString,
                    displayPath = saved.displayPath
                )
                DownloadNotificationManager.notifyDownloadCompleted(
                    context = appContext,
                    downloadId = downloadId,
                    source = DownloadNotificationManager.SOURCE_RAFID,
                    videoTitle = record.title,
                    totalBytes = saved.fileSizeBytes,
                    mimeType = record.mimeType,
                    savedUriString = saved.uriString,
                    displayPath = saved.displayPath,
                    thumbnailUrl = record.thumbnailUrl
                )
                runCatching { tempDir.deleteRecursively() }
            }

            RafidExecutionOutcome.SUCCESS
        } catch (_: CancellationException) {
            withContext(kotlinx.coroutines.NonCancellable) {
                runCatching {
                    val latest = dao.getDownloadById(downloadId)
                    if (latest != null &&
                        (latest.status == RafidDownloadStatus.DOWNLOADING.name ||
                            latest.status == RafidDownloadStatus.MUXING.name)
                    ) {
                        dao.resetOrphanedActiveToQueued(downloadId)
                    }
                }
            }
            RafidExecutionOutcome.RETRY
        } catch (t: Throwable) {
            val latest = dao.getDownloadById(downloadId)
            if (latest?.status != RafidDownloadStatus.PAUSED.name &&
                latest?.status != RafidDownloadStatus.CANCELLED.name
            ) {
                val mapped = DownloadErrorMapper.fromThrowable(t, record.platformName)
                val structuredDiag = DiagnosticRedactor.buildStructuredDiagnostic(
                    platform = record.platformName,
                    failStage = currentStage,
                    error = mapped,
                    formatId = record.formatExpression ?: record.qualityLabel,
                    tempPath = tempDir.absolutePath
                )
                dao.updateDownloadFailure(
                    id = downloadId,
                    status = RafidDownloadStatus.FAILED.name,
                    errorMessage = mapped.userMessageAr,
                    engineState = "FAILED",
                    errorCode = mapped.code,
                    diagnosticLog = structuredDiag
                )
            }
            RafidExecutionOutcome.FAILURE
        } finally {
            progressScope.cancel()
            DownloadQueueManager.releaseExecution(downloadId)
            withContext(kotlinx.coroutines.NonCancellable) {
                runCatching {
                    DownloadQueueManager.triggerQueueProcessing(appContext)
                }
            }
        }
    }

    private val YTDLP_TOTAL_SIZE_REGEX = Regex("""of\s+~?\s*([\d.]+)\s*(KiB|MiB|GiB|KB|MB|GB|B)""", RegexOption.IGNORE_CASE)
    private val YTDLP_SPEED_REGEX = Regex("""at\s+([\d.]+)\s*(KiB|MiB|GiB|KB|MB|GB|B)/s""", RegexOption.IGNORE_CASE)

    private fun parseSizeUnitToBytes(amount: Double, unit: String): Long {
        val factor = when (unit.uppercase()) {
            "GIB", "GB" -> 1024.0 * 1024.0 * 1024.0
            "MIB", "MB" -> 1024.0 * 1024.0
            "KIB", "KB" -> 1024.0
            else -> 1.0
        }
        return (amount * factor).toLong()
    }

    private suspend fun downloadManifestWithYtDlp(
        appContext: Context,
        downloadId: String,
        url: String,
        outDir: File,
        isAudioOnly: Boolean,
        targetExt: String,
        formatExpression: String?,
        qualityLabel: String? = null,
        audioLanguage: String? = null,
        cookiesHeader: String? = null,
        headers: Map<String, String>,
        knownTotalBytes: Long,
        ytDlpGateway: AndroidYtDlpGateway,
        dao: RafidDao
    ): File {
        if (!ytDlpGateway.ensureInitialized()) {
            throw DownloadEngineException(DownloadError.EngineUpdateFailed("yt-dlp/FFmpeg unavailable for HLS/DASH"))
        }
        val runtimePaths = MediaMergeEngine.ensureRuntimeReady(appContext)
        val outBase = File(outDir, "hls_out")
        val isYouTubeUrl = url.contains("youtube.com", ignoreCase = true) ||
            url.contains("youtu.be", ignoreCase = true)
        val normalizedHeaders = ResolverHttpUtils.defaultHeadersForUrl(url, headers)

        val targetHeight = Regex("""(\d{3,4})p""").find(qualityLabel.orEmpty())
            ?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1080
        val preferArabicAudio = audioLanguage.equals("ar", ignoreCase = true) ||
            audioLanguage?.contains("مدبلج") == true

        fun buildYtDlpRequest(exprOverride: String?, clientArgs: String?): YoutubeDLRequest = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--no-check-certificates")
            addOption("--continue")
            addOption("--concurrent-fragments", "16")
            addOption("--http-chunk-size", "10M")
            addOption("--retries", "10")
            addOption("--fragment-retries", "10")
            addOption("--ffmpeg-location", runtimePaths.binDir.absolutePath)
            addOption("-o", "${outBase.absolutePath}.%(ext)s")
            if (isYouTubeUrl && !clientArgs.isNullOrBlank()) {
                addOption("--extractor-args", clientArgs)
            }
            if (!isYouTubeUrl) {
                normalizedHeaders.forEach { (k, v) ->
                    when {
                        k.equals("User-Agent", true) -> addOption("--user-agent", v)
                        else -> addOption("--add-header", "$k:$v")
                    }
                }
            } else if (!cookiesHeader.isNullOrBlank()) {
                addOption("--add-header", "Cookie:$cookiesHeader")
            }
            if (isAudioOnly) {
                val audioSelector = exprOverride?.takeIf { it.isNotBlank() }
                    ?: if (preferArabicAudio) "bestaudio[language^=ar]/bestaudio/best" else "bestaudio/best"
                addOption("-f", audioSelector)
                addOption("-x")
                addOption("--audio-format", targetExt.ifBlank { "m4a" })
                addOption("--audio-quality", "0")
            } else {
                val chosenExpr = exprOverride?.takeIf { it.isNotBlank() }
                    ?: "bestvideo[height<=$targetHeight][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=$targetHeight]+bestaudio/best[height<=$targetHeight]/best"
                addOption("-f", chosenExpr)
                addOption("--merge-output-format", "mp4")
            }
        }

        val audioExpr = if (preferArabicAudio) {
            "bestaudio[language^=ar][ext=m4a]/bestaudio[language^=ar]/bestaudio[ext=m4a]/bestaudio"
        } else {
            "bestaudio[ext=m4a]/bestaudio"
        }
        val heightMatchedFallbackExpr = "bestvideo[height<=$targetHeight][vcodec^=avc1]+$audioExpr/bestvideo[height<=$targetHeight][ext=mp4]+$audioExpr/bestvideo[height<=$targetHeight]+bestaudio/best[height<=$targetHeight][ext=mp4]/best[height<=$targetHeight]/best"
        val progressiveFallbackExpr = "best[height<=$targetHeight][ext=mp4]/best[ext=mp4]/best"
        val fallbackExpr = if (isAudioOnly) {
            if (preferArabicAudio) "bestaudio[language^=ar]/bestaudio/best" else "bestaudio/best"
        } else {
            heightMatchedFallbackExpr
        }
        val expressionsToTry = if (isAudioOnly) {
            listOfNotNull(formatExpression?.takeIf { it.isNotBlank() }, fallbackExpr, "bestaudio/best").distinct()
        } else {
            listOfNotNull(
                formatExpression?.takeIf { it.isNotBlank() },
                fallbackExpr,
                progressiveFallbackExpr
            ).distinct()
        }

        val clientArgVariants = if (isYouTubeUrl) {
            listOf(
                null,
                "youtube:player_client=ios,mweb,android_vr",
                "youtube:player_client=tv_embedded,web_embedded,mweb"
            )
        } else {
            listOf(null)
        }

        var mergedSent = false
        var dynamicTotalBytes = knownTotalBytes
        var lastExecError: Throwable? = null

        suspend fun runAttemptPass(): Boolean {
            for (clientArg in clientArgVariants) {
                for (expr in expressionsToTry) {
                    lastExecError = null
                    // Clean any stale partial files before switching format expression
                    outDir.listFiles()?.filter { it.name.startsWith("hls_out.") }?.forEach {
                        runCatching { it.delete() }
                    }
                    try {
                        YoutubeDL.getInstance().execute(buildYtDlpRequest(expr, clientArg), "rafid_${downloadId}_${System.nanoTime()}") { progress, eta, line ->
                            val cleanLine = line ?: ""
                            if (!mergedSent && (cleanLine.contains("[Merger]", true) || cleanLine.contains("Fixing", true) || cleanLine.contains("[ExtractAudio]", true))) {
                                mergedSent = true
                                runBlocking {
                                    dao.updateEngineState(downloadId, "MERGING")
                                    dao.updateDownloadStatus(downloadId, RafidDownloadStatus.MUXING.name, null)
                                }
                            } else if (!mergedSent) {
                                YTDLP_TOTAL_SIZE_REGEX.find(cleanLine)?.let { m ->
                                    val amt = m.groupValues[1].toDoubleOrNull()
                                    val unit = m.groupValues[2]
                                    if (amt != null && amt > 0.0) {
                                        val parsedTotal = parseSizeUnitToBytes(amt, unit)
                                        if (parsedTotal > 0L) dynamicTotalBytes = parsedTotal
                                    }
                                }
                                val parsedSpeed = YTDLP_SPEED_REGEX.find(cleanLine)?.let { m ->
                                    val amt = m.groupValues[1].toDoubleOrNull()
                                    val unit = m.groupValues[2]
                                    if (amt != null && amt > 0.0) parseSizeUnitToBytes(amt, unit) else 0L
                                } ?: 0L

                                val effectiveTotal = dynamicTotalBytes.coerceAtLeast(0L)
                                val estDone = if (effectiveTotal > 0L) {
                                    ((progress.coerceIn(0f, 100f) / 100f) * effectiveTotal).toLong()
                                } else 0L
                                runBlocking {
                                    dao.updateDownloadProgress(
                                        id = downloadId,
                                        status = RafidDownloadStatus.DOWNLOADING.name,
                                        downloadedBytes = estDone,
                                        totalBytes = effectiveTotal,
                                        speedBytesPerSec = parsedSpeed,
                                        etaSeconds = eta.coerceAtLeast(0L)
                                    )
                                }
                            }
                        }
                        val produced = outDir.listFiles()?.any {
                            it.name.startsWith("hls_out.") && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && it.length() > 0L
                        } == true
                        if (produced) return true
                    } catch (t: Throwable) {
                        lastExecError = t
                    }
                }
            }
            return false
        }

        var succeeded = runAttemptPass()
        if (!succeeded) {
            // Self-update yt-dlp live over the internet and retry!
            val updated = ytDlpGateway.forceUpdateYtDlpNow(throttleIfRecent = false)
            if (updated) {
                succeeded = runAttemptPass()
            }
        }
        if (!succeeded && lastExecError != null) throw lastExecError!!

        val producedFiles = outDir.listFiles()
            ?.filter { it.name.startsWith("hls_out.") && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && it.length() > 0L }
            .orEmpty()

        // If yt-dlp left unmerged video/audio files, invoke MediaMergeEngine explicitly
        if (!isAudioOnly && producedFiles.size >= 2) {
            val vidPart = producedFiles.firstOrNull { !it.extension.equals("m4a", true) && !it.extension.equals("opus", true) && !it.extension.equals("mp3", true) }
            val audPart = producedFiles.firstOrNull { it != vidPart }
            if (vidPart != null && audPart != null) {
                dao.updateEngineState(downloadId, "MERGING")
                val muxedFile = File(outDir, "hls_merged.${targetExt.ifBlank { "mp4" }}")
                val res = SerialFFmpegMuxerWorker.runSerializedMux(
                    context = appContext,
                    primaryMediaFile = vidPart,
                    secondaryAudioFile = audPart,
                    desiredOutputFile = muxedFile,
                    desiredExtension = targetExt.ifBlank { "mp4" },
                    audioOnly = false
                )
                return res.outputFile
            }
        }

        val latest = producedFiles.maxByOrNull { it.lastModified() }
            ?: throw DownloadEngineException(DownloadError.MergeFailed("HLS/DASH output file missing after FFmpeg merge"))

        if (isAudioOnly) {
            val cleanAudioExt = if (targetExt.equals("mp3", true)) "mp3" else "m4a"
            if (!latest.extension.equals(cleanAudioExt, ignoreCase = true)) {
                dao.updateEngineState(downloadId, "MERGING")
                val convertedAudio = File(outDir, "hls_audio.$cleanAudioExt")
                val res = SerialFFmpegMuxerWorker.runSerializedMux(
                    context = appContext,
                    primaryMediaFile = latest,
                    secondaryAudioFile = null,
                    desiredOutputFile = convertedAudio,
                    desiredExtension = cleanAudioExt,
                    audioOnly = true
                )
                return res.outputFile
            }
        }

        return latest
    }

    private fun buildEffectiveHeaders(
        streamUrl: String,
        headersJson: String?,
        userAgent: String?,
        fallbackReferer: String?,
        cookiesHeader: String?
    ): Map<String, String> {
        val parsed = buildMap {
            if (!headersJson.isNullOrBlank()) {
                runCatching {
                    val obj = JSONObject(headersJson)
                    val keys = obj.keys()
                    while (keys.hasNext()) {
                        val k = keys.next()
                        val v = obj.optString(k)
                        if (k.isNotBlank() && v.isNotBlank()) put(k, v)
                    }
                }
            }
            if (keys.none { it.equals("User-Agent", true) }) {
                put("User-Agent", userAgent ?: UniversalLinkResolver.MOBILE_USER_AGENT)
            }
            if (keys.none { it.equals("Referer", true) } && !fallbackReferer.isNullOrBlank()) {
                put("Referer", fallbackReferer)
            }
            if (!cookiesHeader.isNullOrBlank() && keys.none { it.equals("Cookie", true) }) {
                put("Cookie", cookiesHeader)
            }
        }
        return ResolverHttpUtils.defaultHeadersForUrl(streamUrl, parsed, cookiesHeader)
    }

    private class RafidFileChunkStore(
        private val metaFile: File,
        private val dao: RafidDao
    ) : ChunkMetadataStore {
        private val inMem = mutableMapOf<String, List<SegmentChunk>>()

        override suspend fun getChunks(downloadId: String): List<SegmentChunk> {
            inMem[downloadId]?.let { return it }
            if (!metaFile.exists()) return emptyList()
            val parsed = runCatching {
                metaFile.readLines().mapNotNull { line ->
                    val p = line.split("|")
                    if (p.size >= 5) {
                        SegmentChunk(
                            index = p[0].toInt(),
                            startByte = p[1].toLong(),
                            endByte = p[2].toLong(),
                            downloadedBytes = p[3].toLong(),
                            completed = p[4].toBoolean(),
                            etag = p.getOrNull(5)?.takeIf { it.isNotBlank() }
                        )
                    } else null
                }
            }.getOrDefault(emptyList())
            inMem[downloadId] = parsed
            return parsed
        }

        override suspend fun saveChunks(downloadId: String, chunks: List<SegmentChunk>) {
            inMem[downloadId] = chunks
            runCatching {
                metaFile.writeText(
                    chunks.joinToString("\n") {
                        "${it.index}|${it.startByte}|${it.endByte}|${it.downloadedBytes}|${it.completed}|${it.etag.orEmpty()}"
                    }
                )
            }
        }

        override suspend fun clearChunks(downloadId: String) {
            inMem.remove(downloadId)
            runCatching { metaFile.delete() }
        }

        override suspend fun updateProgress(downloadId: String, downloadedBytes: Long, totalBytes: Long, activeThreads: Int) {
            // No-op: emitCombinedProgress persists real speedBytesPerSec and etaSeconds without clobbering with 0L.
        }

        override suspend fun updateServerMetadata(downloadId: String, finalUrl: String, etag: String?, lastModified: String?) {}

        override suspend fun onStateChanged(downloadId: String, state: EngineDownloadState, error: DownloadError?) {
            if (!downloadId.endsWith("_audio") && state == EngineDownloadState.VERIFYING) {
                dao.updateDownloadStatus(downloadId, RafidDownloadStatus.MUXING.name, null)
            }
        }
    }

    private fun isOnUnmeteredNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }
}
