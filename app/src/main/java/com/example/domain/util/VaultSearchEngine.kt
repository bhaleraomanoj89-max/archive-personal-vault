package com.example.domain.util

import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import java.net.IDN
import java.net.URI
import java.util.Locale

data class IndexedVaultItem(
    val source: VaultItemWithDetails,
    val titleLower: String,
    val contentLower: String,
    val captionLower: String,
    val collectionNameLower: String,
    val tagNamesLower: List<String>,
    val urlVariantsLower: List<String>,
    val hostVariantsLower: List<String>,
    val typeKeywords: Set<String>
)

object VaultSearchEngine {

    private val whitespaceRegex = Regex("""\s+""")

    private val linkKeywords = setOf("link", "links", "url", "urls", "bookmark", "bookmarks")
    private val imageKeywords = setOf("image", "images", "photo", "photos", "screenshot", "screenshots", "picture", "pictures")
    private val textKeywords = setOf("text", "note", "notes", "memo", "memos")

    fun normalizeQuery(rawQuery: String): String =
        rawQuery.trim().replace(whitespaceRegex, " ")

    fun tokenize(normalizedQuery: String): List<String> {
        if (normalizedQuery.isEmpty()) return emptyList()
        return normalizedQuery
            .lowercase(Locale.ROOT)
            .split(' ')
            .filter { it.isNotEmpty() }
            .distinct()
    }

    fun indexItem(itemWithDetails: VaultItemWithDetails): IndexedVaultItem {
        val item = itemWithDetails.item
        val titleLower = item.title.lowercase(Locale.ROOT)
        val contentLower = item.content.lowercase(Locale.ROOT)
        val captionLower = item.caption.lowercase(Locale.ROOT)
        val collectionNameLower = itemWithDetails.collection?.name?.lowercase(Locale.ROOT).orEmpty()
        val tagNamesLower = itemWithDetails.tags.map { it.name.lowercase(Locale.ROOT) }

        val urlVariants = LinkedHashSet<String>()
        val hostVariants = LinkedHashSet<String>()

        if (item.type == VaultItemType.LINK && item.content.isNotBlank()) {
            val preview = UrlDetector.buildOfflinePreview(item.content, item.title)
            preview.normalizedUrl?.let { norm ->
                addUrlVariants(norm, urlVariants)
                addHostVariants(norm, preview.displayHost, hostVariants)
            }
        } else if (item.type == VaultItemType.TEXT &&
            (item.content.contains("://") || item.content.contains("www.", ignoreCase = true) || item.content.contains('.'))
        ) {
            UrlDetector.extractFirstLink(item.content)?.let { detected ->
                addUrlVariants(detected.normalizedUrl, urlVariants)
                addHostVariants(detected.normalizedUrl, detected.domain, hostVariants)
            }
        }

        val keywords = when (item.type) {
            VaultItemType.LINK -> linkKeywords
            VaultItemType.IMAGE -> imageKeywords
            VaultItemType.TEXT -> textKeywords
        }

        return IndexedVaultItem(
            source = itemWithDetails,
            titleLower = titleLower,
            contentLower = contentLower,
            captionLower = captionLower,
            collectionNameLower = collectionNameLower,
            tagNamesLower = tagNamesLower,
            urlVariantsLower = urlVariants.toList(),
            hostVariantsLower = hostVariants.toList(),
            typeKeywords = keywords
        )
    }

    fun searchIndexed(
        indexedItems: List<IndexedVaultItem>,
        rawQuery: String
    ): List<VaultItemWithDetails> {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.isEmpty()) {
            return indexedItems
                .sortedWith(browseComparator)
                .map { it.source }
        }

        val queryLower = normalized.lowercase(Locale.ROOT)
        val tokens = tokenize(normalized)
        if (tokens.isEmpty()) {
            return indexedItems
                .sortedWith(browseComparator)
                .map { it.source }
        }

        val scored = ArrayList<ScoredItem>(indexedItems.size)
        for (indexed in indexedItems) {
            val score = scoreItem(indexed, queryLower, tokens)
            if (score > 0) {
                scored.add(ScoredItem(indexed.source, score))
            }
        }

