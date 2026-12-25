package com.example

import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.data.repository.SearchFilter
import com.example.domain.util.VaultSearchEngine
import com.example.ui.viewmodel.SearchUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * JVM unit tests for Phase A4: Offline search coverage, multi-word AND matching,
 * IDN/normalized URL & host matching, relevance scoring, debounce cancellation,
 * and schema preservation.
 */
class SearchUnitTest {

    private val studyCollection = CollectionEntity(id = 10L, name = "Study", description = "Papers and notes")
    private val travelCollection = CollectionEntity(id = 20L, name = "Travel", description = "City guides")

    private val kotlinTag = TagEntity(id = 1L, name = "kotlin", color = "#D6B88C")
    private val uiTag = TagEntity(id = 2L, name = "compose", color = "#8EA89B")
    private val architectureTag = TagEntity(id = 3L, name = "architecture", color = "#8C9DB5")

    @Test
    fun search_matchesMultiWordAcrossTitleNoteTagsAndCollections() {
        val itemA = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 1L,
                type = VaultItemType.TEXT,
                title = "State Management Checklist",
                content = "Use immutable UI models in ViewModel flows",
                caption = "Offline architecture reminder",
                primaryCollectionId = studyCollection.id,
                isPinned = false,
                isOrganized = true,
                createdAt = 100L,
                updatedAt = 100L
            ),
            collection = studyCollection,
            tags = listOf(kotlinTag, uiTag)
        )
        val itemB = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 2L,
                type = VaultItemType.TEXT,
                title = "State Management Checklist",
                content = "Plain note without kotlin or compose",
                caption = "",
                primaryCollectionId = travelCollection.id,
                isPinned = false,
                isOrganized = true,
                createdAt = 200L,
                updatedAt = 200L
            ),
            collection = travelCollection,
            tags = emptyList()
        )

        // Multi-word AND across title + tag + collection ("study checklist #kotlin")
        val results = VaultSearchEngine.search(listOf(itemA, itemB), "  study   checklist   #kotlin ")
        assertEquals(listOf(1L), results.map { it.item.id })

        // Caption + content multi-word query
        val captionMatch = VaultSearchEngine.search(listOf(itemA, itemB), "immutable reminder")
        assertEquals(listOf(1L), captionMatch.map { it.item.id })
    }

    @Test
    fun search_supportsUnicodeAndIdnHostnameEquivalenceAndWwwUrls() {
        val munichLink = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 10L,
                type = VaultItemType.LINK,
                title = "Rathaus Portal",
                content = "https://www.münchen.de/rathaus?lang=de",
                caption = "City transit schedules",
                primaryCollectionId = travelCollection.id,
                isPinned = false,
                isOrganized = true,
                createdAt = 500L,
                updatedAt = 500L
            ),
            collection = travelCollection,
            tags = emptyList()
        )
        val docsLink = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 11L,
                type = VaultItemType.LINK,
                title = "Compose Mental Model",
                content = "https://www.example.com:8443/docs/compose",
                caption = "",
                primaryCollectionId = studyCollection.id,
                isPinned = false,
                isOrganized = true,
                createdAt = 600L,
                updatedAt = 600L
            ),
            collection = studyCollection,
            tags = listOf(uiTag)
        )

        val pool = listOf(munichLink, docsLink)

        // Case-insensitive Unicode match
        assertEquals(listOf(10L), VaultSearchEngine.search(pool, "MÜNCHEN.DE").map { it.item.id })
        // Punycode query matches Unicode IDN saved link
        assertEquals(listOf(10L), VaultSearchEngine.search(pool, "xn--mnchen-3ya.de").map { it.item.id })
        // Bidirectional www / non-www URL matching with port
        assertEquals(
            listOf(11L),
            VaultSearchEngine.search(pool, "https://example.com:8443/docs/compose").map { it.item.id }
        )
    }

    @Test
    fun search_neverMatchesInternalImagePathsOrIdsAndHandlesWildcardSymbolsSafely() {
        val imageItem = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 999L,
                type = VaultItemType.IMAGE,
                title = "Desk Lamp Sketch",
                content = "",
                imagePath = "/data/user/0/com.aistudio.foliovault.kxmzqr/files/vault_images/vault_secret_12345.jpg",
                caption = "Warm brass lighting reference",
                primaryCollectionId = null,
                isPinned = false,
                isOrganized = false,
                createdAt = 1_000L,
                updatedAt = 1_000L
            ),
            collection = null,
            tags = listOf(architectureTag)
        )
        val noteWithPercent = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 1000L,
                type = VaultItemType.TEXT,
                title = "Discount Margin",
                content = "Keep 15% buffer",
                caption = "",
                primaryCollectionId = null,
                isPinned = false,
                isOrganized = false,
                createdAt = 900L,
                updatedAt = 900L
            ),
            collection = null,
            tags = emptyList()
        )

        val pool = listOf(imageItem, noteWithPercent)

        // Internal storage filename / directory path and numeric ID must never leak into search results
        assertTrue(VaultSearchEngine.search(pool, "vault_secret_12345").isEmpty())
        assertTrue(VaultSearchEngine.search(pool, "vault_images").isEmpty())
        assertTrue(VaultSearchEngine.search(pool, "999").isEmpty())

        // Wildcard characters must be treated literally, not as SQL LIKE % / _
        assertEquals(listOf(1000L), VaultSearchEngine.search(pool, "%").map { it.item.id })
        assertTrue(VaultSearchEngine.search(pool, "_").isEmpty())
        assertTrue(VaultSearchEngine.search(pool, "!!!").isEmpty())
        assertTrue(VaultSearchEngine.search(pool, "#").isEmpty())
    }

    @Test
    fun search_matchesExplicitTypeKeywordsWithoutNoisyPartialMatches() {
        val imageItem = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 1L,
                type = VaultItemType.IMAGE,
                title = "Wireframe",
                content = "",
                imagePath = "/tmp/vault_1.png",
                caption = "",
                createdAt = 10L,
                updatedAt = 10L
            )
        )
        val linkItem = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 2L,
                type = VaultItemType.LINK,
                title = "Kotlin Docs",
                content = "https://kotlinlang.org",
                caption = "",
                createdAt = 20L,
                updatedAt = 20L
            )
        )
        val textItem = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 3L,
                type = VaultItemType.TEXT,
                title = "Grocery List",
                content = "Coffee beans",
                caption = "",
                createdAt = 30L,
                updatedAt = 30L
            )
        )
        val pool = listOf(imageItem, linkItem, textItem)

        assertEquals(listOf(1L), VaultSearchEngine.search(pool, "screenshot").map { it.item.id })
        assertEquals(listOf(2L), VaultSearchEngine.search(pool, "link").map { it.item.id })
        assertEquals(listOf(3L), VaultSearchEngine.search(pool, "note").map { it.item.id })

        // Partial prefix "im" should NOT noisily match untitled/unrelated image via keyword "image"
        assertTrue(VaultSearchEngine.search(pool, "im").isEmpty())
    }

    @Test
    fun search_ranksByRelevanceAndBreaksTiesDeterministicallyByRecencyAndPin() {
        val contentOnlyMatchOlder = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 1L,
                type = VaultItemType.TEXT,
                title = "Misc Ideas",
                content = "Read about compose internals later",
                caption = "",
                isPinned = true, // pinned content match should still rank below exact title match
                createdAt = 100L,
                updatedAt = 100L
            )
        )
        val prefixTitleMatch = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 2L,
                type = VaultItemType.TEXT,
                title = "Compose Performance Notes",
                content = "Avoid allocations in draw scope",
                caption = "",
                isPinned = false,
                createdAt = 200L,
                updatedAt = 200L
            )
        )
        val exactTitleMatch = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 3L,
                type = VaultItemType.TEXT,
                title = "Compose",
                content = "Overview",
                caption = "",
                isPinned = false,
                createdAt = 150L,
                updatedAt = 150L
            )
        )

        val ranked = VaultSearchEngine.search(
            listOf(contentOnlyMatchOlder, prefixTitleMatch, exactTitleMatch),
            "compose"
        )
        assertEquals(listOf(3L, 2L, 1L), ranked.map { it.item.id })

        // Repeated blank-query browse sort puts pinned first, then max(updatedAt, createdAt) DESC, then id DESC
        val recentUnpinned = prefixTitleMatch.copy(
            item = prefixTitleMatch.item.copy(id = 20L, createdAt = 200L, updatedAt = 900L, isPinned = false)
        )
        val olderUnpinned = exactTitleMatch.copy(
            item = exactTitleMatch.item.copy(id = 21L, createdAt = 300L, updatedAt = 300L, isPinned = false)
        )
        val browsed = VaultSearchEngine.search(
            listOf(olderUnpinned, recentUnpinned, contentOnlyMatchOlder),
            "   "
        )
        assertEquals(listOf(1L, 20L, 21L), browsed.map { it.item.id })
    }

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    @Test
    fun reactiveSearchPipeline_debouncesAndCancelsSupersededSearches() = runTest {
        val item1 = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 1L,
                type = VaultItemType.TEXT,
                title = "Kotlin Coroutines",
                content = "Structured concurrency",
                primaryCollectionId = studyCollection.id,
                createdAt = 100L,
                updatedAt = 100L
            ),
            collection = studyCollection,
            tags = listOf(kotlinTag)
        )
        val item2 = VaultItemWithDetails(
            item = VaultItemEntity(
                id = 2L,
                type = VaultItemType.LINK,
                title = "Kotlin Multiplatform",
                content = "https://kotlinlang.org",
                primaryCollectionId = travelCollection.id,
                createdAt = 200L,
                updatedAt = 200L
            ),
            collection = travelCollection,
            tags = listOf(kotlinTag)
        )

        val queryFlow = MutableStateFlow("")
        val filterFlow = MutableStateFlow(SearchFilter.ALL)
        val collectionIdFlow = MutableStateFlow<Long?>(null)
        val pool = listOf(item1, item2)
        val evaluatedQueries = mutableListOf<String>()
        var latestResults: List<Long> = emptyList()

        val collectorJob = launch {
            combine(
                filterFlow,
                collectionIdFlow
            ) { filter, colId ->
                pool.filter { details ->
                    (filter == SearchFilter.ALL || (filter == SearchFilter.TEXT && details.item.type == VaultItemType.TEXT)) &&
                        (colId == null || details.item.primaryCollectionId == colId)
                }.map(VaultSearchEngine::indexItem)
            }.combine(
                queryFlow
                    .map { VaultSearchEngine.normalizeQuery(it) }
                    .distinctUntilChanged()
                    .debounce { q -> if (q.isEmpty()) 0L else 160L }
            ) { indexed, q -> indexed to q }
                .mapLatest { (indexed, q) ->
                    if (q.isNotEmpty()) {
                        evaluatedQueries.add(q)
                        delay(50L)
                    }
                    VaultSearchEngine.searchIndexed(indexed, q).map { it.item.id }
                }
                .collect { ids ->
                    latestResults = ids
                }
        }

        // Rapid keystrokes before debounce window expires should be dropped without running scoring
        queryFlow.value = "k"
        advanceTimeBy(40L)
        queryFlow.value = "ko"
        advanceTimeBy(40L)
        queryFlow.value = "kotlin coroutines"
        advanceUntilIdle()

        assertEquals(listOf("kotlin coroutines"), evaluatedQueries)
        assertEquals(listOf(1L), latestResults)

        // Combining filter + collection clears down accurately
        queryFlow.value = ""
        collectionIdFlow.value = travelCollection.id
        advanceUntilIdle()
        assertEquals(listOf(2L), latestResults)

        collectorJob.cancel()
    }

    @Test
    fun searchUiState_tracksActiveFiltersAndFilterKeysConsistently() {
        val defaultState = SearchUiState()
        org.junit.Assert.assertFalse(defaultState.hasActiveFilters)

        assertTrue(defaultState.copy(activeFilter = SearchFilter.PINNED).hasActiveFilters)
        assertTrue(defaultState.copy(selectedCollectionId = 10L).hasActiveFilters)
        assertTrue(defaultState.copy(selectedTagId = 2L).hasActiveFilters)
        assertEquals(
            listOf("ALL", "UNSORTED", "LINKS", "IMAGES", "TEXT", "PINNED"),
            SearchFilter.entries.map { it.key }
        )
    }
}
