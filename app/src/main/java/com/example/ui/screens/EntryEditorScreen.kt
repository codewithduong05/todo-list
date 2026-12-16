package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.media.StoredImagePaths
import com.example.data.model.ChecklistItemDto
import com.example.data.model.EntryType
import com.example.data.repository.parseChecklist
import com.example.data.repository.parseExtraImagePaths
import com.example.ui.components.formatGroupedWithSpaces
import com.example.ui.components.formatPrice
import com.example.ui.components.parsePriceInput
import com.example.ui.components.roundVnd
import com.example.ui.theme.CardTint
import com.example.ui.theme.LocalIsDarkTheme
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EntryEditorScreen(
    entryType: EntryType,
    existingEntry: EntryEntity?,
    defaultCategoryId: String?,
    categories: List<CategoryEntity>,
    onCreateCameraTarget: (String) -> Pair<Uri, File>,
    onImportGalleryImage: suspend (Uri, String) -> Result<StoredImagePaths>,
    onCompressCameraFile: suspend (File, String) -> Result<StoredImagePaths>,
    onSave: (
        id: String,
        type: EntryType,
        title: String,
        description: String,
        localImagePath: String?,
        thumbnailPath: String?,
        extraImagesJson: String,
        categoryId: String?,
        price: Double?,
        color: String,
        isPinned: Boolean,
        isCompleted: Boolean,
        checklistJson: String
    ) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val draftId = remember(existingEntry) { existingEntry?.id ?: UUID.randomUUID().toString() }

    var title by remember(existingEntry) { mutableStateOf(existingEntry?.title ?: "") }
    var description by remember(existingEntry) { mutableStateOf(existingEntry?.description ?: "") }
    var priceText by remember(existingEntry) {
        mutableStateOf(
            existingEntry?.price?.let { formatGroupedWithSpaces(it.toLong()) } ?: ""
        )
    }
    var selectedCategoryId by remember(existingEntry, defaultCategoryId) {
        mutableStateOf(existingEntry?.categoryId ?: defaultCategoryId)
    }
    var selectedColor by remember(existingEntry) {
        mutableStateOf(existingEntry?.color ?: CardTint.DEFAULT.key)
    }
    var isPinned by remember(existingEntry) {
        mutableStateOf(existingEntry?.isPinned ?: false)
    }
    var isCompleted by remember(existingEntry) {
        mutableStateOf(existingEntry?.isCompleted ?: false)
    }
    var localImagePath by remember(existingEntry) {
        mutableStateOf(existingEntry?.localImagePath)
    }
    var thumbnailPath by remember(existingEntry) {
        mutableStateOf(existingEntry?.thumbnailPath)
    }
    val extraImagePaths = remember(existingEntry) {
        mutableStateListOf<String>().apply {
            existingEntry?.let { addAll(parseExtraImagePaths(it.extraImagesJson)) }
        }
    }
    val checklistItems = remember(existingEntry) {
        mutableStateListOf<ChecklistItemDto>().apply {
            existingEntry?.let { addAll(parseChecklist(it.checklistJson)) }
        }
    }
    var newStepText by remember { mutableStateOf("") }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    var addingExtraPhoto by remember { mutableStateOf(false) }

    LaunchedEffect(existingEntry) {
        if (existingEntry != null) {
            title = existingEntry.title
            description = existingEntry.description
            priceText = existingEntry.price?.let { formatGroupedWithSpaces(it.toLong()) } ?: ""
            selectedCategoryId = existingEntry.categoryId
            selectedColor = existingEntry.color
            isPinned = existingEntry.isPinned
            isCompleted = existingEntry.isCompleted
            localImagePath = existingEntry.localImagePath
            thumbnailPath = existingEntry.thumbnailPath
            extraImagePaths.clear()
            extraImagePaths.addAll(parseExtraImagePaths(existingEntry.extraImagesJson))
            checklistItems.clear()
            checklistItems.addAll(parseChecklist(existingEntry.checklistJson))
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val targetKey = if (addingExtraPhoto && localImagePath != null) {
                    "${draftId}_extra_${UUID.randomUUID().toString().take(8)}"
                } else {
                    draftId
                }
                val res = onImportGalleryImage(uri, targetKey)
                res.onSuccess { paths ->
                    if (addingExtraPhoto && localImagePath != null) {
                        extraImagePaths.add(paths.fullPath)
                    } else {
                        localImagePath = paths.fullPath
                        thumbnailPath = paths.thumbnailPath
                    }
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Image error")
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        if (success && file != null && file.exists()) {
            scope.launch {
                val targetKey = if (addingExtraPhoto && localImagePath != null) {
                    "${draftId}_extra_${UUID.randomUUID().toString().take(8)}"
                } else {
                    draftId
                }
                val res = onCompressCameraFile(file, targetKey)
                res.onSuccess { paths ->
                    if (addingExtraPhoto && localImagePath != null) {
                        extraImagePaths.add(paths.fullPath)
                    } else {
                        localImagePath = paths.fullPath
                        thumbnailPath = paths.thumbnailPath
                    }
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Image error")
                }
            }
        }
    }

    val resolvedType = existingEntry?.type?.let { EntryType.fromValue(it) } ?: entryType
    val isDark = LocalIsDarkTheme.current
    val bgColor = CardTint.fromKey(selectedColor).resolve(isDark)
    val isProduct = resolvedType == EntryType.PRODUCT
    val isTask = resolvedType == EntryType.TASK
    val showPriceEditor = isProduct || localImagePath != null || priceText.isNotBlank()

    fun updateFormattedPrice(newAmount: Long) {
        priceText = if (newAmount <= 0L) "" else formatGroupedWithSpaces(newAmount)
    }

    fun addChecklistStep() {
        val trimmed = newStepText.trim()
        if (trimmed.isNotEmpty()) {
            checklistItems.add(
                ChecklistItemDto(
                    id = UUID.randomUUID().toString(),
                    text = trimmed,
                    isDone = false
                )
            )
            newStepText = ""
        }
    }

    Scaffold(
        containerColor = bgColor,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back)
                        )
                    }
                },
                title = {
                    val titleRes = when {
                        isProduct && existingEntry == null -> R.string.editor_new_product_title
                        isProduct -> R.string.editor_edit_product_title
                        isTask && existingEntry == null -> R.string.editor_new_task_title
                        isTask -> R.string.editor_edit_task_title
                        existingEntry == null -> R.string.editor_new_note_title
                        else -> R.string.editor_edit_note_title
                    }
                    Text(stringResource(titleRes))
                },
                actions = {
                    IconButton(
                        onClick = { isPinned = !isPinned },
                        modifier = Modifier.testTag("editor_pin_button")
                    ) {
                        Icon(
                            imageVector = if (isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                            contentDescription = stringResource(
                                if (isPinned) R.string.action_unpin else R.string.action_pin
                            ),
                            tint = if (isPinned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Button(
                        onClick = {
                            if (title.isBlank()) {
                                scope.launch {
                                    snackbarHostState.showSnackbar(
                                        context.getString(R.string.validation_title_required)
                                    )
                                }
                                return@Button
                            }
                            val parsedPrice = parsePriceInput(priceText)
                            val finalChecklistJson = Json.encodeToString(checklistItems.toList())
                            val finalExtraImagesJson = Json.encodeToString(extraImagePaths.toList())
                            onSave(
                                draftId,
                                resolvedType,
                                title.trim(),
                                description.trim(),
                                localImagePath,
                                thumbnailPath,
                                finalExtraImagesJson,
                                selectedCategoryId,
                                parsedPrice,
                                selectedColor,
                                isPinned,
                                isCompleted,
                                finalChecklistJson
                            )
                            onBack()
                        },
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .testTag("editor_save_button")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = bgColor)
            )
        },
        modifier = modifier
    ) { innerPadding ->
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
                // Multi-photo Camera & Gallery Section
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        val previewFile = localImagePath?.let { File(it) }?.takeIf { it.exists() }
                        if (previewFile != null) {
                            Box {
                                AsyncImage(
                                    model = previewFile,
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(220.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                )
                                IconButton(
                                    onClick = {
                                        if (extraImagePaths.isNotEmpty()) {
                                            val promoted = extraImagePaths.removeAt(0)
                                            localImagePath = promoted
                                            thumbnailPath = promoted
                                        } else {
                                            localImagePath = null
                                            thumbnailPath = null
                                        }
                                    },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .testTag("editor_remove_photo_button")
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = stringResource(R.string.btn_remove_photo),
                                            modifier = Modifier
                                                .padding(6.dp)
                                                .size(18.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (extraImagePaths.isNotEmpty()) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(extraImagePaths, key = { it }) { path ->
                                    val extraFile = File(path)
                                    if (extraFile.exists()) {
                                        Box {
                                            AsyncImage(
                                                model = extraFile,
                                                contentDescription = title,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(84.dp)
                                                    .clip(RoundedCornerShape(12.dp))
                                            )
                                            IconButton(
                                                onClick = { extraImagePaths.remove(path) },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(48.dp)
                                            ) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Close,
                                                        contentDescription = stringResource(R.string.btn_remove_photo),
                                                        modifier = Modifier
                                                            .padding(4.dp)
                                                            .size(14.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    addingExtraPhoto = localImagePath != null
                                    runCatching {
                                        val (uri, file) = onCreateCameraTarget(
                                            if (addingExtraPhoto) "${draftId}_${System.currentTimeMillis()}" else draftId
                                        )
                                        pendingCameraFile = file
                                        cameraLauncher.launch(uri)
                                    }.onFailure {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.msg_camera_error)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("editor_camera_button")
                            ) {
                                Icon(Icons.Filled.CameraAlt, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(stringResource(R.string.btn_take_photo))
                            }
                            OutlinedButton(
                                onClick = {
                                    addingExtraPhoto = localImagePath != null
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("editor_gallery_button")
                            ) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = null)
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(
                                    stringResource(
                                        if (localImagePath == null) R.string.btn_pick_gallery
                                        else R.string.btn_add_more_photo
                                    )
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(
                            stringResource(
                                when {
                                    isProduct -> R.string.label_product_name
                                    isTask -> R.string.label_task_name
                                    else -> R.string.label_title
                                }
                            )
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_title_input")
                )

                // Task completion & Checklist section
                if (isTask) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { isCompleted = !isCompleted }
                                    .padding(vertical = 4.dp)
                                    .testTag("editor_task_done_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isCompleted) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(
                                        if (isCompleted) R.string.label_task_done else R.string.label_task_todo
                                    ),
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }

                            Text(
                                text = stringResource(R.string.label_checklist),
                                style = MaterialTheme.typography.labelLarge
                            )

                            checklistItems.forEachIndexed { index, item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Checkbox(
                                        checked = item.isDone,
                                        onCheckedChange = { checked ->
                                            checklistItems[index] = item.copy(isDone = checked)
                                        }
                                    )
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = { checklistItems.removeAt(index) }) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = stringResource(R.string.action_delete),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = newStepText,
                                    onValueChange = { newStepText = it },
                                    placeholder = { Text(stringResource(R.string.hint_add_step)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(onDone = { addChecklistStep() }),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("editor_new_step_input")
                                )
                                Button(
                                    onClick = { addChecklistStep() },
                                    enabled = newStepText.isNotBlank(),
                                    modifier = Modifier.testTag("editor_add_step_button")
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.btn_add_step))
                                }
                            }
                        }
                    }
                }

                // VND Price Input with Space Grouping & Rounding Chips
                if (showPriceEditor) {
                    val currentAmount = parsePriceInput(priceText) ?: 0.0
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = priceText,
                            onValueChange = { raw ->
                                val digitsOnly = raw.filter { it.isDigit() }
                                val num = digitsOnly.toLongOrNull()
                                priceText = if (num == null) "" else formatGroupedWithSpaces(num)
                            },
                            label = { Text(stringResource(R.string.label_price)) },
                            supportingText = if (currentAmount > 0.0) {
                                {
                                    Text(
                                        text = stringResource(
                                            R.string.label_price_preview,
                                            formatPrice(currentAmount)
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            } else null,
                            suffix = { Text("₫") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("editor_price_input")
                        )

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AssistChip(
                                onClick = {
                                    val base = currentAmount.toLong()
                                    if (base in 1L..9_999L) updateFormattedPrice(base * 1_000L)
                                    else if (base == 0L) updateFormattedPrice(10_000L)
                                },
                                label = { Text(stringResource(R.string.btn_times_1k)) },
                                modifier = Modifier.testTag("price_chip_times_1k")
                            )
                            AssistChip(
                                onClick = { updateFormattedPrice(currentAmount.toLong() + 10_000L) },
                                label = { Text(stringResource(R.string.btn_add_10k)) }
                            )
                            AssistChip(
                                onClick = { updateFormattedPrice(currentAmount.toLong() + 50_000L) },
                                label = { Text(stringResource(R.string.btn_add_50k)) }
                            )
                            AssistChip(
                                onClick = { updateFormattedPrice(currentAmount.toLong() + 100_000L) },
                                label = { Text(stringResource(R.string.btn_add_100k)) }
                            )
                            AssistChip(
                                onClick = {
                                    if (currentAmount > 0.0) updateFormattedPrice(roundVnd(currentAmount, 1_000L))
                                },
                                label = { Text(stringResource(R.string.btn_round_1k)) },
                                modifier = Modifier.testTag("price_chip_round_1k")
                            )
                            AssistChip(
                                onClick = {
                                    if (currentAmount > 0.0) updateFormattedPrice(roundVnd(currentAmount, 10_000L))
                                },
                                label = { Text(stringResource(R.string.btn_round_10k)) },
                                modifier = Modifier.testTag("price_chip_round_10k")
                            )
                            AssistChip(
                                onClick = {
                                    if (currentAmount > 0.0) updateFormattedPrice(roundVnd(currentAmount, 50_000L))
                                },
                                label = { Text(stringResource(R.string.btn_round_50k)) },
                                modifier = Modifier.testTag("price_chip_round_50k")
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(stringResource(R.string.label_description)) },
                    minLines = 3,
                    maxLines = 10,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("editor_description_input")
                )

                if (categories.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.label_category),
                            style = MaterialTheme.typography.labelLarge
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedCategoryId == null,
                                    onClick = { selectedCategoryId = null },
                                    label = { Text(stringResource(R.string.label_no_category)) }
                                )
                            }
                            items(categories, key = { it.id }) { cat ->
                                FilterChip(
                                    selected = selectedCategoryId == cat.id,
                                    onClick = {
                                        selectedCategoryId = if (selectedCategoryId == cat.id) null else cat.id
                                    },
                                    label = { Text(cat.name) }
                                )
                            }
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.label_card_color),
                        style = MaterialTheme.typography.labelLarge
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CardTint.entries) { tint ->
                            val isSelected = selectedColor == tint.key
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedColor = tint.key }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(tint.swatch)
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = tint.label,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
