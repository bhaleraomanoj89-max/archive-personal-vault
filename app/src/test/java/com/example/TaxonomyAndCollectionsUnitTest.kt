package com.example

import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.TagWithCount
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.domain.util.TaxonomySortOrder
import com.example.domain.util.UnsortedFilter
import com.example.domain.util.VaultTaxonomyHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * JVM unit tests for Phase B2: Collection and tag normalization, Unicode-safe duplicate
 * detection, taxonomy filtering/sorting, and scoped detail-screen item type filtering.
 */
class TaxonomyAndCollectionsUnitTest {

    private fun makeItem(
        id: Long,
        type: VaultItemType,
        createdAt: Long,
        isPinned: Boolean = false
    ) = VaultItemWithDetails(
        item = VaultItemEntity(
            id = id,
            type = type,
            title = "Item $id",
            content = "Content $id",
            isPinned = isPinned,
            isOrganized = true,
            createdAt = createdAt,
            updatedAt = createdAt
        )
    )

    @Test
    fun normalization_trimsCollapsesSpacesAndStripsHashForTags() {
        assertEquals(
            "Design Systems",
            VaultTaxonomyHelper.normalizeCollectionName("   Design   Systems\n ")
        )
        assertEquals(
            "ui inspiration",
            VaultTaxonomyHelper.normalizeTagName("  ###  ui   inspiration  ")
        )
        assertEquals("", VaultTaxonomyHelper.normalizeTagName("  ##   "))
    }

    @Test
    fun duplicateDetection_handlesUnicodeCaseAndSelfExclusion() {
        val collections = listOf(
            CollectionEntity(1L, "Café Notes", ""),
            CollectionEntity(2L, "Design Systems", "")
        )
        assertEquals(
            1L,
            VaultTaxonomyHelper.findDuplicateCollection("  café   notes ", collections)?.id
        )
        assertNull(
            VaultTaxonomyHelper.findDuplicateCollection(
                candidateName = "café notes",
                existing = collections,
                excludingId = 1L
            )
        )

        val tags = listOf(
            TagEntity(10L, "Café", "#D6B88C"),
            TagEntity(11L, "Research", "#8CB396")
        )
        assertEquals(
            10L,
            VaultTaxonomyHelper.findDuplicateTag("#café", tags)?.id
        )
        assertNull(
            VaultTaxonomyHelper.findDuplicateTag(
                candidateName = "#CAFÉ",
                existing = tags,
                excludingId = 10L
            )
        )
    }

    @Test
    fun filterAndSortCollections_matchesNameAndDescriptionWithSortModes() {
        val entries = listOf(
            CollectionWithCount(CollectionEntity(1L, "Zebra", "Travel itineraries"), itemCount = 2),
            CollectionWithCount(CollectionEntity(2L, "Alpha", "UI references"), itemCount = 2),
            CollectionWithCount(CollectionEntity(3L, "Archive", "Receipt scans"), itemCount = 7)
        )

        assertEquals(
            listOf(2L, 3L, 1L),
            VaultTaxonomyHelper.filterAndSortCollections(entries, "", TaxonomySortOrder.NAME_ASC)
                .map { it.collection.id }
        )
        assertEquals(
            listOf(3L, 2L, 1L),
            VaultTaxonomyHelper.filterAndSortCollections(entries, "", TaxonomySortOrder.MOST_ITEMS)
                .map { it.collection.id }
        )
        assertEquals(
            listOf(1L),
            VaultTaxonomyHelper.filterAndSortCollections(entries, "itineraries", TaxonomySortOrder.NAME_ASC)
                .map { it.collection.id }
        )
    }

    @Test
    fun filterAndSortTags_supportsHashPrefixQueryAndSortModes() {
        val entries = listOf(
            TagWithCount(TagEntity(1L, "design", "#D6B88C"), itemCount = 4),
            TagWithCount(TagEntity(2L, "books", "#8CB396"), itemCount = 4),
            TagWithCount(TagEntity(3L, "reading", "#C48269"), itemCount = 9)
        )

        assertEquals(
            listOf(2L, 1L, 3L),
            VaultTaxonomyHelper.filterAndSortTags(entries, "", TaxonomySortOrder.NAME_ASC)
                .map { it.tag.id }
        )
        assertEquals(
            listOf(3L, 2L, 1L),
            VaultTaxonomyHelper.filterAndSortTags(entries, "", TaxonomySortOrder.MOST_ITEMS)
                .map { it.tag.id }
        )
        assertEquals(
            listOf(1L),
            VaultTaxonomyHelper.filterAndSortTags(entries, "#DES", TaxonomySortOrder.NAME_ASC)
                .map { it.tag.id }
        )
    }

    @Test
    fun filterScopedItems_filtersByTypeAndPreservesPinnedThenNewestOrdering() {
        val items = listOf(
            makeItem(1L, VaultItemType.LINK, createdAt = 100L, isPinned = false),
            makeItem(2L, VaultItemType.IMAGE, createdAt = 300L, isPinned = false),
            makeItem(3L, VaultItemType.LINK, createdAt = 50L, isPinned = true),
            makeItem(4L, VaultItemType.TEXT, createdAt = 400L, isPinned = false),
            makeItem(5L, VaultItemType.LINK, createdAt = 250L, isPinned = false)
        )

        assertEquals(
            listOf(3L, 4L, 2L, 5L, 1L),
            VaultTaxonomyHelper.filterScopedItems(items, UnsortedFilter.ALL).map { it.item.id }
        )
        assertEquals(
            listOf(3L, 5L, 1L),
            VaultTaxonomyHelper.filterScopedItems(items, UnsortedFilter.LINKS).map { it.item.id }
        )
        assertEquals(
            listOf(2L),
            VaultTaxonomyHelper.filterScopedItems(items, UnsortedFilter.IMAGES).map { it.item.id }
        )
        assertEquals(
            listOf(4L),
            VaultTaxonomyHelper.filterScopedItems(items, UnsortedFilter.TEXT).map { it.item.id }
        )
    }
}
