package com.example.domain.util

import java.net.IDN
import java.net.URI
import java.net.URLDecoder
import java.util.Locale

data class DetectedLink(
    val url: String,
    val domain: String,
    val surroundingText: String,
    val normalizedUrl: String = url
)

data class OfflineLinkPreview(
    val rawUrl: String,
    val normalizedUrl: String?,
    val displayHost: String,
    val displayTitle: String,
    val displayPath: String?,
    val isValid: Boolean,
    val compactPath: String? = displayPath,
    val compactDisplayUrl: String = if (displayHost.isNotBlank()) {
        displayHost + compactPath.orEmpty()
    } else {
        rawUrl.trim().take(80)
    }
)

object UrlDetector {

    private val candidateUrlRegex = Regex(
        pattern = """(?iu)(?:https?://[^\s<>"'\u00AB\u00BB]+|(?:www\.|[A-Za-z0-9\p{L}](?:[A-Za-z0-9\p{L}-]{0,61}[A-Za-z0-9\p{L}])?\.)+[A-Za-z\p{L}]{2,63}(?::\d{1,5})?(?:[/?#][^\s<>"'\u00AB\u00BB]*)?)"""
    )

    private val schemeAuthorityRegex = Regex(
        pattern = """^(?i)(https?)://([^/?#]+)(.*)$"""
    )

    private val ipv4Regex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    private val trailingPunctuation = charArrayOf(
        '.', ',', ';', ':', '!', '?', '\'', '"', '\u201D', '\u2019', '\u00BB', '\\'
    )

    // File extensions that commonly appear inside notes and should NOT be misclassified
    // as standalone schemeless web domains.
    private val localFileExtensions = setOf(
        "txt", "md", "markdown", "kt", "kts", "java", "py", "js", "jsx", "ts", "tsx",
        "json", "xml", "yml", "yaml", "toml", "ini", "cfg", "conf", "env",
        "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "svg", "ico",
        "pdf", "zip", "tar", "gz", "rar", "7z", "apk", "aab", "exe", "dmg", "iso",
        "csv", "tsv", "log", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
        "mp3", "wav", "ogg", "flac", "mp4", "mov", "avi", "mkv", "webm",
        "html", "htm", "css", "scss", "sql", "db", "sqlite", "c", "cpp", "h", "hpp"
    )

    // High-confidence standalone TLDs for bare domain.tld without www./path/query/port.
    private val commonBareTlds = setOf(
        "com", "org", "net", "edu", "gov", "mil", "int",
        "io", "dev", "app", "ai", "co", "me", "info", "biz", "xyz",
        "tech", "cloud", "blog", "news", "shop", "store", "design", "studio",
        "wiki", "tv", "fm", "gg", "ly", "to", "cc", "sh", "rs", "so",
        "us", "uk", "de", "fr", "jp", "cn", "in", "ca", "au", "eu",
        "nl", "es", "it", "br", "kr", "se", "ch", "at", "pl", "be",
        "no", "dk", "fi", "ie", "nz", "sg", "hk", "tw", "mx", "za"
    )

    fun extractFirstLink(rawText: String): DetectedLink? {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return null

        for (match in candidateUrlRegex.findAll(trimmed)) {
            val rawToken = match.value
            val hasExplicitScheme = rawToken.startsWith("http://", ignoreCase = true) ||
                rawToken.startsWith("https://", ignoreCase = true)

            if (!hasExplicitScheme && isEmbeddedInNonUrlToken(trimmed, match.range.first)) {
                continue
            }

            val cleanedUrl = trimTrailingUrlPunctuation(rawToken)
            if (!isCandidateValidForExtraction(cleanedUrl, hasExplicitScheme)) {
                continue
            }

            val normalized = normalizeUrl(cleanedUrl) ?: continue
            val domain = extractDomain(normalized) ?: continue

            val trailingSpanTrimmed = rawToken.length - cleanedUrl.length
            val urlEndExclusive = match.range.last + 1 - trailingSpanTrimmed
            val rawSuffix = trimmed.substring(urlEndExclusive)
            // Preserve sentence whitespace naturally and avoid leaving orphaned sentence periods
            // right after a link when nothing follows them.
            val cleanSuffix = rawSuffix.trimStart().let { after ->
                if (after.length == 1 && after[0] in charArrayOf('.', ',', ';', '!', '?')) "" else after
            }

            val prefix = trimmed.substring(0, match.range.first)
            val needsSeparator = prefix.isNotEmpty() && !prefix.last().isWhitespace() &&
                cleanSuffix.isNotEmpty() && !cleanSuffix.first().isWhitespace()
            val remaining = buildString {
                append(prefix)
                if (needsSeparator) append(' ')
                append(cleanSuffix)
            }
                .replace(Regex("""[ \t]+"""), " ")
                .replace(Regex("""[ \t]+\n"""), "\n")
                .replace(Regex("""\n[ \t]+"""), "\n")
                .trim()

            return DetectedLink(
                url = cleanedUrl,
                domain = domain,
                surroundingText = remaining,
                normalizedUrl = normalized
            )
        }

        return null
    }

