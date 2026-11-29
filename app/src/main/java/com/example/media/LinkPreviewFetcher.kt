package com.example.media

import com.example.data.model.LinkPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

object LinkPreviewFetcher {
    private const val CONNECT_TIMEOUT_MS = 4500
    private const val READ_TIMEOUT_MS = 4500
    private const val MAX_REDIRECTS = 3
    private const val MAX_HTML_BYTES = 98_304
    private const val MAX_CACHE_ENTRIES = 60

    private val urlRegex = Regex(
        """((?:https?://|www\.)[^\s<>"'{}|\\^\[\]`]+)""",
        RegexOption.IGNORE_CASE
    )

    private val metaTagRegex = Regex(
        """<meta\s+[^>]*>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val titleTagRegex = Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
    )
    private val attrRegex = Regex(
        """([a-zA-Z0-9_:-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s>]+))"""
    )

    private val cache = ConcurrentHashMap<String, LinkPreview>()

    fun extractFirstUrl(text: String): String? {
        val match = urlRegex.find(text) ?: return null
        val cleaned = match.value
            .trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '>', '"', '\'', '،', '؛')
        if (cleaned.isBlank()) return null
        val normalized = if (cleaned.startsWith("www.", ignoreCase = true)) {
            "https://$cleaned"
        } else {
            cleaned
        }
        return if (hasValidHttpSyntax(normalized)) normalized.take(1000) else null
    }

    fun hasValidHttpSyntax(rawUrl: String): Boolean {
        return try {
            val uri = URI(rawUrl.trim())
            val scheme = uri.scheme?.lowercase()
            val host = uri.host?.lowercase()
            (scheme == "http" || scheme == "https") &&
                !host.isNullOrBlank() &&
                host.contains('.') &&
                host != "localhost" &&
                !host.endsWith(".local") &&
                !host.endsWith(".internal")
        } catch (_: Exception) {
            false
        }
    }

    private fun isSafePublicHost(rawUrl: String): Boolean {
        if (!hasValidHttpSyntax(rawUrl)) return false
        return try {
            val host = URI(rawUrl).host ?: return false
            val addresses = InetAddress.getAllByName(host)
            if (addresses.isEmpty()) return false
            addresses.all { addr ->
                !addr.isAnyLocalAddress &&
                    !addr.isLoopbackAddress &&
                    !addr.isLinkLocalAddress &&
                    !addr.isSiteLocalAddress &&
                    !addr.isMulticastAddress &&
                    !isPrivateOrSpecialIpv4(addr)
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun isPrivateOrSpecialIpv4(addr: InetAddress): Boolean {
        if (addr !is Inet4Address) return false
        val b = addr.address
        val first = b[0].toInt() and 0xFF
        val second = b[1].toInt() and 0xFF
        return first == 0 || // 0.0.0.0/8
            first == 10 || // 10.0.0.0/8
            first == 127 || // 127.0.0.0/8
            (first == 100 && second in 64..127) || // CGNAT 100.64.0.0/10
            (first == 169 && second == 254) || // Link-local 169.254.0.0/16
            (first == 172 && second in 16..31) || // Private 172.16.0.0/12
            (first == 192 && second == 168) // Private 192.168.0.0/16
    }

    suspend fun fetchPreview(rawUrl: String): LinkPreview? = withContext(Dispatchers.IO) {
        val targetUrl = extractFirstUrl(rawUrl) ?: return@withContext null
        cache[targetUrl]?.let { return@withContext it }

        try {
            if (!isSafePublicHost(targetUrl)) return@withContext null

            var currentUrl = targetUrl
            var connection: HttpURLConnection? = null
            var redirects = 0

            while (redirects <= MAX_REDIRECTS) {
                val urlObj = URL(currentUrl)
                val conn = (urlObj.openConnection() as? HttpURLConnection) ?: return@withContext null
                conn.instanceFollowRedirects = false
                conn.connectTimeout = CONNECT_TIMEOUT_MS
                conn.readTimeout = READ_TIMEOUT_MS
                conn.requestMethod = "GET"
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) RawjChat/1.0"
                )
                conn.setRequestProperty("Accept", "text/html,application/xhtml+xml,image/*;q=0.8")
                conn.connect()

                val code = conn.responseCode
                if (code in 300..399) {
                    val location = conn.getHeaderField("Location")?.trim()
                    conn.disconnect()
                    if (location.isNullOrBlank()) return@withContext null
                    val nextUrl = URI(currentUrl).resolve(location).toString()
                    if (!isSafePublicHost(nextUrl)) return@withContext null
                    currentUrl = nextUrl
                    redirects++
                    continue
                }

                connection = conn
                break
            }

            val activeConn = connection ?: return@withContext null
            try {
                val code = activeConn.responseCode
                if (code !in 200..299) return@withContext null

                val domain = (URI(currentUrl).host ?: "")
                    .lowercase()
                    .removePrefix("www.")
                    .take(120)
                if (domain.isBlank()) return@withContext null

                val contentType = activeConn.contentType.orEmpty().lowercase()
                if (contentType.startsWith("image/")) {
                    val imgPreview = LinkPreview(
                        url = targetUrl,
                        title = domain,
                        description = "",
                        imageUrl = currentUrl.take(1000),
                        domain = domain
                    )
                    putCache(targetUrl, imgPreview)
                    return@withContext imgPreview
                }

                if (contentType.isNotBlank() &&
                    !contentType.contains("text/html") &&
                    !contentType.contains("application/xhtml")
                ) {
                    return@withContext null
                }

                val html = readBoundedText(activeConn)
                val parsed = parseHtmlMetadata(
                    html = html,
                    originalUrl = targetUrl,
                    resolvedBaseUrl = currentUrl,
                    domain = domain
                )
                if (parsed != null) {
                    putCache(targetUrl, parsed)
                }
                parsed
            } finally {
                activeConn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun readBoundedText(conn: HttpURLConnection): String {
        val stream = conn.inputStream ?: return ""
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        stream.use { input ->
            while (total < MAX_HTML_BYTES) {
                val toRead = minOf(buffer.size, MAX_HTML_BYTES - total)
                val read = input.read(buffer, 0, toRead)
                if (read <= 0) break
                out.write(buffer, 0, read)
                total += read
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun parseHtmlMetadata(
        html: String,
        originalUrl: String,
        resolvedBaseUrl: String,
        domain: String
    ): LinkPreview? {
        if (html.isBlank()) return null

        val metaMap = mutableMapOf<String, String>()
        metaTagRegex.findAll(html).forEach { tagMatch ->
            val attrs = mutableMapOf<String, String>()
            attrRegex.findAll(tagMatch.value).forEach { attrMatch ->
                val key = attrMatch.groupValues[1].lowercase()
                val value = attrMatch.groupValues[2]
                    .ifEmpty { attrMatch.groupValues[3] }
                    .ifEmpty { attrMatch.groupValues[4] }
                attrs[key] = value
            }
            val metaKey = (attrs["property"] ?: attrs["name"] ?: attrs["itemprop"])
                ?.trim()
                ?.lowercase()
            val content = attrs["content"]?.trim()
            if (!metaKey.isNullOrBlank() && !content.isNullOrBlank() && metaKey !in metaMap) {
                metaMap[metaKey] = decodeHtmlEntities(content)
            }
        }

        val fallbackTitle = titleTagRegex.find(html)?.groupValues?.getOrNull(1)
            ?.let { decodeHtmlEntities(it.replace(Regex("\\s+"), " ").trim()) }
            .orEmpty()

        val title = (
            metaMap["og:title"]
                ?: metaMap["twitter:title"]
                ?: fallbackTitle
            ).trim().ifBlank { domain }.take(200)

        val description = (
            metaMap["og:description"]
                ?: metaMap["twitter:description"]
                ?: metaMap["description"]
                ?: ""
            ).trim().replace(Regex("\\s+"), " ").take(400)

        val rawImage = (
            metaMap["og:image:secure_url"]
                ?: metaMap["og:image"]
                ?: metaMap["twitter:image"]
                ?: metaMap["twitter:image:src"]
                ?: ""
            ).trim()

        val resolvedImage = resolveSafeImageUrl(resolvedBaseUrl, rawImage)

        return LinkPreview(
            url = originalUrl.take(1000),
            title = title,
            description = description,
            imageUrl = resolvedImage,
            domain = domain
        )
    }

    private fun resolveSafeImageUrl(baseUrl: String, rawImage: String): String {
        if (rawImage.isBlank()) return ""
        return try {
            val resolved = URI(baseUrl).resolve(rawImage).toString().trim()
            if (isSafePublicHost(resolved)) resolved.take(1000) else ""
        } catch (_: Exception) {
            ""
        }
    }

    private fun decodeHtmlEntities(input: String): String {
        var out = input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        out = Regex("""&#(\d+);""").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
        out = Regex("""&#x([0-9a-fA-F]+);""").replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && code in 32..0x10FFFF) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
        return out
    }

    private fun putCache(url: String, preview: LinkPreview) {
        if (cache.size >= MAX_CACHE_ENTRIES) {
            cache.keys.firstOrNull()?.let { cache.remove(it) }
        }
        cache[url] = preview
    }
}