        scored.sortWith(scoredComparator)
        return scored.map { it.item }
    }

    fun search(
        items: List<VaultItemWithDetails>,
        rawQuery: String
    ): List<VaultItemWithDetails> {
        val normalized = normalizeQuery(rawQuery)
        if (normalized.isEmpty()) {
            return items.sortedWith(
                Comparator { a, b -> compareBrowseItems(a, b) }
            )
        }
        return searchIndexed(items.map(::indexItem), normalized)
    }

    private fun scoreItem(
        indexed: IndexedVaultItem,
        queryLower: String,
        tokens: List<String>
    ): Int {
        var totalScore = 0
        var allTokensInTitle = true

        for (token in tokens) {
            val isTagQuery = token.startsWith("#") && token.length > 1
            val tagToken = if (isTagQuery) token.substring(1) else token
            val tokenUrlNoWww = token.replace("://www.", "://")

            var tokenMatched = false
            var tokenScore = 0

            val inTitle = indexed.titleLower.contains(token)
            if (inTitle) {
                tokenMatched = true
                tokenScore += 90
                if (isWordBoundaryMatch(indexed.titleLower, token)) {
                    tokenScore += 40
                }
            } else {
                allTokensInTitle = false
            }

            val bestTagMatch = bestTagMatchScore(indexed.tagNamesLower, tagToken, rawToken = token, isTagQuery = isTagQuery)
            if (bestTagMatch > 0) {
                tokenMatched = true
                tokenScore += bestTagMatch
            }

            if (!isTagQuery && indexed.hostVariantsLower.any { it.contains(token) }) {
                tokenMatched = true
                val exactOrPrefix = indexed.hostVariantsLower.any { it == token || it.startsWith("$token.") || it.startsWith(token) }
                tokenScore += if (exactOrPrefix) 95 else 70
            }

            if (!isTagQuery && indexed.collectionNameLower.contains(token)) {
                tokenMatched = true
                tokenScore += if (isWordBoundaryMatch(indexed.collectionNameLower, token)) 75 else 55
            }

            if (indexed.captionLower.contains(token)) {
                tokenMatched = true
                tokenScore += if (isWordBoundaryMatch(indexed.captionLower, token)) 55 else 40
            }

            val matchedUrlVariant = if (!isTagQuery) {
                indexed.urlVariantsLower.firstOrNull { variant ->
                    variant.contains(token) || (tokenUrlNoWww != token && variant.contains(tokenUrlNoWww))
                }
            } else {
                null
            }
            val inContentOrNormalizedUrl = indexed.contentLower.contains(token) || matchedUrlVariant != null
            if (inContentOrNormalizedUrl) {
                tokenMatched = true
                val boundary = isWordBoundaryMatch(indexed.contentLower, token) ||
                    (matchedUrlVariant != null && isWordBoundaryMatch(matchedUrlVariant, tokenUrlNoWww))
                tokenScore += if (boundary) 40 else 30
            }

            if (!isTagQuery && token in indexed.typeKeywords) {
                tokenMatched = true
                tokenScore += 15
            }

            // Multi-word AND rule: every token must match at least one relevant field
            if (!tokenMatched) return 0
            totalScore += tokenScore
        }

        // Full-phrase & exact-field relevance boosts
        when {
            indexed.titleLower == queryLower -> totalScore += 1000
            indexed.titleLower.startsWith(queryLower) -> totalScore += 450
            tokens.size > 1 && indexed.titleLower.contains(queryLower) -> totalScore += 300
        }

        if (tokens.size > 1 && allTokensInTitle) {
            totalScore += 120
        }

        val normalizedQueryTag = queryLower.removePrefix("#")
        if (normalizedQueryTag.isNotEmpty() && indexed.tagNamesLower.any { it == normalizedQueryTag }) {
            totalScore += 340
        }

        if (indexed.hostVariantsLower.any { it == queryLower }) {
            totalScore += 300
        }

        if (indexed.collectionNameLower == queryLower) {
            totalScore += 260
        } else if (tokens.size > 1 && indexed.collectionNameLower.contains(queryLower)) {
            totalScore += 150
        }

        // Small pin preference preserves stronger relevance winners while favoring pinned ties
        if (indexed.source.item.isPinned) {
            totalScore += 20
        }

        return totalScore
    }

    private fun bestTagMatchScore(
        tagNamesLower: List<String>,
        tagToken: String,
        rawToken: String,
        isTagQuery: Boolean
    ): Int {
        var best = 0
        for (tag in tagNamesLower) {
            val score = when {
                tag == tagToken -> if (isTagQuery) 140 else 110
                tag.startsWith(tagToken) -> 95
                tag.contains(tagToken) || (!isTagQuery && tag.contains(rawToken)) -> 75
                else -> 0
            }
            if (score > best) best = score
        }
        return best
    }

    private fun addUrlVariants(
        normalizedUrl: String,
        out: MutableSet<String>
    ) {
        val lower = normalizedUrl.lowercase(Locale.ROOT)
        out.add(lower)
        val noWww = lower.replace("://www.", "://")
        if (noWww != lower) {
            out.add(noWww)
        }
    }

    private fun addHostVariants(
        normalizedUrl: String,
        displayHost: String,
        out: MutableSet<String>
    ) {
        if (displayHost.isNotBlank()) {
            out.add(displayHost.lowercase(Locale.ROOT))
        }
        runCatching {
            val uri = URI(normalizedUrl)
            val asciiHost = uri.host?.lowercase(Locale.ROOT)
            if (!asciiHost.isNullOrBlank()) {
                out.add(asciiHost)
                out.add(asciiHost.removePrefix("www."))
                val unicode = IDN.toUnicode(asciiHost, IDN.ALLOW_UNASSIGNED).lowercase(Locale.ROOT)
                out.add(unicode)
                out.add(unicode.removePrefix("www."))
                if (uri.port > 0) {
                    out.add("$unicode:${uri.port}")
                    out.add("${unicode.removePrefix("www.")}:${uri.port}")
                }
            }
        }
    }

    private fun isWordBoundaryMatch(haystack: String, needle: String): Boolean {
        if (haystack.isEmpty() || needle.isEmpty()) return false
        var searchFrom = 0
        while (true) {
            val index = haystack.indexOf(needle, startIndex = searchFrom)
            if (index < 0) return false
            if (index == 0 || !haystack[index - 1].isLetterOrDigit()) {
                return true
            }
            searchFrom = index + 1
        }
    }

    private data class ScoredItem(
        val item: VaultItemWithDetails,
        val score: Int
    )

    private val browseComparator = Comparator<IndexedVaultItem> { a, b ->
        compareBrowseItems(a.source, b.source)
    }

    private val scoredComparator = Comparator<ScoredItem> { a, b ->
        val scoreCmp = b.score.compareTo(a.score)
        if (scoreCmp != 0) return@Comparator scoreCmp
        val aActivity = maxOf(a.item.item.updatedAt, a.item.item.createdAt)
        val bActivity = maxOf(b.item.item.updatedAt, b.item.item.createdAt)
        val activityCmp = bActivity.compareTo(aActivity)
        if (activityCmp != 0) return@Comparator activityCmp
        val pinnedCmp = b.item.item.isPinned.compareTo(a.item.item.isPinned)
        if (pinnedCmp != 0) return@Comparator pinnedCmp
        val createdCmp = b.item.item.createdAt.compareTo(a.item.item.createdAt)
        if (createdCmp != 0) return@Comparator createdCmp
        b.item.item.id.compareTo(a.item.item.id)
    }

    private fun compareBrowseItems(a: VaultItemWithDetails, b: VaultItemWithDetails): Int {
        val pinnedCmp = b.item.isPinned.compareTo(a.item.isPinned)
        if (pinnedCmp != 0) return pinnedCmp
        val aActivity = maxOf(a.item.updatedAt, a.item.createdAt)
        val bActivity = maxOf(b.item.updatedAt, b.item.createdAt)
        val activityCmp = bActivity.compareTo(aActivity)
        if (activityCmp != 0) return activityCmp
        val createdCmp = b.item.createdAt.compareTo(a.item.createdAt)
        if (createdCmp != 0) return createdCmp
        return b.item.id.compareTo(a.item.id)
    }
}