    /**
     * Strict validation for explicit http:// or https:// URLs.
     */
    fun isValidHttpUrl(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return false
        val hasExplicitScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (!hasExplicitScheme) return false
        return parseUrlParts(trimmed) != null
    }

    /**
     * Validation supporting both explicit http(s):// URLs and clean schemeless web URLs (e.g. www.example.com).
     */
    fun isValidWebUrl(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return false
        val hasExplicitScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (!hasExplicitScheme && hasNonHttpSchemeOrAtInAuthority(trimmed)) return false
        return isCandidateValidForExtraction(trimmed, hasExplicitScheme) &&
            parseUrlParts(if (hasExplicitScheme) trimmed else "https://$trimmed") != null
    }

    /**
     * Normalizes explicit or schemeless web URLs for offline preview retrieval and browser opening.
     * Lowercases scheme & host, encodes IDN host cleanly via Punycode when needed, and preserves
     * port, path, query parameters, and fragments intact.
     */
    fun normalizeUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any(Char::isWhitespace)) return null
        val hasExplicitScheme = trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        if (!hasExplicitScheme && hasNonHttpSchemeOrAtInAuthority(trimmed)) return null

        val withScheme = if (hasExplicitScheme) trimmed else "https://$trimmed"
        val parts = parseUrlParts(withScheme) ?: return null
        val portSuffix = parts.port?.let { ":$it" }.orEmpty()
        return "${parts.scheme}://${parts.asciiHost}$portSuffix${parts.suffix}"
    }

    private fun hasNonHttpSchemeOrAtInAuthority(candidate: String): Boolean {
        val authorityPrefix = candidate.substringBefore('/').substringBefore('?').substringBefore('#')
        if (authorityPrefix.contains('@')) return true
        val colonIdx = authorityPrefix.indexOf(':')
        if (colonIdx >= 0) {
            val beforeColon = authorityPrefix.substring(0, colonIdx)
            val afterColon = authorityPrefix.substring(colonIdx + 1)
            val validNumericPort = afterColon.isNotEmpty() && afterColon.all(Char::isDigit)
            if (!validNumericPort || (!beforeColon.contains('.') && !beforeColon.equals("localhost", ignoreCase = true))) {
                return true
            }
        }
        return false
    }

    fun extractDomain(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return null
        val normalized = normalizeUrl(trimmed) ?: return null
        val parts = parseUrlParts(normalized) ?: return null
        return parts.unicodeHost.removePrefix("www.").lowercase(Locale.US)
    }

    fun deriveReadableTitle(url: String): String {
        val normalized = normalizeUrl(url) ?: return url.trim().ifBlank { "Saved Link" }
        val parts = parseUrlParts(normalized) ?: return url
        val displayHost = parts.unicodeHost.removePrefix("www.").lowercase(Locale.US)

        val pathOnly = parts.suffix
            .substringBefore('#')
            .substringBefore('?')

        val rawSegment = pathOnly
            .split('/')
            .lastOrNull { it.isNotBlank() }

        val cleanedSegment = rawSegment
            ?.let { seg -> runCatching { URLDecoder.decode(seg, "UTF-8") }.getOrDefault(seg) }
            ?.substringBeforeLast('.')
            ?.replace('-', ' ')
            ?.replace('_', ' ')
            ?.replace(Regex("""\s+"""), " ")
            ?.trim()
            ?.takeIf { it.length >= 3 && !it.all(Char::isDigit) }

        return if (!cleanedSegment.isNullOrBlank()) {
            cleanedSegment.replaceFirstChar { ch ->
                if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
            }
        } else {
            displayHost
        }
    }

    fun buildOfflinePreview(rawUrl: String, storedTitle: String = ""): OfflineLinkPreview {
        val cleanRaw = rawUrl.trim()
        val normalized = normalizeUrl(cleanRaw)
        if (normalized == null) {
            val truncatedRaw = truncateWithEllipsis(cleanRaw, maxLength = 72)
            return OfflineLinkPreview(
                rawUrl = cleanRaw,
                normalizedUrl = null,
                displayHost = "",
                displayTitle = storedTitle.trim().ifBlank {
                    truncatedRaw.ifBlank { "Saved Link" }
                },
                displayPath = null,
                isValid = false,
                compactPath = null,
                compactDisplayUrl = truncatedRaw
            )
        }

        val parts = parseUrlParts(normalized)
        val baseHost = parts?.unicodeHost?.removePrefix("www.")?.lowercase(Locale.US).orEmpty()
        val displayHost = if (parts?.port != null && !isDefaultPort(parts.scheme, parts.port)) {
            "$baseHost:${parts.port}"
        } else {
            baseHost
        }

        val pathSummary = parts?.suffix
            ?.substringBefore('#')
            ?.substringBefore('?')
            ?.takeIf { it.isNotBlank() && it != "/" }

        val compactPath = formatCompactPath(pathSummary)
        val compactDisplayUrl = if (compactPath != null) {
            "$displayHost$compactPath"
        } else {
            displayHost
        }

        val resolvedTitle = storedTitle.trim().ifBlank {
            deriveReadableTitle(normalized).ifBlank { displayHost }
        }

        return OfflineLinkPreview(
            rawUrl = cleanRaw,
            normalizedUrl = normalized,
            displayHost = displayHost,
            displayTitle = resolvedTitle,
            displayPath = pathSummary,
            isValid = true,
            compactPath = compactPath,
            compactDisplayUrl = compactDisplayUrl
        )
    }

    private fun formatCompactPath(rawPath: String?, maxLength: Int = 44): String? {
        if (rawPath.isNullOrBlank() || rawPath == "/") return null
        val decoded = runCatching { URLDecoder.decode(rawPath, "UTF-8") }
            .getOrDefault(rawPath)
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trimEnd('/')
        if (decoded.isBlank() || decoded == "/") return null
        val ensuredLeadingSlash = if (decoded.startsWith('/')) decoded else "/$decoded"
        if (ensuredLeadingSlash.length <= maxLength) return ensuredLeadingSlash

        val segments = ensuredLeadingSlash.split('/').filter { it.isNotBlank() }
        if (segments.size >= 3) {
            val middleTruncated = "/${segments.first()}/…/${segments.last()}"
            if (middleTruncated.length <= maxLength) {
                return middleTruncated
            }
        }
        return truncateWithEllipsis(ensuredLeadingSlash, maxLength)
    }

    private fun truncateWithEllipsis(text: String, maxLength: Int): String {
        if (text.length <= maxLength) return text
        if (maxLength <= 1) return "…"
        return text.take(maxLength - 1).trimEnd() + "…"
    }

    private fun isDefaultPort(scheme: String, port: Int): Boolean =
        (scheme == "http" && port == 80) || (scheme == "https" && port == 443)

    private fun isEmbeddedInNonUrlToken(fullText: String, startIndex: Int): Boolean {
        if (startIndex <= 0) return false
        val prevChar = fullText[startIndex - 1]
        return prevChar == '@' ||
            prevChar == '/' ||
            prevChar == '\\' ||
            prevChar.isLetterOrDigit() ||
            prevChar == '_' ||
            prevChar == '-'
    }

    private fun trimTrailingUrlPunctuation(token: String): String {
        var result = token
        while (result.isNotEmpty()) {
            val last = result.last()
            when {
                last in trailingPunctuation -> {
                    result = result.dropLast(1)
                }
                last == ')' && result.count { it == ')' } > result.count { it == '(' } -> {
                    result = result.dropLast(1)
                }
                last == ']' && result.count { it == ']' } > result.count { it == '[' } -> {
                    result = result.dropLast(1)
                }
                last == '}' && result.count { it == '}' } > result.count { it == '{' } -> {
                    result = result.dropLast(1)
                }
                else -> return result
            }
        }
        return result
    }

    private fun isCandidateValidForExtraction(candidate: String, hasExplicitScheme: Boolean): Boolean {
        val withScheme = if (hasExplicitScheme) candidate else "https://$candidate"
        val parts = parseUrlParts(withScheme) ?: return false

        if (hasExplicitScheme) return true

        // Schemeless URL filtering to prevent false positives on ordinary prose & filenames:
        val host = parts.unicodeHost.lowercase(Locale.US)
        if (host == "localhost" || ipv4Regex.matches(host)) {
            return parts.port != null || (parts.suffix.isNotEmpty() && parts.suffix.startsWith('/'))
        }

        val labels = host.split('.')
        if (labels.size < 2) return false
        val tld = labels.last()
        if (tld in localFileExtensions) return false

        val startsWithWww = host.startsWith("www.")
        val hasStructuralHint = parts.port != null || parts.suffix.isNotEmpty()
        if (startsWithWww || hasStructuralHint) {
            // Avoid accidentally matching missing spaces after periods like "Mr.Smith/foo" when capitalized
            val rawAuthority = candidate.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
            val rawTld = rawAuthority.substringAfterLast('.', "")
            val hasMixedSentenceCaseTld = rawTld.any(Char::isUpperCase) && rawTld.any(Char::isLowerCase)
            return !hasMixedSentenceCaseTld
        }

        // Bare host.tld (no scheme, no www., no path/query/port): require multi-subdomain or well-known TLD
        val rawTld = candidate.substringAfterLast('.', "")
        val hasMixedSentenceCaseTld = rawTld.any(Char::isUpperCase) && rawTld.any(Char::isLowerCase)
        if (hasMixedSentenceCaseTld) return false

        return tld in commonBareTlds || labels.size >= 3
    }

    private data class ParsedUrlParts(
        val scheme: String,
        val asciiHost: String,
        val unicodeHost: String,
        val port: Int?,
        val suffix: String
    )

    private fun parseUrlParts(fullUrl: String): ParsedUrlParts? {
        val match = schemeAuthorityRegex.matchEntire(fullUrl) ?: return null
        val scheme = match.groupValues[1].lowercase(Locale.US)
        val rawAuthority = match.groupValues[2]
        val suffix = match.groupValues[3]

        if (rawAuthority.isEmpty()) return null
        // Strip optional userinfo safely if present (reject empty host after '@')
        val hostPort = rawAuthority.substringAfterLast('@')
        if (hostPort.isEmpty() || hostPort.startsWith('[') || hostPort.endsWith(']')) {
            // IPv6 literals aren't part of our mobile note-capture host target unless valid URI;
            // keep host parsing clean and safe
            return null
        }

        val colonIndex = hostPort.lastIndexOf(':')
        val rawHost: String
        val port: Int?
        if (colonIndex >= 0) {
            rawHost = hostPort.substring(0, colonIndex)
            val portStr = hostPort.substring(colonIndex + 1)
            if (portStr.isEmpty() || !portStr.all(Char::isDigit)) return null
            val parsedPort = portStr.toIntOrNull() ?: return null
            if (parsedPort !in 1..65535) return null
            port = parsedPort
        } else {
            rawHost = hostPort
            port = null
        }

        if (rawHost.isBlank() || rawHost.startsWith('.') || rawHost.endsWith('.') || rawHost.contains("..")) {
            return null
        }

        val asciiHost = try {
            IDN.toASCII(rawHost, IDN.ALLOW_UNASSIGNED).lowercase(Locale.US)
        } catch (_: Exception) {
            return null
        }

        if (!isValidHost(asciiHost, allowLocalhost = true)) return null

        val unicodeHost = try {
            IDN.toUnicode(asciiHost, IDN.ALLOW_UNASSIGNED).lowercase(Locale.US)
        } catch (_: Exception) {
            asciiHost
        }

        // Verify suffix structure cleanly (must start with /, ?, or # if non-empty and contain no whitespace/HTML delimiters)
        if (suffix.isNotEmpty() && suffix[0] !in charArrayOf('/', '?', '#')) {
            return null
        }
        if (suffix.any { it.isWhitespace() || it == '<' || it == '>' || it == '"' }) {
            return null
        }

        return ParsedUrlParts(
            scheme = scheme,
            asciiHost = asciiHost,
            unicodeHost = unicodeHost,
            port = port,
            suffix = suffix
        )
    }

    private fun isValidHost(asciiHost: String, allowLocalhost: Boolean): Boolean {
        if (asciiHost.length > 253) return false
        if (allowLocalhost && asciiHost == "localhost") return true

        val ipMatch = ipv4Regex.matchEntire(asciiHost)
        if (ipMatch != null) {
            return ipMatch.groupValues.drop(1).all { octet ->
                val value = octet.toIntOrNull() ?: return@all false
                value in 0..255
            }
        }

        val labels = asciiHost.split('.')
        if (labels.size < 2) return false

        for (label in labels) {
            if (label.isEmpty() || label.length > 63) return false
            if (label.startsWith('-') || label.endsWith('-')) return false
            if (!label.all { ch -> ch in 'a'..'z' || ch in '0'..'9' || ch == '-' }) {
                return false
            }
        }

        val tld = labels.last()
        val isPunycodeTld = tld.startsWith("xn--") && tld.length > 4
        val isAlphaTld = tld.length >= 2 && tld.all { it in 'a'..'z' }
        return isPunycodeTld || isAlphaTld
    }
}
