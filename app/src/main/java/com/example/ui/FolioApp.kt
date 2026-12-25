package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.ui.components.QuickCaptureSheet
import com.example.ui.navigation.VaultTab
import com.example.ui.screens.CollectionDetailScreen
import com.example.ui.screens.CollectionsScreen
import com.example.ui.screens.FullScreenImageViewer
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ItemDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TagDetailScreen
import com.example.ui.screens.TriageScreen
import com.example.ui.screens.UnsortedScreen
import com.example.ui.theme.VaultSansFamily
import com.example.ui.viewmodel.VaultViewModel
import kotlinx.coroutines.launch

private object VaultRoutes {
    const val TRIAGE = "triage"
    const val ITEM_DETAIL = "item/{itemId}"
    const val COLLECTION_DETAIL = "collection/{collectionId}"
    const val TAG_DETAIL = "tag/{tagId}"

    fun itemDetail(itemId: Long) = "item/$itemId"
    fun collectionDetail(collectionId: Long) = "collection/$collectionId"
    fun tagDetail(tagId: Long) = "tag/$tagId"
}

@Composable
fun FolioApp(viewModel: VaultViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: VaultTab.Home.route

    val unsortedCount by viewModel.unsortedCount.collectAsStateWithLifecycle()
    val captureState by viewModel.captureState.collectAsStateWithLifecycle()

    var triageFullscreenImagePath by remember { mutableStateOf<String?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.toastEvents.collect { event ->
            snackbarHostState.currentSnackbarData?.dismiss()
            launch {
                val result = snackbarHostState.showSnackbar(
                    message = event.message,
                    actionLabel = event.actionLabel,
                    duration = if (event.undoBatchId != null) {
                        SnackbarDuration.Long
                    } else {
                        SnackbarDuration.Short
                    }
                )
                val batchId = event.undoBatchId
                if (batchId != null) {
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDelete(batchId)
                    } else {
                        viewModel.finalizeExpiredDelete(batchId)
                    }
                }
            }
        }
    }

    fun navigateToTab(tab: VaultTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val isTopLevelTab = remember(currentRoute) {
        VaultTab.entries.any { it.route == currentRoute }
    }
    val showFab = currentRoute == VaultTab.Home.route || currentRoute == VaultTab.Unsorted.route

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 720.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (isTopLevelTab) WindowInsets.safeDrawing else WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState) { data ->
                    Snackbar(
                        snackbarData = data,
                        shape = RoundedCornerShape(14.dp),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        actionColor = MaterialTheme.colorScheme.primary
                    )
                }
            },
            floatingActionButton = {
                if (showFab) {
                    FloatingActionButton(
                        onClick = viewModel::openQuickCapture,
                        shape = RoundedCornerShape(18.dp),
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        elevation = FloatingActionButtonDefaults.elevation(
                            defaultElevation = 4.dp,
                            pressedElevation = 8.dp
                        ),
                        modifier = Modifier.testTag("quick_capture_fab")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = stringResource(R.string.cd_quick_capture)
                        )
                    }
                }
            },
            bottomBar = {
                if (isTopLevelTab && !useNavRail) {
                    FolioBottomNavigationBar(
                        currentRoute = currentRoute,
                        unsortedCount = unsortedCount,
                        onSelectTab = ::navigateToTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevelTab && useNavRail) {
                    FolioNavigationRail(
                        currentRoute = currentRoute,
                        unsortedCount = unsortedCount,
                        onSelectTab = ::navigateToTab
                    )
                    VerticalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = VaultTab.Home.route,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        composable(VaultTab.Home.route) {
                            val homeState by viewModel.homeUiState.collectAsStateWithLifecycle()
                            HomeScreen(
                                uiState = homeState,
                                onSearchClick = { navigateToTab(VaultTab.Search) },
                                onOpenSearchWithFilter = { filter ->
                                    viewModel.updateSearchFilter(filter)
                                    viewModel.updateSearchCollectionFilter(null)
                                    viewModel.updateSearchTagFilter(null)
                                    navigateToTab(VaultTab.Search)
                                },
                                onQuickAddClick = viewModel::openQuickCapture,
                                onUnsortedClick = { navigateToTab(VaultTab.Unsorted) },
                                onCollectionsClick = { navigateToTab(VaultTab.Collections) },
                                onCollectionClick = { collectionId ->
                                    navController.navigate(VaultRoutes.collectionDetail(collectionId))
                                },
                                onItemClick = { item ->
                                    navController.navigate(VaultRoutes.itemDetail(item.item.id))
                                }
                            )
                        }

                        composable(VaultTab.Unsorted.route) {
                            val unsortedItems by viewModel.unsortedItems.collectAsStateWithLifecycle()
                            val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
                            val allTags by viewModel.allTags.collectAsStateWithLifecycle()
                            UnsortedScreen(
                                items = unsortedItems,
                                allCollections = allCollections,
                                allTags = allTags,
                                onItemClick = { item ->
                                    navController.navigate(VaultRoutes.itemDetail(item.item.id))
                                },
                                onOpenTriage = {
                                    navController.navigate(VaultRoutes.TRIAGE)
                                },
                                onCreateCollection = { name, desc ->
                                    viewModel.createCollection(name, desc)
                                },
                                onCreateTagInline = { tagName, onCreated ->
                                    viewModel.getOrCreateTag(tagName, onCreated)
                                },
                                onBulkAddTags = viewModel::bulkAddTags,
                                onBulkRemoveTags = viewModel::bulkRemoveTags,
                                onBulkAssignCollection = viewModel::bulkAssignCollection,
                                onBulkMarkOrganized = viewModel::bulkMarkOrganized,
                                onBulkSetPinned = viewModel::bulkSetPinned,
                                onBulkDelete = viewModel::deleteItemsWithUndo
                            )
                        }

                        composable(VaultTab.Collections.route) {
                            val collectionsWithCount by viewModel.collectionsWithCount.collectAsStateWithLifecycle()
                            val tagsWithCount by viewModel.tagsWithCount.collectAsStateWithLifecycle()
                            CollectionsScreen(
                                collections = collectionsWithCount,
                                tags = tagsWithCount,
                                onOpenCollection = { collectionId ->
                                    navController.navigate(VaultRoutes.collectionDetail(collectionId))
                                },
                                onCreateCollection = { name, desc ->
                                    viewModel.createCollection(name, desc)
                                },
                                onUpdateCollection = viewModel::updateCollection,
                                onDeleteCollection = viewModel::deleteCollection,
                                onOpenTag = { tagId ->
                                    navController.navigate(VaultRoutes.tagDetail(tagId))
                                },
                                onCreateTag = { name, color ->
                                    viewModel.createTag(name, color)
                                },
                                onUpdateTag = viewModel::updateTag,
                                onDeleteTag = viewModel::deleteTag
                            )
                        }

                        composable(VaultTab.Search.route) {
                            val searchUiState by viewModel.searchUiState.collectAsStateWithLifecycle()
                            val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
                            val allTags by viewModel.allTags.collectAsStateWithLifecycle()
                            SearchScreen(
                                uiState = searchUiState,
                                collections = allCollections,
                                tags = allTags,
                                onQueryChanged = viewModel::updateSearchQuery,
                                onFilterSelected = viewModel::updateSearchFilter,
                                onCollectionFilterSelected = viewModel::updateSearchCollectionFilter,
                                onTagFilterSelected = viewModel::updateSearchTagFilter,
                                onClearFiltersOnly = {
                                    viewModel.updateSearchFilter(com.example.data.repository.SearchFilter.ALL)
                                    viewModel.updateSearchCollectionFilter(null)
                                    viewModel.updateSearchTagFilter(null)
                                },
                                onClearAllFilters = viewModel::clearAllSearchFilters,
                                onItemClick = { item ->
                                    navController.navigate(VaultRoutes.itemDetail(item.item.id))
                                }
                            )
                        }

                        composable(VaultTab.Settings.route) {
                            val settingsState by viewModel.settingsUiState.collectAsStateWithLifecycle()
                            val backupUiState by viewModel.backupUiState.collectAsStateWithLifecycle()
                            SettingsScreen(
                                uiState = settingsState,
                                backupUiState = backupUiState,
                                suggestBackupFileName = viewModel::suggestBackupFileName,
                                onExportBackupUriSelected = viewModel::exportBackupToUri,
                                onRestoreBackupUriSelected = viewModel::inspectBackupForRestore,
                                onConfirmReplaceRestore = viewModel::confirmReplaceRestore,
                                onDismissBackupDialog = viewModel::dismissBackupDialog,
                                onRefreshStats = viewModel::refreshStorageStatsIfNeeded
                            )
                        }

                        composable(VaultRoutes.TRIAGE) {
                            val unsortedItems by viewModel.unsortedItems.collectAsStateWithLifecycle()
                            val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
                            val allTags by viewModel.allTags.collectAsStateWithLifecycle()
                            TriageScreen(
                                unsortedItems = unsortedItems,
                                allCollections = allCollections,
                                allTags = allTags,
                                onBack = { navController.popBackStack() },
                                onCreateCollection = { name, desc, onCreated ->
                                    viewModel.createCollection(name, desc, onCreated = onCreated)
                                },
                                onCreateTagInline = { name, onResolved ->
                                    viewModel.getOrCreateTag(name, onResolved)
                                },
                                onMarkOrganized = { itemId, collectionId, tagIds, isPinned ->
                                    viewModel.completeTriageItem(itemId, collectionId, tagIds, isPinned)
                                },
                                onDeleteItem = { itemId ->
                                    viewModel.deleteItemWithUndo(itemId)
                                },
                                onOpenImageFullscreen = { path ->
                                    triageFullscreenImagePath = path
                                }
                            )
                        }

                        composable(
                            route = VaultRoutes.ITEM_DETAIL,
                            arguments = listOf(navArgument("itemId") { type = NavType.LongType })
                        ) { entry ->
                            val itemId = entry.arguments?.getLong("itemId") ?: -1L
                            val detailItem by remember(itemId) {
                                viewModel.observeItem(itemId)
                            }.collectAsStateWithLifecycle(initialValue = null)
                            val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
                            val allTags by viewModel.allTags.collectAsStateWithLifecycle()

                            ItemDetailScreen(
                                itemWithDetails = detailItem,
                                allCollections = allCollections,
                                allTags = allTags,
                                onBack = { navController.popBackStack() },
                                onTogglePin = viewModel::togglePin,
                                onUpdateDetails = { id, title, content, caption ->
                                    viewModel.updateItemDetails(id, title, content, caption)
                                },
                                onAssignCollection = viewModel::assignCollectionToItem,
                                onCreateCollection = { name, desc, onCreated ->
                                    viewModel.createCollection(name, desc, onCreated = onCreated)
                                },
                                onToggleTag = viewModel::toggleTagOnItem,
                                onAddTagInline = viewModel::addNewTagAndAssignToItem,
                                onSaveImageToDevice = viewModel::saveImageToDevice,
                                onGetShareableImageUri = viewModel::getShareableImageUri,
                                onDeleteItem = viewModel::deleteItemWithUndo,
                                onNotify = { msg -> viewModel.notify(msg) }
                            )
                        }

                        composable(
                            route = VaultRoutes.COLLECTION_DETAIL,
                            arguments = listOf(navArgument("collectionId") { type = NavType.LongType })
                        ) { entry ->
                            val collectionId = entry.arguments?.getLong("collectionId") ?: -1L
                            val collection by remember(collectionId) {
                                viewModel.observeCollection(collectionId)
                            }.collectAsStateWithLifecycle(initialValue = null)
                            val items by remember(collectionId) {
                                viewModel.observeItemsByCollection(collectionId)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())
                            val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
                            val allTags by viewModel.allTags.collectAsStateWithLifecycle()

                            CollectionDetailScreen(
                                collection = collection,
                                items = items,
                                allCollections = allCollections,
                                allTags = allTags,
                                onBack = { navController.popBackStack() },
                                onItemClick = { item ->
                                    navController.navigate(VaultRoutes.itemDetail(item.item.id))
                                },
                                onUpdateCollection = viewModel::updateCollection,
                                onCreateCollection = { name, desc ->
                                    viewModel.createCollection(name, desc)
                                },
                                onCreateTagInline = { name, onCreated ->
                                    viewModel.getOrCreateTag(name, onCreated)
                                },
                                onBulkAddTags = viewModel::bulkAddTags,
                                onBulkRemoveTags = viewModel::bulkRemoveTags,
                                onBulkAssignCollection = viewModel::bulkAssignCollection,
                                onBulkSetPinned = viewModel::bulkSetPinned,
                                onBulkDelete = viewModel::deleteItemsWithUndo
                            )
                        }

                        composable(
                            route = VaultRoutes.TAG_DETAIL,
                            arguments = listOf(navArgument("tagId") { type = NavType.LongType })
                        ) { entry ->
                            val tagId = entry.arguments?.getLong("tagId") ?: -1L
                            val tag by remember(tagId) {
                                viewModel.observeTag(tagId)
                            }.collectAsStateWithLifecycle(initialValue = null)
                            val items by remember(tagId) {
                                viewModel.observeItemsByTag(tagId)
                            }.collectAsStateWithLifecycle(initialValue = emptyList())
                            val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
                            val allTags by viewModel.allTags.collectAsStateWithLifecycle()

                            TagDetailScreen(
                                tag = tag,
                                items = items,
                                allCollections = allCollections,
                                allTags = allTags,
                                onBack = { navController.popBackStack() },
                                onItemClick = { item ->
                                    navController.navigate(VaultRoutes.itemDetail(item.item.id))
                                },
                                onUpdateTag = viewModel::updateTag,
                                onCreateCollection = { name, desc ->
                                    viewModel.createCollection(name, desc)
                                },
                                onCreateTagInline = { name, onCreated ->
                                    viewModel.getOrCreateTag(name, onCreated)
                                },
                                onBulkAddTags = viewModel::bulkAddTags,
                                onBulkRemoveTags = viewModel::bulkRemoveTags,
                                onBulkAssignCollection = viewModel::bulkAssignCollection,
                                onBulkSetPinned = viewModel::bulkSetPinned,
                                onBulkDelete = viewModel::deleteItemsWithUndo
                            )
                        }
                    }
                }
            }
        }
    }

    // Full-screen image overlay from Triage Mode
    var lastTriageImagePath by remember { mutableStateOf("") }
    if (triageFullscreenImagePath != null) {
        lastTriageImagePath = triageFullscreenImagePath!!
    }
    AnimatedVisibility(
        visible = triageFullscreenImagePath != null,
        enter = fadeIn(animationSpec = tween(180)) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(160)) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(160))
    ) {
        FullScreenImageViewer(
            imagePath = lastTriageImagePath,
            title = "",
            onClose = { triageFullscreenImagePath = null }
        )
    }

    // Quick Capture Modal Sheet (Stage 1 preserved)
    if (captureState.isVisible) {
        val allCollections by viewModel.allCollections.collectAsStateWithLifecycle()
        val allTags by viewModel.allTags.collectAsStateWithLifecycle()
        QuickCaptureSheet(
            state = captureState,
            collections = allCollections,
            tags = allTags,
            onDismiss = viewModel::dismissQuickCapture,
            onTextChanged = viewModel::onCaptureTextChanged,
            onTitleChanged = viewModel::onCaptureTitleChanged,
            onCaptionChanged = viewModel::onCaptureCaptionChanged,
            onImagesPicked = viewModel::onImagesPicked,
            onRemoveImage = viewModel::onRemovePickedImage,
            onToggleDetailsSection = viewModel::toggleCaptureDetailsSection,
            onSelectCollection = viewModel::selectCaptureCollection,
            onCreateCollection = { name, desc ->
                viewModel.createCollection(name, desc, selectInCapture = true)
            },
            onToggleTag = viewModel::toggleCaptureTag,
            onAddInlineTag = viewModel::addInlineTag,
            onTogglePinned = viewModel::toggleCapturePinned,
            onQuickSave = viewModel::quickSaveToUnsorted,
            onSaveWithDetails = viewModel::saveWithDetails
        )
    }
}

