package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.model.EntryType
import com.example.data.model.SyncStatus
import com.example.data.repository.parseChecklist
import com.example.data.repository.parseExtraImagePaths
import com.example.data.sync.SyncPhase
import com.example.data.sync.SyncState
import com.example.ui.theme.CardTint
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusOffline
import com.example.ui.theme.StatusPending
import com.example.ui.theme.StatusSynced
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

@Composable
fun SyncStatusPill(
    syncState: SyncState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (icon, tint, label) = when (syncState.phase) {
        SyncPhase.OFFLINE -> Triple(
            Icons.Filled.CloudOff,
            StatusOffline,
            stringResource(R.string.sync_status_offline)
        )
        SyncPhase.LOCAL_ONLY -> Triple(
            Icons.Filled.Storage,
            StatusPending,
            stringResource(R.string.sync_status_local_only)
        )
        SyncPhase.SYNCING -> Triple(
            Icons.Filled.CloudSync,
            MaterialTheme.colorScheme.secondary,
            stringResource(R.string.sync_status_syncing)
        )
        SyncPhase.PENDING -> Triple(
            Icons.Filled.CloudQueue,
            StatusPending,
            "${stringResource(R.string.sync_status_pending)} (${syncState.pendingCount})"
        )
        SyncPhase.ERROR -> Triple(
            Icons.Filled.ErrorOutline,
            StatusError,
            stringResource(R.string.sync_status_error)
        )
        SyncPhase.SYNCED -> Triple(
            Icons.Filled.CloudDone,
            StatusSynced,
            stringResource(R.string.sync_status_synced)
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = tint.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.30f)),
        modifier = modifier.testTag("sync_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SyncStatusBanner(
    syncState: SyncState,
    modifier: Modifier = Modifier
) {
    val message = when (syncState.phase) {
        SyncPhase.OFFLINE -> stringResource(R.string.sync_banner_offline)
        SyncPhase.LOCAL_ONLY -> stringResource(R.string.sync_banner_local_only, syncState.pendingCount)
        SyncPhase.SYNCING -> stringResource(R.string.sync_banner_syncing)
        SyncPhase.PENDING -> stringResource(R.string.sync_banner_pending, syncState.pendingCount)
        SyncPhase.ERROR -> stringResource(R.string.sync_banner_error, syncState.pendingCount)
        SyncPhase.SYNCED -> stringResource(R.string.sync_banner_synced)
    }

    val accent = when (syncState.phase) {
        SyncPhase.OFFLINE -> StatusOffline
        SyncPhase.LOCAL_ONLY -> StatusPending
        SyncPhase.SYNCING -> MaterialTheme.colorScheme.secondary
        SyncPhase.PENDING -> StatusPending
        SyncPhase.ERROR -> StatusError
        SyncPhase.SYNCED -> StatusSynced
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun EntryCard(
    entry: EntryEntity,
    category: CategoryEntity?,
    isGrid: Boolean,
    onClick: () -> Unit,
    onToggleTaskDone: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isDark = LocalIsDarkTheme.current
    val tint = remember(entry.color, isDark) { CardTint.fromKey(entry.color).resolve(isDark) }
    val entryType = remember(entry.type) { EntryType.fromValue(entry.type) }
    val imageModel = remember(entry.id, entry.thumbnailPath, entry.localImagePath, entry.cloudImageUrl) {
        resolveEntryThumbnailModel(entry)
    }
    val extraImageCount = remember(entry.extraImagesJson) {
        parseExtraImagePaths(entry.extraImagesJson).size
    }
    val checklist = remember(entry.checklistJson) {
        if (entryType == EntryType.TASK) parseChecklist(entry.checklistJson) else emptyList()
    }
    val isTaskDone = entryType == EntryType.TASK && entry.isCompleted

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = tint),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (isTaskDone) 0.78f else 1f)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("entry_card_${entry.id}")
    ) {
        if (isGrid) {
            Column {
                if (imageModel != null) {
                    Box {
                        AsyncImage(
                            model = remember(imageModel) {
                                ImageRequest.Builder(context)
                                    .data(imageModel)
                                    .size(420)
                                    .build()
                            },
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                        )
                        if (extraImageCount > 0) {
                            ExtraPhotoCountBadge(
                                count = extraImageCount,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(8.dp)
                            )
                        }
                    }
                }
                Column(modifier = Modifier.padding(14.dp)) {
                    EntryCardHeaderRow(entry = entry, entryType = entryType)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (entryType == EntryType.TASK && onToggleTaskDone != null) {
                            IconButton(
                                onClick = { onToggleTaskDone(entry.id) },
                                modifier = Modifier.testTag("card_task_toggle_${entry.id}")
                            ) {
                                Icon(
                                    imageVector = if (entry.isCompleted) {
                                        Icons.Filled.CheckBox
                                    } else {
                                        Icons.Filled.CheckBoxOutlineBlank
                                    },
                                    contentDescription = stringResource(
                                        if (entry.isCompleted) R.string.label_task_done else R.string.label_task_todo
                                    ),
                                    tint = if (entry.isCompleted) {
                                        StatusSynced
                                    } else {
                                        MaterialTheme.colorScheme.secondary
                                    },
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        Text(
                            text = entry.title.ifBlank { stringResource(R.string.label_title) },
                            style = MaterialTheme.typography.titleMedium.copy(
                                textDecoration = if (isTaskDone) TextDecoration.LineThrough else TextDecoration.None
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (checklist.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        ChecklistMiniPreview(checklist = checklist)
                    } else if (entry.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = entry.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    EntryCardFooterRow(
                        entry = entry,
                        category = category,
                        checklistDone = checklist.count { it.isDone },
                        checklistTotal = checklist.size
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (entryType == EntryType.TASK && onToggleTaskDone != null) {
                    IconButton(
                        onClick = { onToggleTaskDone(entry.id) },
                        modifier = Modifier.testTag("card_task_toggle_${entry.id}")
                    ) {
                        Icon(
                            imageVector = if (entry.isCompleted) {
                                Icons.Filled.CheckBox
                            } else {
                                Icons.Filled.CheckBoxOutlineBlank
                            },
                            contentDescription = stringResource(
                                if (entry.isCompleted) R.string.label_task_done else R.string.label_task_todo
                            ),
                            tint = if (entry.isCompleted) {
                                StatusSynced
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                if (imageModel != null) {
                    Box {
                        AsyncImage(
                            model = remember(imageModel) {
                                ImageRequest.Builder(context)
                                    .data(imageModel)
                                    .size(200)
                                    .build()
                            },
                            contentDescription = entry.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                        if (extraImageCount > 0) {
                            ExtraPhotoCountBadge(
                                count = extraImageCount,
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    EntryCardHeaderRow(entry = entry, entryType = entryType)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleMedium.copy(
                            textDecoration = if (isTaskDone) TextDecoration.LineThrough else TextDecoration.None
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.description.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = entry.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    EntryCardFooterRow(
                        entry = entry,
                        category = category,
                        checklistDone = checklist.count { it.isDone },
                        checklistTotal = checklist.size
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraPhotoCountBadge(count: Int, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoLibrary,
                contentDescription = null,
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = "+$count",
                style = MaterialTheme.typography.labelSmall
            )
        }
    }
}

@Composable
private fun ChecklistMiniPreview(checklist: List<com.example.data.model.ChecklistItemDto>) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        checklist.take(3).forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = if (item.isDone) Icons.Filled.CheckCircle else Icons.Filled.CheckBoxOutlineBlank,
                    contentDescription = null,
                    tint = if (item.isDone) StatusSynced else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = item.text,
                    style = MaterialTheme.typography.bodySmall.copy(
                        textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EntryCardHeaderRow(entry: EntryEntity, entryType: EntryType) {
    val (icon, labelRes, tint) = when (entryType) {
        EntryType.PRODUCT -> Triple(
            Icons.Filled.Inventory2,
            R.string.filter_products,
            MaterialTheme.colorScheme.secondary
        )
        EntryType.TASK -> Triple(
            Icons.Filled.TaskAlt,
            R.string.filter_tasks,
            if (entry.isCompleted) StatusSynced else MaterialTheme.colorScheme.tertiary
        )
        EntryType.NOTE -> Triple(
            Icons.Outlined.Description,
            R.string.filter_notes,
            MaterialTheme.colorScheme.primary
        )
    }
    val typeLabel = stringResource(labelRes)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = typeLabel,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = typeLabel.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (entry.isPinned) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = stringResource(R.string.section_pinned),
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(14.dp)
                )
            }
            val dotColor = when (SyncStatus.fromValue(entry.syncStatus)) {
                SyncStatus.SYNCED -> StatusSynced
                SyncStatus.SYNC_ERROR -> StatusError
                else -> StatusPending
            }
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
        }
    }
}

@Composable
private fun EntryCardFooterRow(
    entry: EntryEntity,
    category: CategoryEntity?,
    checklistDone: Int,
    checklistTotal: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (category != null) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = category.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            if (checklistTotal > 0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)
                ) {
                    Text(
                        text = "$checklistDone/$checklistTotal",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (checklistDone == checklistTotal) StatusSynced else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
        }

        if (entry.price != null) {
            Text(
                text = formatPrice(entry.price),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

fun resolveEntryThumbnailModel(entry: EntryEntity): Any? {
    val thumb = entry.thumbnailPath?.let { File(it) }
    if (thumb != null && thumb.exists()) return thumb
    val full = entry.localImagePath?.let { File(it) }
    if (full != null && full.exists()) return full
    return entry.cloudImageUrl
}

fun resolveEntryFullImageModel(entry: EntryEntity): Any? {
    val full = entry.localImagePath?.let { File(it) }
    if (full != null && full.exists()) return full
    val thumb = entry.thumbnailPath?.let { File(it) }
    if (thumb != null && thumb.exists()) return thumb
    return entry.cloudImageUrl
}

/**
 * Formats Vietnamese Dong with space thousand separators (e.g., 150 000 ₫).
 */
fun formatPrice(value: Double): String {
    val rounded = value.roundToLong()
    return "${formatGroupedWithSpaces(rounded)} ₫"
}

fun formatGroupedWithSpaces(amount: Long): String {
    val negative = amount < 0
    val digits = kotlin.math.abs(amount).toString()
    val sb = StringBuilder(digits.length + digits.length / 3)
    var count = 0
    for (i in digits.length - 1 downTo 0) {
        if (count > 0 && count % 3 == 0) {
            sb.append(' ')
        }
        sb.append(digits[i])
        count++
    }
    if (negative) sb.append('-')
    return sb.reverse().toString()
}

fun roundVnd(amount: Double, step: Long): Long {
    if (step <= 1L) return amount.roundToLong()
    return ((amount / step.toDouble()).roundToLong()) * step
}

fun parsePriceInput(raw: String): Double? {
    val cleaned = raw.replace(" ", "")
        .replace(".", "")
        .replace(",", "")
        .replace("₫", "")
        .trim()
    return cleaned.toLongOrNull()?.toDouble()
}

private val threadLocalDateFormatter = object : ThreadLocal<SimpleDateFormat>() {
    override fun initialValue(): SimpleDateFormat =
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
}

fun formatTimestamp(epochMillis: Long): String {
    return threadLocalDateFormatter.get()?.format(Date(epochMillis)) ?: ""
}

fun formatByteSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.getDefault(), "%.1f KB", kb)
    val mb = kb / 1024.0
    return String.format(Locale.getDefault(), "%.2f MB", mb)
}
