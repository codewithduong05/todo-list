package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.model.EntryType
import com.example.data.repository.parseChecklist
import com.example.data.repository.parseExtraImagePaths
import com.example.ui.components.formatPrice
import com.example.ui.components.formatTimestamp
import com.example.ui.components.resolveEntryFullImageModel
import com.example.ui.theme.CardTint
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.StatusSynced
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryDetailScreen(
    entry: EntryEntity?,
    category: CategoryEntity?,
    onBack: () -> Unit,
    onEdit: (EntryEntity) -> Unit,
    onTogglePin: (String) -> Unit,
    onToggleTaskDone: (String) -> Unit,
    onToggleChecklistItem: (String, String) -> Unit,
    onToggleArchive: (String) -> Unit,
    onSoftDelete: (String) -> Unit,
    onRestore: (String) -> Unit,
    onDeleteForever: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val backgroundColor = entry?.let { CardTint.fromKey(it.color).resolve(isDark) }
        ?: MaterialTheme.colorScheme.background

    Scaffold(
        containerColor = backgroundColor,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                title = {
                    val titleRes = when (EntryType.fromValue(entry?.type)) {
                        EntryType.PRODUCT -> R.string.product_detail_title
                        EntryType.TASK -> R.string.task_detail_title
                        EntryType.NOTE -> R.string.note_detail_title
                    }
                    Text(
                        text = stringResource(titleRes),
                        style = MaterialTheme.typography.titleMedium
                    )
                },
                actions = {
                    if (entry != null && !entry.isDeleted) {
                        IconButton(
                            onClick = { onTogglePin(entry.id) },
                            modifier = Modifier.testTag("detail_pin_button")
                        ) {
                            Icon(
                                imageVector = if (entry.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = stringResource(
                                    if (entry.isPinned) R.string.action_unpin else R.string.action_pin
                                ),
                                tint = if (entry.isPinned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(
                            onClick = { onToggleArchive(entry.id) },
                            modifier = Modifier.testTag("detail_archive_button")
                        ) {
                            Icon(
                                imageVector = if (entry.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                contentDescription = stringResource(
                                    if (entry.isArchived) R.string.action_unarchive else R.string.action_archive
                                )
                            )
                        }
                        IconButton(
                            onClick = { onEdit(entry) },
                            modifier = Modifier.testTag("detail_edit_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Edit,
                                contentDescription = stringResource(R.string.action_edit)
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = backgroundColor
                )
            )
        },
        modifier = modifier
    ) { innerPadding ->
        if (entry == null) {
            return@Scaffold
        }
        val imageModel = remember(entry.localImagePath, entry.thumbnailPath, entry.cloudImageUrl) {
            resolveEntryFullImageModel(entry)
        }
        val extraImages = remember(entry.extraImagesJson) {
            parseExtraImagePaths(entry.extraImagesJson).mapNotNull { path ->
                File(path).takeIf { it.exists() }
            }
        }
        val checklist = remember(entry.checklistJson) {
            parseChecklist(entry.checklistJson)
        }
        val isTask = entry.type == EntryType.TASK.value

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (imageModel != null) {
                    AsyncImage(
                        model = imageModel,
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(280.dp)
                            .clip(RoundedCornerShape(22.dp))
                    )
                }

                if (extraImages.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(extraImages, key = { it.absolutePath }) { file ->
                            AsyncImage(
                                model = file,
                                contentDescription = entry.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(96.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                        }
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isTask) {
                        Surface(
                            onClick = { onToggleTaskDone(entry.id) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (entry.isCompleted) {
                                StatusSynced.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier.testTag("detail_task_status_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (entry.isCompleted) {
                                        Icons.Filled.CheckBox
                                    } else {
                                        Icons.Filled.CheckBoxOutlineBlank
                                    },
                                    contentDescription = null,
                                    tint = if (entry.isCompleted) StatusSynced else MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(
                                        if (entry.isCompleted) R.string.label_task_done else R.string.label_task_todo
                                    ),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                    if (category != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = category.name,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    if (entry.price != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Text(
                                text = formatPrice(entry.price),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                }

                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        textDecoration = if (isTask && entry.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                    )
                )

                if (checklist.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.label_checklist),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            checklist.forEach { step ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onToggleChecklistItem(entry.id, step.id) }
                                        .padding(horizontal = 6.dp, vertical = 10.dp)
                                        .testTag("detail_step_${step.id}")
                                ) {
                                    Icon(
                                        imageVector = if (step.isDone) {
                                            Icons.Filled.CheckBox
                                        } else {
                                            Icons.Filled.CheckBoxOutlineBlank
                                        },
                                        contentDescription = null,
                                        tint = if (step.isDone) StatusSynced else MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = step.text,
                                        style = MaterialTheme.typography.bodyLarge.copy(
                                            textDecoration = if (step.isDone) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (step.isDone) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                if (entry.description.isNotBlank()) {
                    Text(
                        text = entry.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.meta_updated_format, formatTimestamp(entry.updatedAt)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(
                                R.string.meta_version_format,
                                entry.localVersion,
                                entry.cloudVersion
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                if (entry.isDeleted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = {
                                onRestore(entry.id)
                                onBack()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_restore_button")
                        ) {
                            Icon(Icons.Filled.RestoreFromTrash, contentDescription = null)
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(stringResource(R.string.action_restore))
                        }
                        OutlinedButton(
                            onClick = {
                                onDeleteForever(entry.id)
                                onBack()
                            },
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_delete_forever_button")
                        ) {
                            Text(stringResource(R.string.action_delete_forever))
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            onSoftDelete(entry.id)
                            onBack()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("detail_delete_button")
                    ) {
                        Icon(Icons.Filled.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(stringResource(R.string.action_delete))
                    }
                }
            }
        }
    }
}