@Composable
private fun FolioBottomNavigationBar(
    currentRoute: String,
    unsortedCount: Int,
    onSelectTab: (VaultTab) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(
            thickness = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            windowInsets = WindowInsets.navigationBars
        ) {
            VaultTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    modifier = Modifier.testTag(tab.testTag),
                    icon = {
                        VaultTabIcon(
                            tab = tab,
                            selected = selected,
                            unsortedCount = unsortedCount
                        )
                    },
                    label = {
                        Text(
                            text = stringResource(tab.labelRes),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = VaultSansFamily,
                                letterSpacing = 0.sp,
                                fontSize = 11.sp
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.primary,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

@Composable
private fun FolioNavigationRail(
    currentRoute: String,
    unsortedCount: Int,
    onSelectTab: (VaultTab) -> Unit
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxHeight()
            .statusBarsPadding()
    ) {
        VaultTab.entries.forEach { tab ->
            val selected = currentRoute == tab.route
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                modifier = Modifier.testTag(tab.testTag),
                icon = {
                    VaultTabIcon(
                        tab = tab,
                        selected = selected,
                        unsortedCount = unsortedCount
                    )
                },
                label = {
                    Text(
                        text = stringResource(tab.labelRes),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = VaultSansFamily,
                            letterSpacing = 0.sp,
                            fontSize = 11.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            )
        }
    }
}

@Composable
private fun VaultTabIcon(
    tab: VaultTab,
    selected: Boolean,
    unsortedCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    val label = stringResource(tab.labelRes)

    if (tab == VaultTab.Unsorted && unsortedCount > 0) {
        BadgedBox(
            badge = {
                Badge(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Text(
                        text = if (unsortedCount > 99) "99+" else unsortedCount.toString(),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
