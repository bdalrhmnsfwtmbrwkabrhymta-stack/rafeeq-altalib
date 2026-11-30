package com.example.download.core.resolver

import com.example.download.core.model.MediaPlatform
import com.example.download.core.model.ResolveRequest
import com.example.download.core.model.ResolvedCollectionEntry
import com.example.download.core.model.ResolvedMediaFormat
import com.example.download.core.model.ResolvedMediaKind
import com.example.download.core.model.ResolvedMediaResult
import com.example.download.extract.SniffedMediaResult
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

interface MediaProviderAdapter {
    val platform: MediaPlatform
    fun canHandle(canonicalUrl: String, host: String): Boolean
    suspend fun resolve(canonicalUrl: String, request: ResolveRequest): ResolvedMediaResult
}

/**
 * Abstraction over yt-dlp so platform adapters remain cleanly testable in pure JVM unit tests
 * without requiring Android native binaries when testing parsing and fallback logic.
 */
interface YtDlpGateway {
    suspend fun isAvailable(): Boolean
    suspend fun extractSingle(
        url: String,
        cookiesFile: File?,
        extraArgs: Map<String, String> = emptyMap()
    ): Result<YtDlpExtractedInfo>

    suspend fun extractCollection(
        url: String,
        cookiesFile: File?,
        maxItems: Int = 50
    ): Result<List<ResolvedCollectionEntry>>
}

data class YtDlpExtractedInfo(
    val title: String,
    val uploader: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val baseHeaders: Map<String, String>,
    val formats: List<ResolvedMediaFormat>
)

interface WebViewSniffGateway {
    suspend fun sniff(url: String, timeoutMs: Long = 18_000L): SniffedMediaResult?
}

object NoOpYtDlpGateway : YtDlpGateway {
    override suspend fun isAvailable(): Boolean = false
    override suspend fun extractSingle(
        url: String,
        cookiesFile: File?,
        extraArgs: Map<String, String>
    ): Result<YtDlpExtractedInfo> = Result.failure(IllegalStateException("yt-dlp gateway unavailable"))

    override suspend fun extractCollection(
        url: String,
        cookiesFile: File?,
        maxItems: Int
    ): Result<List<ResolvedCollectionEntry>> = Result.failure(IllegalStateException("yt-dlp gateway unavailable"))
}

object NoOpWebViewSniffGateway : WebViewSniffGateway {
    override suspend fun sniff(url: String, timeoutMs: Long): SniffedMediaResult? = null
}

object ResolverHttpUtils {

    const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

    const val PIXEL8_ANDROID14_CHROME128_UA = MOBILE_UA

    const val DESKTOP_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    private val URL_REGEX = Regex("""https?://[^\s<>"'\)\]]+""", RegexOption.IGNORE_CASE)

