package com.example.domain.util

import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails

enum class UnsortedFilter(val key: String) {
    ALL("ALL"),
    LINKS("LINKS"),
    IMAGES("IMAGES"),
    TEXT("TEXT")
}

data class VaultTypeBreakdown(
    val linkCount: Int = 0,
    val imageCount: Int = 0,
    val textCount: Int = 0
)

object VaultDashboardHelpers {

    fun computeTypeBreakdown(
        pinnedItems: List<VaultItemWithDetails>,
        recentItems: List<VaultItemWithDetails>
    ): VaultTypeBreakdown {
        var links = 0
        var images = 0
        var texts = 0
        for (entry in pinnedItems) {
            when (entry.item.type) {
                VaultItemType.LINK -> links++
                VaultItemType.IMAGE -> images++
                VaultItemType.TEXT -> texts++
            }
        }
        for (entry in recentItems) {
            when (entry.item.type) {
                VaultItemType.LINK -> links++
                VaultItemType.IMAGE -> images++
                VaultItemType.TEXT -> texts++
            }
        }
        return VaultTypeBreakdown(
            linkCount = links,
            imageCount = images,
            textCount = texts
        )
    }

    fun selectTopActiveCollections(
        collectionsWithCount: List<CollectionWithCount>,
        limit: Int = 8
    ): List<CollectionWithCount> =
        collectionsWithCount
            .asSequence()
            .filter { it.itemCount > 0 }
            .sortedWith(
                compareByDescending<CollectionWithCount> { it.itemCount }
                    .thenBy { it.collection.name.lowercase() }
            )
            .take(limit)
            .toList()

    fun filterAndSortUnsorted(
        items: List<VaultItemWithDetails>,
        filter: UnsortedFilter,
        sortOldestFirst: Boolean
    ): List<VaultItemWithDetails> {
        val filtered = when (filter) {
            UnsortedFilter.ALL -> items
            UnsortedFilter.LINKS -> items.filter { it.item.type == VaultItemType.LINK }
            UnsortedFilter.IMAGES -> items.filter { it.item.type == VaultItemType.IMAGE }
            UnsortedFilter.TEXT -> items.filter { it.item.type == VaultItemType.TEXT }
        }
        return if (sortOldestFirst) {
            filtered.sortedWith(compareBy<VaultItemWithDetails> { it.item.createdAt }.thenBy { it.item.id })
        } else {
            filtered.sortedWith(compareByDescending<VaultItemWithDetails> { it.item.createdAt }.thenByDescending { it.item.id })
        }
    }

    /**
     * Finds the nearest earlier index in [sessionIds] whose item still exists in [activeIds]
     * (e.g., an item the user skipped or restored via Undo), or -1 if none.
     */
    fun findPreviousActiveTriageIndex(
        sessionIds: List<Long>,
        currentIndex: Int,
        activeIds: Set<Long>
    ): Int {
        if (currentIndex <= 0 || sessionIds.isEmpty()) return -1
        val upperBound = (currentIndex - 1).coerceAtMost(sessionIds.lastIndex)
        for (idx in upperBound downTo 0) {
            if (sessionIds[idx] in activeIds) {
                return idx
            }
        }
        return -1
    }
}
