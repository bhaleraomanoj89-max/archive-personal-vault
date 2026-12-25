package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.CollectionEntity
import com.example.data.local.entity.TagEntity
import com.example.data.local.entity.VaultItemType
import com.example.data.local.entity.VaultItemWithDetails
import com.example.domain.util.UrlDetector
import com.example.ui.components.BulkCollectionSheet
import com.example.ui.components.ConfirmDestructiveDialog
import com.example.ui.components.ItemTypeBadge
import com.example.ui.components.VaultAsyncImage
import com.example.ui.util.VaultImageTier
import com.example.ui.util.formatCaptureDate
import com.example.ui.util.parseHexColor
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ItemDetailScreen(
    itemWithDetails: VaultItemWithDetails?,
    allCollections: List<CollectionEntity>,
    allTags: List<TagEntity>,
    onBack: () -> Unit,
    onTogglePin: (VaultItemWithDetails) -> Unit,
    onUpdateDetails: (itemId: Long, title: String, content: String, caption: String) -> Unit,
    onAssignCollection: (itemId: Long, collectionId: Long?, collectionName: String?) -> Unit,
    onCreateCollection: (String, String, (Long) -> Unit) -> Unit,
    onToggleTag: (VaultItemWithDetails, Long) -> Unit,
    onAddTagInline: (Long, String) -> Unit,
    onSaveImageToDevice: (String?, String) -> Unit,
    onGetShareableImageUri: (String?) -> Pair<Uri, String>?,
    onDeleteItem: (Long) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current

    if (itemWithDetails == null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = stringResource(R.string.item_detail_not_found),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = onBack,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(stringResource(R.string.action_back))
                }
            }
        }
        return
    }

    val item = itemWithDetails.item
    var isEditing by rememberSaveable(item.id) { mutableStateOf(false) }
    var editTitle by rememberSaveable(item.id) { mutableStateOf(item.title) }
    var editContent by rememberSaveable(item.id) { mutableStateOf(item.content) }
    var editCaption by rememberSaveable(item.id) { mutableStateOf(item.caption) }
    var editError by remember { mutableStateOf<String?>(null) }

    var showCollectionSheet by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showFullscreenImage by rememberSaveable(item.id) { mutableStateOf(false) }
    var newTagInput by rememberSaveable(item.id) { mutableStateOf("") }

    val shareUnavailableMsg = stringResource(R.string.item_detail_share_unavailable)
    val shareNoAppMsg = stringResource(R.string.item_detail_share_no_app)
    val shareTitle = stringResource(R.string.action_share)
    val invalidUrlMsg = stringResource(R.string.item_detail_invalid_url)
    val openLinkFailedMsg = stringResource(R.string.item_detail_open_link_failed)
    val urlCopiedMsg = stringResource(R.string.item_detail_url_copied)
    val textCopiedMsg = stringResource(R.string.item_detail_text_copied)

    LaunchedEffect(item.title, item.content, item.caption) {
        if (!isEditing) {
            editTitle = item.title
            editContent = item.content
            editCaption = item.caption
        }
    }

    fun shareCurrentImage() {
        val shareData = onGetShareableImageUri(item.imagePath)
        if (shareData == null) {
            onNotify(shareUnavailableMsg)
            return
        }
        val (uri, mimeType) = shareData
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (item.caption.isNotBlank()) {
                putExtra(Intent.EXTRA_TEXT, item.caption)
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, shareTitle))
        }.onFailure {
            onNotify(shareNoAppMsg)
        }
    }

    fun shareCurrentText() {
        val textBody = buildString {
            if (item.title.isNotBlank()) {
                append(item.title)
                append("\n\n")
            }
            append(item.content)
        }.trim()
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, textBody)
            if (item.title.isNotBlank()) {
                putExtra(Intent.EXTRA_SUBJECT, item.title)
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, shareTitle))
        }
    }

    if (showCollectionSheet) {
        BulkCollectionSheet(
            title = stringResource(R.string.item_detail_primary_collection_title),
            collections = allCollections,
            currentCollectionId = item.primaryCollectionId,
            onDismiss = { showCollectionSheet = false },
            onSelectCollection = { chosen ->
                onAssignCollection(item.id, chosen?.id, chosen?.name)
            },
            onCreateCollection = { name, desc ->
                onCreateCollection(name, desc) { newId ->
                    onAssignCollection(item.id, newId, name.trim())
                }
            }
        )
    }

    if (showDeleteDialog) {
        ConfirmDestructiveDialog(
            title = stringResource(R.string.delete_confirm_title),
            body = stringResource(R.string.delete_confirm_body),
            onDismiss = { showDeleteDialog = false },
            onConfirm = {
                showDeleteDialog = false
                onDeleteItem(item.id)
                onBack()
            }
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Top navigation & action bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                ItemTypeBadge(type = item.type)
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onTogglePin(itemWithDetails) },
                    modifier = Modifier.testTag("detail_pin_button")
                ) {
                    Icon(
                        imageVector = if (item.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                        contentDescription = stringResource(if (item.isPinned) R.string.action_unpin else R.string.action_pin),
                        tint = if (item.isPinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = {
                        isEditing = !isEditing
                        editError = null
                    },
                    modifier = Modifier.testTag("detail_edit_toggle_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Edit,
                        contentDescription = stringResource(R.string.action_edit),
                        tint = if (isEditing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = { showDeleteDialog = true },
                    modifier = Modifier.testTag("detail_delete_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = stringResource(R.string.action_delete),
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Capture timestamp
            Text(
                text = stringResource(R.string.item_detail_captured, formatCaptureDate(item.createdAt)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // IMAGE Preview (tap for Full-Screen Pinch-to-Zoom Viewer)
            if (item.type == VaultItemType.IMAGE) {
                val imageFile = remember(item.imagePath) { item.imagePath?.takeIf { it.isNotBlank() }?.let(::File) }
                var imageLoadFailed by remember(item.imagePath) { mutableStateOf(imageFile == null) }
                val previewContainerModifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .then(
                        if (!imageLoadFailed && imageFile != null) {
                            Modifier
                                .clickable(
                                    onClickLabel = stringResource(R.string.cd_fullscreen_image),
                                    onClick = { showFullscreenImage = true }
                                )
                                .semantics(mergeDescendants = true) {}
                        } else {
                            Modifier
                        }
                    )
                    .testTag("detail_image_preview")

                Box(modifier = previewContainerModifier) {
                    VaultAsyncImage(
                        data = imageFile,
                        tier = VaultImageTier.DETAIL_PREVIEW,
                        contentDescription = item.title.ifBlank { stringResource(R.string.cd_saved_image) },
                        contentScale = ContentScale.Fit,
                        placeholderColor = MaterialTheme.colorScheme.surfaceContainer,
                        showLoadingIndicator = true,
                        errorMessage = stringResource(R.string.item_detail_image_missing),
                        errorIconSize = 32.dp,
                        onStateChanged = { _, isError -> imageLoadFailed = isError },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 390.dp),
                        imageModifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp, max = 390.dp)
                    )

                    if (!imageLoadFailed && imageFile != null) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.background.copy(alpha = 0.78f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(12.dp)
                                .size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Fullscreen,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Inline Editing Form OR Read-only Content Display
            if (isEditing) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(
                                when (item.type) {
                                    VaultItemType.LINK -> R.string.item_detail_edit_link
                                    VaultItemType.IMAGE -> R.string.item_detail_edit_image
                                    VaultItemType.TEXT -> R.string.item_detail_edit_text
                                }
                            ),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.semantics { heading() }
                        )

                        OutlinedTextField(
                            value = editTitle,
                            onValueChange = { editTitle = it },
                            label = { Text(stringResource(R.string.item_detail_field_title)) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_item_title_input")
                        )

                        if (item.type == VaultItemType.LINK) {
                            OutlinedTextField(
                                value = editContent,
                                onValueChange = {
                                    editContent = it
                                    editError = null
                                },
                                label = { Text(stringResource(R.string.item_detail_field_url)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("edit_item_url_input")
                            )
                            OutlinedTextField(
                                value = editCaption,
                                onValueChange = { editCaption = it },
                                label = { Text(stringResource(R.string.item_detail_field_personal_note)) },
                                minLines = 3,
                                maxLines = 6,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("edit_item_caption_input")
                            )
                        } else if (item.type == VaultItemType.IMAGE) {
                            OutlinedTextField(
                                value = editCaption,
                                onValueChange = { editCaption = it },
                                label = { Text(stringResource(R.string.item_detail_field_caption)) },
                                minLines = 2,
                                maxLines = 6,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("edit_item_caption_input")
                            )
                        } else {
                            OutlinedTextField(
                                value = editContent,
                                onValueChange = { editContent = it },
                                label = { Text(stringResource(R.string.item_detail_field_note_content)) },
                                minLines = 5,
                                maxLines = 14,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("edit_item_content_input")
                            )
                        }

                        if (!editError.isNullOrBlank()) {
                            Text(
                                text = editError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isEditing = false
                                    editTitle = item.title
                                    editContent = item.content
                                    editCaption = item.caption
                                    editError = null
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(stringResource(R.string.collections_cancel))
                            }

                            Button(
                                onClick = {
                                    if (item.type == VaultItemType.LINK && !UrlDetector.isValidWebUrl(editContent.trim())) {
                                        editError = invalidUrlMsg
                                        return@Button
                                    }
                                    onUpdateDetails(item.id, editTitle, editContent, editCaption)
                                    isEditing = false
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("edit_item_save_button")
                            ) {
                                Text(stringResource(R.string.action_save))
                            }
                        }
                    }
                }
            } else {
                // Read-Only Editorial Display
                if (item.title.isNotBlank()) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                when (item.type) {
                    VaultItemType.LINK -> {
                        val linkPreview = remember(item.content, item.title) {
                            UrlDetector.buildOfflinePreview(item.content, item.title)
                        }
                        val domainLabel = linkPreview.displayHost.ifBlank {
                            stringResource(R.string.item_link_invalid_badge)
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (linkPreview.isValid) {
                                                    MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Link,
                                            contentDescription = null,
                                            tint = if (linkPreview.isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(1.dp)
                                    ) {
                                        Text(
                                            text = domainLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (linkPreview.isValid) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (!linkPreview.compactPath.isNullOrBlank()) {
                                            Text(
                                                text = linkPreview.compactPath,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = item.content,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!linkPreview.isValid) {
                                    Text(
                                        text = stringResource(R.string.item_detail_link_unrecognized_note),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }

                        if (item.caption.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.item_detail_personal_note_header),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.semantics { heading() }
                                    )
                                    Text(
                                        text = item.caption,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    VaultItemType.TEXT -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = item.content,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }

                    VaultItemType.IMAGE -> {
                        if (item.caption.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = item.caption,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Primary Type-Specific Actions
            when (item.type) {
                VaultItemType.LINK -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val normalizedLaunchUrl = remember(item.content) {
                            UrlDetector.normalizeUrl(item.content)
                        }
                        Button(
                            onClick = {
                                val target = normalizedLaunchUrl
                                if (target == null) {
                                    onNotify(invalidUrlMsg)
                                    return@Button
                                }
                                runCatching {
                                    val intent = Intent(Intent.ACTION_VIEW, target.toUri())
                                    context.startActivity(intent)
                                }.onFailure {
                                    onNotify(openLinkFailedMsg)
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_open_link_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_open_link),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Archive Link", item.content))
                                onNotify(urlCopiedMsg)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_copy),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                VaultItemType.IMAGE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = ::shareCurrentImage,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_share_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_share),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = { onSaveImageToDevice(item.imagePath, item.title) },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_save_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_save_to_device),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                VaultItemType.TEXT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Archive Note", item.content))
                                onNotify(textCopiedMsg)
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_copy_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_copy),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }

                        Button(
                            onClick = ::shareCurrentText,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_share_text_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.action_share),
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Organization Panel: Primary Collection + Multi-Tag Assignment
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Collection selector row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = stringResource(R.string.capture_details_collection),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.semantics { heading() }
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Folder,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = itemWithDetails.collection?.name
                                        ?: stringResource(R.string.item_detail_collection_none),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        TextButton(
                            onClick = { showCollectionSheet = true },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("detail_change_collection_button")
                        ) {
                            Text(
                                text = stringResource(
                                    if (itemWithDetails.collection == null) {
                                        R.string.action_assign
                                    } else {
                                        R.string.action_move
                                    }
                                )
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    // Tags management
                    Text(
                        text = stringResource(R.string.capture_details_tags),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newTagInput,
                            onValueChange = { newTagInput = it },
                            placeholder = { Text(stringResource(R.string.capture_add_tag_placeholder)) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (newTagInput.isNotBlank()) {
                                        onAddTagInline(item.id, newTagInput)
                                        newTagInput = ""
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_new_tag_input")
                        )
                        Surface(
                            onClick = {
                                if (newTagInput.isNotBlank()) {
                                    onAddTagInline(item.id, newTagInput)
                                    newTagInput = ""
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            modifier = Modifier
                                .sizeIn(minWidth = 50.dp, minHeight = 50.dp)
                                .testTag("detail_add_tag_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = stringResource(R.string.cd_add_tag),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    if (allTags.isNotEmpty()) {
                        val assignedTagIds = remember(itemWithDetails.tags) {
                            itemWithDetails.tags.map { it.id }.toSet()
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allTags.forEach { tag ->
                                val assigned = tag.id in assignedTagIds
                                val dotColor = parseHexColor(tag.color, MaterialTheme.colorScheme.primary)
                                FilterChip(
                                    selected = assigned,
                                    onClick = { onToggleTag(itemWithDetails, tag.id) },
                                    label = { Text("#${tag.name}") },
                                    leadingIcon = {
                                        if (assigned) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = null,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        } else {
                                            Box(
                                                modifier = Modifier
                                                    .size(8.dp)
                                                    .clip(CircleShape)
                                                    .background(dotColor)
                                            )
                                        }
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
        }
    }

    AnimatedVisibility(
        visible = showFullscreenImage && !item.imagePath.isNullOrBlank(),
        enter = fadeIn(animationSpec = tween(180)) +
            scaleIn(initialScale = 0.96f, animationSpec = tween(180)),
        exit = fadeOut(animationSpec = tween(160)) +
            scaleOut(targetScale = 0.96f, animationSpec = tween(160))
    ) {
        FullScreenImageViewer(
            imagePath = item.imagePath.orEmpty(),
            title = item.title.ifBlank { item.caption },
            onClose = { showFullscreenImage = false },
            onShare = ::shareCurrentImage,
            onSaveToDevice = { onSaveImageToDevice(item.imagePath, item.title) }
        )
    }
    }
}