    fun extractFirstHttpUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        val raw = URL_REGEX.find(rawText.trim())?.value ?: return null
        return raw.trimEnd('.', ',', ';', ')', ']', '!', '?')
    }

    fun normalizeHost(url: String): String {
        val lower = url.trim().lowercase(Locale.ROOT)
        return runCatching {
            val host = if (lower.contains("://")) URI(lower).host.orEmpty() else lower.substringBefore('/')
            host.removePrefix("www.")
        }.getOrElse {
            lower.substringAfter("://").substringBefore('/').substringBefore(':').removePrefix("www.")
        }
    }

    fun defaultRefererForUrl(url: String): String? {
        val host = normalizeHost(url)
        return when {
            host == "fb.watch" || host == "fb.com" || host.endsWith(".fb.com") ||
                host == "facebook.com" || host.endsWith(".facebook.com") || host.contains("fbcdn.net") ->
                "https://www.facebook.com/"
            host == "instagram.com" || host.endsWith(".instagram.com") || host == "instagr.am" ||
                host.contains("cdninstagram.com") ->
                "https://www.instagram.com/"
            host == "pin.it" || host.contains("pinterest.") || host.contains("pinimg.com") ->
                "https://www.pinterest.com/"
            host == "tiktok.com" || host.endsWith(".tiktok.com") || host.contains("tiktokv.com") ||
                host.contains("tiktokcdn") ->
                "https://www.tiktok.com/"
            else -> null
        }
    }

    fun requiresSocialCdnHeaders(url: String): Boolean {
        val host = normalizeHost(url)
        return host == "fb.watch" || host == "fb.com" || host.endsWith(".fb.com") ||
            host == "facebook.com" || host.endsWith(".facebook.com") || host.contains("fbcdn.net") ||
            host == "instagram.com" || host.endsWith(".instagram.com") || host == "instagr.am" ||
            host.contains("cdninstagram.com") ||
            host == "pin.it" || host.contains("pinterest.") || host.contains("pinimg.com")
    }

    const val ANDROID_YT_UA =
        "com.google.android.youtube/20.03.38 (Linux; U; Android 14) gzip"

    const val ANDROID_VR_YT_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"

    const val ANDROID_TESTSUITE_YT_UA =
        "com.google.android.youtube/1.9 (Linux; U; Android 12; en_US; sdk_gphone64_x86_64 Build/SE1A.211012.001) gzip"

    const val IOS_YT_UA =
        "com.google.ios.youtube/20.03.02 (iPhone16,2; U; CPU iOS 18_2_1 like Mac OS X;)"

    const val TVHTML5_YT_UA =
        "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"

    fun isGoogleVideoStreamUrl(url: String): Boolean {
        val host = normalizeHost(url)
        return host == "googlevideo.com" || host.endsWith(".googlevideo.com")
    }

    fun googleVideoUserAgentForClient(clientName: String?, existingUa: String?): String? {
        val c = clientName?.trim()?.uppercase(Locale.ROOT).orEmpty()
        if (c.isEmpty()) return null
        val cur = existingUa?.trim().orEmpty()
        return when {
            c == "ANDROID_VR" ->
                if (cur.contains("youtube.vr", ignoreCase = true)) cur else ANDROID_VR_YT_UA
            c == "ANDROID_TESTSUITE" ->
                if (cur.contains("com.google.android.youtube/", ignoreCase = true)) cur else ANDROID_TESTSUITE_YT_UA
            c.startsWith("ANDROID") ->
                if (cur.contains("com.google.android.", ignoreCase = true)) cur else ANDROID_YT_UA
            c.startsWith("IOS") ->
                if (cur.contains("com.google.ios.youtube", ignoreCase = true) || cur.contains("CFNetwork", ignoreCase = true)) cur else IOS_YT_UA
            c.startsWith("TVHTML5") ->
                if (cur.contains("Cobalt", ignoreCase = true) || cur.contains("SmartTV", ignoreCase = true)) cur else TVHTML5_YT_UA
            c == "MWEB" ->
                if (cur.contains("Mobile", ignoreCase = true)) cur else PIXEL8_ANDROID14_CHROME128_UA
            c.startsWith("WEB") ->
                if (cur.startsWith("Mozilla/", ignoreCase = true) && !cur.contains("com.google.")) cur else DESKTOP_UA
            else -> null
        }
    }

    fun defaultHeadersForUrl(
        url: String,
        existing: Map<String, String> = emptyMap(),
        cookiesHeader: String? = null
    ): Map<String, String> = buildMap {
        putAll(existing)
        val isGoogleVideo = isGoogleVideoStreamUrl(url)
        if (isGoogleVideo) {
            val clientParam = extractQueryParam(url, "c")?.uppercase(Locale.ROOT)
            val existingUaKey = keys.firstOrNull { it.equals("User-Agent", true) }
            val existingUa = existingUaKey?.let { get(it) }
            val requiredUa = googleVideoUserAgentForClient(clientParam, existingUa)
            if (requiredUa != null) {
                if (existingUaKey != null && existingUaKey != "User-Agent") remove(existingUaKey)
                put("User-Agent", requiredUa)
            } else if (existingUa.isNullOrBlank()) {
                put("User-Agent", ANDROID_VR_YT_UA)
            }
            val isNativeMobileClient = clientParam != null &&
                (clientParam.startsWith("ANDROID") || clientParam.startsWith("IOS"))
            if (isNativeMobileClient) {
                // Native YouTube mobile/VR clients never send webpage Referer/Origin to googlevideo.com
                keys.filter { it.equals("Referer", true) || it.equals("Origin", true) }
                    .toList()
                    .forEach { remove(it) }
            }
            val existingAcceptEnc = keys.firstOrNull { it.equals("Accept-Encoding", true) }
            if (existingAcceptEnc != null) remove(existingAcceptEnc)
            put("Accept-Encoding", "identity")
            if (keys.none { it.equals("Accept", true) }) {
                put("Accept", "*/*")
            }
            return@buildMap
        }

        val isSocial = requiresSocialCdnHeaders(url)
        if (keys.none { it.equals("User-Agent", true) }) {
            put("User-Agent", if (isSocial) PIXEL8_ANDROID14_CHROME128_UA else DESKTOP_UA)
        }
        val ref = defaultRefererForUrl(url)
        if (ref != null && keys.none { it.equals("Referer", true) }) {
            put("Referer", ref)
        }
        if (keys.none { it.equals("Accept", true) }) {
            put("Accept", "*/*")
        }
        if (isSocial && keys.none { it.equals("Accept-Encoding", true) }) {
            put("Accept-Encoding", "identity")
        }
        if (!cookiesHeader.isNullOrBlank() && keys.none { it.equals("Cookie", true) }) {
            put("Cookie", cookiesHeader)
        }
    }

    fun resolveRedirects(
        client: OkHttpClient,
        url: String,
        cookiesHeader: String? = null,
        maxHops: Int = 8
    ): String {
        val noRedirectClient = client.newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
        var current = url.trim()
        var hops = 0
        while (hops < maxHops) {
            val ua = if (requiresSocialCdnHeaders(current)) PIXEL8_ANDROID14_CHROME128_UA else DESKTOP_UA
            val req = Request.Builder()
                .url(current)
                .get()
                .header("User-Agent", ua)
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
                .apply {
                    defaultRefererForUrl(current)?.let { header("Referer", it) }
                    if (!cookiesHeader.isNullOrBlank()) header("Cookie", cookiesHeader)
                }
                .build()
            val next = try {
                noRedirectClient.newCall(req).execute().use { resp ->
                    if (resp.code in 300..399) resp.header("Location") else null
                }
            } catch (_: Throwable) {
                null
            }
            if (next.isNullOrBlank()) break
            val resolved = runCatching { URI(current).resolve(next).toString() }.getOrDefault(next)
            if (resolved == current) break
            current = resolved
            hops++
        }
        return current
    }

    data class HttpTextResponse(
        val statusCode: Int,
        val finalUrl: String,
        val body: String,
        val contentType: String,
        val setCookiesHeader: String? = null
    )

    data class StreamProbeOutcome(
        val reachable: Boolean,
        val statusCode: Int = 0,
        val finalUrl: String = "",
        val contentType: String = "",
        val contentLength: Long = -1L,
        val isHtmlPage: Boolean = false
    ) {
        val isPlayableMedia: Boolean
            get() = reachable && statusCode in 200..299 && !isHtmlPage
    }

    fun mergeCookieStrings(existing: String?, incomingSetCookie: String?): String? {
        val pairs = linkedMapOf<String, String>()
        fun absorb(raw: String?, isSetCookieList: Boolean) {
            if (raw.isNullOrBlank()) return
            val parts = if (isSetCookieList) raw.split('\n', ';') else raw.split(';')
            for (part in parts) {
                val trimmed = part.trim()
                val eq = trimmed.indexOf('=')
                if (eq <= 0) continue
                val key = trimmed.substring(0, eq).trim()
                val valPart = trimmed.substring(eq + 1).trim()
                val lowerKey = key.lowercase(Locale.ROOT)
                if (lowerKey in setOf("path", "domain", "expires", "max-age", "samesite", "secure", "httponly", "priority")) {
                    continue
                }
                if (key.isNotBlank() && valPart.isNotBlank()) {
                    pairs[key] = valPart
                }
            }
        }
        absorb(existing, isSetCookieList = false)
        absorb(incomingSetCookie, isSetCookieList = true)
        if (pairs.isEmpty()) return null
        return pairs.entries.joinToString("; ") { "${it.key}=${it.value}" }
    }

    fun fetchTextWithStatus(
        client: OkHttpClient,
        url: String,
        cookiesHeader: String? = null,
        userAgent: String = DESKTOP_UA,
        extraHeaders: Map<String, String> = emptyMap()
    ): HttpTextResponse? {
        val req = Request.Builder()
            .url(url)
            .get()
            .header("User-Agent", userAgent)
            .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            .header("Accept-Language", "ar,en-US;q=0.9,en;q=0.8")
            .apply {
                if (extraHeaders.keys.none { it.equals("Referer", true) }) {
                    defaultRefererForUrl(url)?.let { header("Referer", it) }
                }
                if (!cookiesHeader.isNullOrBlank()) header("Cookie", cookiesHeader)
                extraHeaders.forEach { (k, v) -> header(k, v) }
            }
            .build()
        return try {
            client.newCall(req).execute().use { resp ->
                val rawSetCookies = resp.headers("Set-Cookie")
                    .mapNotNull { line -> line.substringBefore(';').trim().takeIf { it.contains('=') } }
                    .joinToString("; ")
                    .takeIf { it.isNotBlank() }
                HttpTextResponse(
                    statusCode = resp.code,
                    finalUrl = resp.request.url.toString(),
                    body = resp.body?.string().orEmpty(),
                    contentType = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT),
                    setCookiesHeader = mergeCookieStrings(cookiesHeader, rawSetCookies)
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun probeStreamMedia(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String> = emptyMap()
    ): StreamProbeOutcome {
        if (!url.startsWith("http", ignoreCase = true)) {
            return StreamProbeOutcome(reachable = false)
        }
        val effectiveHeaders = defaultHeadersForUrl(url, headers)
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .get()
                .header("Range", "bytes=0-511")
                .apply {
                    effectiveHeaders.forEach { (k, v) ->
                        if (!k.equals("Range", true)) header(k, v)
                    }
                }
                .build()
            client.newCall(req).execute().use { resp ->
                val cType = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                val rangeTotal = resp.header("Content-Range")?.substringAfter('/')?.toLongOrNull()
                val contentLen = rangeTotal ?: resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val isHtmlByHeader = cType.contains("text/html") || cType.contains("application/xhtml+xml")
                val headBytes = ByteArray(256)
                val readCount = runCatching { resp.body?.byteStream()?.read(headBytes) ?: 0 }.getOrDefault(0)
                val headStr = if (readCount > 0) {
                    String(headBytes, 0, readCount, Charsets.UTF_8).trimStart().lowercase(Locale.ROOT)
                } else ""
                val isHtmlByBody = headStr.startsWith("<!doctype html") ||
                    headStr.startsWith("<html") ||
                    headStr.startsWith("<head") ||
                    headStr.startsWith("<body") ||
                    headStr.startsWith("<?xml")
                StreamProbeOutcome(
                    reachable = true,
                    statusCode = resp.code,
                    finalUrl = resp.request.url.toString(),
                    contentType = cType,
                    contentLength = contentLen,
                    isHtmlPage = isHtmlByHeader || isHtmlByBody
                )
            }
        }.getOrElse {
            StreamProbeOutcome(reachable = false)
        }
    }

    fun probeContentLength(
        client: OkHttpClient,
        url: String,
        headers: Map<String, String> = emptyMap()
    ): Long {
        if (!url.startsWith("http", ignoreCase = true)) return -1L
        val effectiveHeaders = defaultHeadersForUrl(url, headers)
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .apply {
                    effectiveHeaders.forEach { (k, v) -> header(k, v) }
                }
                .build()
            client.newCall(req).execute().use { resp ->
                val cType = resp.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                if (resp.isSuccessful && !cType.contains("text/html")) {
                    resp.header("Content-Length")?.toLongOrNull() ?: -1L
                } else -1L
            }
        }.getOrDefault(-1L)
    }

    fun extractQueryParam(url: String, key: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isBlank()) return null
        return query.split('&').mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == key) {
                runCatching { URLDecoder.decode(pair.substring(idx + 1), "UTF-8") }.getOrNull()
            } else null
        }.firstOrNull()
    }

    fun extractMetaContent(html: String, propertyOrName: String): String? {
        val escaped = Regex.escape(propertyOrName)
        val p1 = Regex("""<meta[^>]+(?:property|name)=["']$escaped["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
        p1.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return decodeHtmlEntities(it) }
        val p2 = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name)=["']$escaped["']""", RegexOption.IGNORE_CASE)
        return p2.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { decodeHtmlEntities(it) }
    }

    fun extractHtmlTitle(html: String): String? {
        val regex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }?.let { decodeHtmlEntities(it) }
    }

    fun extractJsonObjectFromHtml(html: String, marker: String): JSONObject? {
        val startMarker = html.indexOf(marker)
        if (startMarker < 0) return null
        val jsonStart = html.indexOf('{', startMarker + marker.length)
        if (jsonStart < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in jsonStart until html.length) {
            val c = html[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (c == '\\' && inString) {
                escaped = true
                continue
            }
            if (c == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (c == '{') depth++
                else if (c == '}') {
                    depth--
                    if (depth == 0) {
                        val slice = html.substring(jsonStart, i + 1)
                        return runCatching { JSONObject(slice) }.getOrNull()
                    }
                }
            }
        }
        return null
    }

    fun extractScriptJsonById(html: String, id: String): JSONObject? {
        val regex = Regex(
            """<script[^>]+id=["']$id["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val content = regex.find(html)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return runCatching { JSONObject(content) }.getOrNull()
    }

    fun decodeHtmlEntities(input: String): String = input
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("\\u002F", "/")
        .replace("\\/", "/")
        .trim()

    fun isManifestUrl(url: String?): Boolean {
        val lower = url?.lowercase(Locale.ROOT) ?: return false
        return lower.contains(".m3u8") || lower.contains(".mpd") || lower.contains("manifest")
    }

    fun deriveTitleFromUrl(url: String, fallback: String = "وسائط_هوس_الدراسة"): String {
        val segment = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('/')
            .substringBeforeLast('.')
            .replace('-', ' ')
            .replace('_', ' ')
            .trim()
        return segment.takeIf { it.length >= 3 && !it.all { ch -> ch.isDigit() } }?.take(60)
            ?: "${fallback}_${System.currentTimeMillis() % 10000}"
    }

    fun resolveRelativeUrl(baseUrl: String, candidate: String): String =
        runCatching { URI(baseUrl).resolve(candidate).toString() }.getOrDefault(candidate)
}
