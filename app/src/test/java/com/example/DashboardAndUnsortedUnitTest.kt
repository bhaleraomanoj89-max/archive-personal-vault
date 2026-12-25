package com.example

import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.VaultItemEntity
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.domain.util.UnsortedFilter
import com.example.domain.util.VaultDashboardHelpers
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * JVM unit tests for Phase B1: Home dashboard summaries, active collections ordering,
 * Unsorted type filtering/sorting, and Triage previous-skipped item recovery.
 */
class DashboardAndUnsortedUnitTest {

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
            isOrganized = false,
            createdAt = createdAt,
            updatedAt = createdAt
        )
    )

    @Test
    fun homeDashboard_computesAccurateTypeBreakdownAcrossPinnedAndRecent() {
        val pinned = listOf(
            makeItem(1L, VaultItemType.LINK, 100L, isPinned = true),
            makeItem(2L, VaultItemType.IMAGE, 200L, isPinned = true)
        )
        val recent = listOf(
            makeItem(3L, VaultItemType.LINK, 300L),
            makeItem(4L, VaultItemType.TEXT, 400L),
            makeItem(5L, VaultItemType.TEXT, 500L)
        )

        val breakdown = VaultDashboardHelpers.computeTypeBreakdown(pinned, recent)
        assertEquals(2, breakdown.linkCount)
        assertEquals(1, breakdown.imageCount)
        assertEquals(2, breakdown.textCount)
    }

    @Test
    fun homeDashboard_selectsOnlyNonEmptyCollectionsSortedByCountThenName() {
        val cols = listOf(
            CollectionWithCount(CollectionEntity(1L, "Empty", ""), itemCount = 0),
            CollectionWithCount(CollectionEntity(2L, "Zebra", ""), itemCount = 3),
            CollectionWithCount(CollectionEntity(3L, "Alpha", ""), itemCount = 3),
            CollectionWithCount(CollectionEntity(4L, "Projects", ""), itemCount = 8)
        )

        val active = VaultDashboardHelpers.selectTopActiveCollections(cols, limit = 2)
        assertEquals(listOf(4L, 3L), active.map { it.collection.id })
    }

    @Test
    fun unsortedFilterAndSort_handlesAllTypesAndNewestOrOldestOrder() {
        val items = listOf(
            makeItem(1L, VaultItemType.LINK, 100L),
            makeItem(2L, VaultItemType.IMAGE, 300L),
            makeItem(3L, VaultItemType.LINK, 200L),
            makeItem(4L, VaultItemType.TEXT, 400L)
        )

        assertEquals(
            listOf(4L, 2L, 3L, 1L),
            VaultDashboardHelpers.filterAndSortUnsorted(items, UnsortedFilter.ALL, sortOldestFirst = false).map { it.item.id }
        )
        assertEquals(
            listOf(1L, 3L, 2L, 4L),
            VaultDashboardHelpers.filterAndSortUnsorted(items, UnsortedFilter.ALL, sortOldestFirst = true).map { it.item.id }
        )
        assertEquals(
            listOf(3L, 1L),
            VaultDashboardHelpers.filterAndSortUnsorted(items, UnsortedFilter.LINKS, sortOldestFirst = false).map { it.item.id }
        )
        assertEquals(
            listOf(2L),
            VaultDashboardHelpers.filterAndSortUnsorted(items, UnsortedFilter.IMAGES, sortOldestFirst = true).map { it.item.id }
        )
        assertEquals(
            listOf(4L),
            VaultDashboardHelpers.filterAndSortUnsorted(items, UnsortedFilter.TEXT, sortOldestFirst = true).map { it.item.id }
        )
    }

    @Test
    fun triageHelper_findsNearestEarlierStillUnsortedIndex() {
        val sessionIds = listOf(10L, 20L, 30L, 40L)
        // Item 10 skipped (still active), item 20 organized (inactive), currently at index 3 (item 40)
        val activeIds = setOf(10L, 40L)

        assertEquals(
            0,
            VaultDashboardHelpers.findPreviousActiveTriageIndex(sessionIds, currentIndex = 3, activeIds = activeIds)
        )
        assertEquals(
            -1,
            VaultDashboardHelpers.findPreviousActiveTriageIndex(sessionIds, currentIndex = 0, activeIds = activeIds)
        )
        assertEquals(
            -1,
            VaultDashboardHelpers.findPreviousActiveTriageIndex(sessionIds, currentIndex = 3, activeIds = setOf(40L))
        )
    }
}
