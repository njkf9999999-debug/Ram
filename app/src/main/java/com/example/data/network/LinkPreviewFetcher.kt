package com.example.data.network

import android.net.Uri
import android.text.Html
import com.example.data.model.LinkPlatform
import com.example.data.model.LinkPreviewMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object LinkPreviewFetcher {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun normalizeAndValidateUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) return null
        val withScheme = if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            if (trimmed.contains("://") || trimmed.startsWith("javascript:", ignoreCase = true) ||
                trimmed.startsWith("data:", ignoreCase = true) || trimmed.startsWith("file:", ignoreCase = true)
            ) {
                return null
            }
            "https://$trimmed"
        } else {
            trimmed
        }
        return try {
            val uri = URI(withScheme)
            val scheme = uri.scheme?.lowercase() ?: return null
            if (scheme != "http" && scheme != "https") return null
            val host = uri.host?.lowercase() ?: return null
            if (isBlockedHost(host)) return null
            withScheme
        } catch (_: Exception) {
            null
        }
    }

    private fun isBlockedHost(host: String): Boolean {
        if (host == "localhost" || host == "0.0.0.0" || host.endsWith(".local") || host.endsWith(".internal")) {
            return true
        }
        if (host == "127.0.0.1" || host == "::1" || host.startsWith("169.254.") ||
            host.startsWith("10.") || host.startsWith("192.168.")
        ) {
            return true
        }
        if (host.startsWith("172.")) {
            val second = host.split(".").getOrNull(1)?.toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
    }

    private fun isSafeResolvedAddress(host: String): Boolean {
        return try {
            val addresses = InetAddress.getAllByName(host)
            addresses.isNotEmpty() && addresses.none { addr ->
                addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isAnyLocalAddress
            }
        } catch (_: Exception) {
            false
        }
    }

    fun detectPlatform(url: String): LinkPlatform {
        val host = try {
            URI(url).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") -> LinkPlatform.YOUTUBE
            host.contains("instagram.com") -> LinkPlatform.INSTAGRAM
            host.contains("facebook.com") || host.contains("fb.watch") -> LinkPlatform.FACEBOOK
            host.contains("t.me") || host.contains("telegram.me") -> LinkPlatform.TELEGRAM
            host.contains("tiktok.com") -> LinkPlatform.TIKTOK
            host == "x.com" || host.endsWith(".x.com") || host.contains("twitter.com") -> LinkPlatform.X
            host.contains("pinterest.") -> LinkPlatform.PINTEREST
            else -> LinkPlatform.WEBSITE
        }
    }

    fun extractYouTubeVideoId(url: String): String? {
        return try {
            val uri = Uri.parse(url)
            val host = uri.host?.lowercase().orEmpty()
            when {
                host.contains("youtu.be") -> uri.lastPathSegment?.takeIf { it.isNotBlank() }
                host.contains("youtube.com") -> {
                    uri.getQueryParameter("v")?.takeIf { it.isNotBlank() }
                        ?: uri.pathSegments.let { segs ->
                            val idx = segs.indexOfFirst { it == "shorts" || it == "embed" || it == "live" }
                            if (idx >= 0 && idx + 1 < segs.size) segs[idx + 1] else null
                        }
                }
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun fetchPreview(rawUrl: String): Result<LinkPreviewMetadata> = withContext(Dispatchers.IO) {
        val normalized = normalizeAndValidateUrl(rawUrl)
            ?: return@withContext Result.failure(IllegalArgumentException("Invalid or unsafe URL. Only public http/https links are allowed."))

        val host = try {
            URI(normalized).host?.lowercase().orEmpty()
        } catch (_: Exception) {
            ""
        }
        if (host.isBlank() || !isSafeResolvedAddress(host)) {
            return@withContext Result.failure(IllegalArgumentException("URL host could not be safely resolved."))
        }

        val platform = detectPlatform(normalized)

        // Official YouTube oEmbed endpoint (no API key required, returns real title, channel name, thumbnail)
        if (platform == LinkPlatform.YOUTUBE) {
            val ytPreview = fetchYouTubeOEmbed(normalized)
            if (ytPreview != null) {
                return@withContext Result.success(ytPreview)
            }
        }

        // Open Graph metadata extraction for public web pages
        val ogPreview = fetchOpenGraphMetadata(normalized, platform)
        Result.success(ogPreview)
    }

    private fun fetchYouTubeOEmbed(url: String): LinkPreviewMetadata? {
        return try {
            val encoded = URLEncoder.encode(url, "UTF-8")
            val oembedUrl = "https://www.youtube.com/oembed?url=$encoded&format=json"
            val request = Request.Builder()
                .url(oembedUrl)
                .header("User-Agent", "LINKUP-Android/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return null
                val json = JSONObject(body)
                val title = json.optString("title", "").trim()
                val authorName = json.optString("author_name", "").trim()
                val thumbnail = json.optString("thumbnail_url", "").trim()
                val videoId = extractYouTubeVideoId(url)
                val fallbackThumb = if (thumbnail.isBlank() && videoId != null) {
                    "https://img.youtube.com/vi/$videoId/hqdefault.jpg"
                } else {
                    thumbnail
                }
                LinkPreviewMetadata(
                    normalizedUrl = url,
                    platform = LinkPlatform.YOUTUBE,
                    title = title,
                    description = if (authorName.isNotBlank()) "YouTube Channel: $authorName" else "",
                    thumbnailUrl = fallbackThumb,
                    channelName = authorName,
                    channelAvatar = "",
                    metadataFetched = title.isNotBlank() || fallbackThumb.isNotBlank()
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchOpenGraphMetadata(url: String, platform: LinkPlatform): LinkPreviewMetadata {
        return try {
            val request = Request.Builder()
                .url(url)
                .header(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) LINKUP/1.0"
                )
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return emptyPreview(url, platform)
                }
                val contentType = response.header("Content-Type").orEmpty()
                if (!contentType.contains("text/html", ignoreCase = true) && contentType.isNotBlank()) {
                    return emptyPreview(url, platform)
                }
                val rawBytes = response.body?.byteStream()?.use { input ->
                    val buffer = ByteArray(262_144) // Max 256KB HTML read
                    var total = 0
                    while (total < buffer.size) {
                        val read = input.read(buffer, total, buffer.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    String(buffer, 0, total, Charsets.UTF_8)
                }.orEmpty()

                if (rawBytes.isBlank()) return emptyPreview(url, platform)

                val ogTitle = extractMetaContent(rawBytes, "og:title")
                    ?: extractMetaContent(rawBytes, "twitter:title")
                    ?: extractHtmlTitle(rawBytes)
                    ?: ""
                val ogDesc = extractMetaContent(rawBytes, "og:description")
                    ?: extractMetaContent(rawBytes, "twitter:description")
                    ?: extractMetaName(rawBytes, "description")
                    ?: ""
                val rawImage = extractMetaContent(rawBytes, "og:image")
                    ?: extractMetaContent(rawBytes, "twitter:image")
                    ?: ""
                val resolvedImage = resolveImageUrl(url, rawImage)
                val siteName = extractMetaContent(rawBytes, "og:site_name")
                    ?: URI(url).host.orEmpty().removePrefix("www.")

                val fetched = ogTitle.isNotBlank() || ogDesc.isNotBlank() || resolvedImage.isNotBlank()
                LinkPreviewMetadata(
                    normalizedUrl = url,
                    platform = platform,
                    title = decodeHtml(ogTitle).take(280),
                    description = decodeHtml(ogDesc).take(600),
                    thumbnailUrl = resolvedImage,
                    channelName = decodeHtml(siteName).take(120),
                    channelAvatar = "",
                    metadataFetched = fetched
                )
            }
        } catch (_: Exception) {
            emptyPreview(url, platform)
        }
    }

    private fun emptyPreview(url: String, platform: LinkPlatform): LinkPreviewMetadata {
        val host = try {
            URI(url).host.orEmpty().removePrefix("www.")
        } catch (_: Exception) {
            platform.label
        }
        return LinkPreviewMetadata(
            normalizedUrl = url,
            platform = platform,
            title = "",
            description = "",
            thumbnailUrl = "",
            channelName = host,
            channelAvatar = "",
            metadataFetched = false
        )
    }

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val p1 = Regex(
            """<meta[^>]+(?:property|name)\s*=\s*["']${Regex.escape(propertyName)}["'][^>]+content\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        p1.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { return it }

        val p2 = Regex(
            """<meta[^>]+content\s*=\s*["']([^"']+)["'][^>]+(?:property|name)\s*=\s*["']${Regex.escape(propertyName)}["']""",
            RegexOption.IGNORE_CASE
        )
        return p2.find(html)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }
    }

    private fun extractMetaName(html: String, name: String): String? = extractMetaContent(html, name)

    private fun extractHtmlTitle(html: String): String? {
        val regex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return regex.find(html)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    private fun resolveImageUrl(baseUrl: String, imageUrl: String): String {
        if (imageUrl.isBlank()) return ""
        return try {
            val resolved = URI(baseUrl).resolve(imageUrl.trim()).toString()
            normalizeAndValidateUrl(resolved).orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun decodeHtml(input: String): String {
        return Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString().trim()
    }
}
