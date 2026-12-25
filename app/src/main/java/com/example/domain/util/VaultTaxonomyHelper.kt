package com.example.domain.util

import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.CollectionWithCount
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.TagWithCount
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import java.util.Locale

enum class TaxonomySortOrder(val key: String) {
    NAME_ASC("NAME_ASC"),
    MOST_ITEMS("MOST_ITEMS")
}

object VaultTaxonomyHelper {

    private val whitespaceRegex = Regex("""\s+""")

    fun normalizeCollectionName(raw: String): String =
        raw.trim().replace(whitespaceRegex, " ")

    fun normalizeTagName(raw: String): String =
        raw.trim()
            .trimStart('#')
            .trim()
            .replace(whitespaceRegex, " ")

    fun findDuplicateCollection(
        candidateName: String,
        existing: List<CollectionEntity>,
        excludingId: Long? = null
    ): CollectionEntity? {
        val normalized = normalizeCollectionName(candidateName)
        if (normalized.isEmpty()) return null
        return existing.firstOrNull { entry ->
            entry.id != excludingId && entry.name.equals(normalized, ignoreCase = true)
        }
    }

    fun findDuplicateTag(
        candidateName: String,
        existing: List<TagEntity>,
        excludingId: Long? = null
    ): TagEntity? {
        val normalized = normalizeTagName(candidateName)
        if (normalized.isEmpty()) return null
        return existing.firstOrNull { entry ->
            entry.id != excludingId && entry.name.equals(normalized, ignoreCase = true)
        }
    }

    fun filterAndSortCollections(
        collections: List<CollectionWithCount>,
        rawQuery: String,
        sortOrder: TaxonomySortOrder
    ): List<CollectionWithCount> {
        val query = normalizeCollectionName(rawQuery).lowercase(Locale.ROOT)
        val filtered = if (query.isEmpty()) {
            collections
        } else {
            collections.filter { entry ->
                entry.collection.name.lowercase(Locale.ROOT).contains(query) ||
                    entry.collection.description.lowercase(Locale.ROOT).contains(query)
            }
        }
        return when (sortOrder) {
            TaxonomySortOrder.NAME_ASC -> filtered.sortedWith(
                compareBy<CollectionWithCount> { it.collection.name.lowercase(Locale.ROOT) }
                    .thenBy { it.collection.id }
            )
            TaxonomySortOrder.MOST_ITEMS -> filtered.sortedWith(
                compareByDescending<CollectionWithCount> { it.itemCount }
                    .thenBy { it.collection.name.lowercase(Locale.ROOT) }
                    .thenBy { it.collection.id }
            )
        }
    }

    fun filterAndSortTags(
        tags: List<TagWithCount>,
        rawQuery: String,
        sortOrder: TaxonomySortOrder
    ): List<TagWithCount> {
        val query = normalizeTagName(rawQuery).lowercase(Locale.ROOT)
        val filtered = if (query.isEmpty()) {
            tags
        } else {
            tags.filter { entry ->
                entry.tag.name.lowercase(Locale.ROOT).contains(query)
            }
        }
        return when (sortOrder) {
            TaxonomySortOrder.NAME_ASC -> filtered.sortedWith(
                compareBy<TagWithCount> { it.tag.name.lowercase(Locale.ROOT) }
                    .thenBy { it.tag.id }
            )
            TaxonomySortOrder.MOST_ITEMS -> filtered.sortedWith(
                compareByDescending<TagWithCount> { it.itemCount }
                    .thenBy { it.tag.name.lowercase(Locale.ROOT) }
                    .thenBy { it.tag.id }
            )
        }
    }

    fun filterScopedItems(
        items: List<VaultItemWithDetails>,
        filter: UnsortedFilter
    ): List<VaultItemWithDetails> {
        val filtered = when (filter) {
            UnsortedFilter.ALL -> items
            UnsortedFilter.LINKS -> items.filter { it.item.type == VaultItemType.LINK }
            UnsortedFilter.IMAGES -> items.filter { it.item.type == VaultItemType.IMAGE }
            UnsortedFilter.TEXT -> items.filter { it.item.type == VaultItemType.TEXT }
        }
        return filtered.sortedWith(
            compareByDescending<VaultItemWithDetails> { it.item.isPinned }
                .thenByDescending { it.item.createdAt }
                .thenByDescending { it.item.id }
        )
    }
}
