package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.SnapKeepDatabase
import com.example.data.local.entity.AppSettingEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.media.ImageStorageManager
import com.example.data.model.CategoryBackupDto
import com.example.data.model.ChecklistItemDto
import com.example.data.model.EntryBackupDto
import com.example.data.model.EntryType
import com.example.data.model.SnapKeepBackupPayload
import com.example.data.model.SyncOperation
import com.example.data.model.SyncStatus
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import kotlin.math.roundToLong

class SnapKeepRepository(
    private val database: SnapKeepDatabase,
    private val imageStorage: ImageStorageManager? = null,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val entryDao = database.entryDao()
    private val categoryDao = database.categoryDao()
    private val syncQueueDao = database.syncQueueDao()
    private val settingDao = database.appSettingDao()

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val activeEntries: Flow<List<EntryEntity>> = entryDao.observeActiveEntries()
    val archivedEntries: Flow<List<EntryEntity>> = entryDao.observeArchivedEntries()
    val deletedEntries: Flow<List<EntryEntity>> = entryDao.observeDeletedEntries()
    val activeProducts: Flow<List<EntryEntity>> = entryDao.observeActiveProducts()
    val categories: Flow<List<CategoryEntity>> = categoryDao.observeAll()
    val pendingQueueCount: Flow<Int> = syncQueueDao.observeQueueCount()
    val pendingEntryCount: Flow<Int> = entryDao.observePendingEntryCount()

    val recentPrices: Flow<List<Long>> = entryDao.observeRecentPrices()
        .map { raw -> raw.map { it.roundToLong() }.filter { it > 0L }.distinct().take(8) }

    val themePreference: Flow<ThemePreference> = settingDao
        .observeValue(KEY_THEME)
        .map { ThemePreference.fromKey(it) }

    val lastSyncTime: Flow<Long?> = settingDao
        .observeValue(KEY_LAST_SYNC_AT)
        .map { it?.toLongOrNull() }

    val isGridView: Flow<Boolean> = settingDao
        .observeValue(KEY_GRID_VIEW)
        .map { it?.toBooleanStrictOrNull() ?: true }

    fun observeEntry(id: String): Flow<EntryEntity?> = entryDao.observeById(id)

    suspend fun getEntry(id: String): EntryEntity? = entryDao.getById(id)

    suspend fun getOrCreateDeviceVaultId(): String {
        val existing = settingDao.getValue(KEY_DEVICE_VAULT_ID)
        if (!existing.isNullOrBlank()) return existing
        val generated = UUID.randomUUID().toString()
        settingDao.put(AppSettingEntity(KEY_DEVICE_VAULT_ID, generated))
        return generated
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        settingDao.put(AppSettingEntity(KEY_THEME, preference.storageKey))
    }

    suspend fun setGridView(isGrid: Boolean) {
        settingDao.put(AppSettingEntity(KEY_GRID_VIEW, isGrid.toString()))
    }

    suspend fun setLastSyncTime(timestamp: Long) {
        settingDao.put(AppSettingEntity(KEY_LAST_SYNC_AT, timestamp.toString()))
    }

    suspend fun saveEntry(
        id: String? = null,
        type: EntryType,
        title: String,
        description: String,
        localImagePath: String?,
        thumbnailPath: String?,
        extraImagesJson: String = "[]",
        categoryId: String?,
        price: Double?,
        color: String,
        isPinned: Boolean = false,
        isCompleted: Boolean = false,
        checklistJson: String = "[]"
    ): EntryEntity {
        val now = clock()
        return database.withTransaction {
            val existing = id?.let { entryDao.getById(it) }
            val entryId = existing?.id ?: (id ?: UUID.randomUUID().toString())
            val nextVersion = (existing?.localVersion ?: 0) + 1

            val nextStatus = when {
                existing == null -> SyncStatus.PENDING_CREATE
                existing.syncStatus == SyncStatus.PENDING_CREATE.value -> SyncStatus.PENDING_CREATE
                else -> SyncStatus.PENDING_UPDATE
            }

            val imageChanged = existing != null && existing.localImagePath != localImagePath
            val updated = EntryEntity(
                id = entryId,
                type = type.value,
                title = title.trim(),
                description = description.trim(),
                localImagePath = localImagePath,
                thumbnailPath = thumbnailPath,
                cloudImageUrl = if (imageChanged) null else existing?.cloudImageUrl,
                extraImagesJson = extraImagesJson,
                categoryId = categoryId,
                price = price,
                color = color,
                isPinned = existing?.isPinned ?: isPinned,
                isArchived = existing?.isArchived ?: false,
                isDeleted = false,
                isCompleted = isCompleted,
                checklistJson = checklistJson,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                syncStatus = nextStatus.value,
                localVersion = nextVersion,
                cloudVersion = existing?.cloudVersion ?: 0
            )

            entryDao.upsert(updated)
            enqueueEntryOperation(
                entry = updated,
                operation = if (nextStatus == SyncStatus.PENDING_CREATE) SyncOperation.CREATE else SyncOperation.UPDATE,
                now = now
            )
            updated
        }
    }

    suspend fun togglePin(entryId: String) {
        mutateEntry(entryId) { current, now ->
            current.copy(isPinned = !current.isPinned, updatedAt = now)
        }
    }

    suspend fun toggleTaskCompleted(entryId: String) {
        mutateEntry(entryId) { current, now ->
            current.copy(isCompleted = !current.isCompleted, updatedAt = now)
        }
    }

    suspend fun toggleChecklistItem(entryId: String, itemId: String) {
        mutateEntry(entryId) { current, now ->
            val items = parseChecklist(current.checklistJson)
            val updatedItems = items.map { item ->
                if (item.id == itemId) item.copy(isDone = !item.isDone) else item
            }
            val allDone = updatedItems.isNotEmpty() && updatedItems.all { it.isDone }
            current.copy(
                checklistJson = json.encodeToString(updatedItems),
                isCompleted = if (updatedItems.isNotEmpty()) allDone else current.isCompleted,
                updatedAt = now
            )
        }
    }

    suspend fun toggleArchive(entryId: String) {
        mutateEntry(entryId) { current, now ->
            current.copy(
                isArchived = !current.isArchived,
                isPinned = if (!current.isArchived) false else current.isPinned,
                updatedAt = now
            )
        }
    }

    suspend fun softDeleteEntry(entryId: String) {
        val now = clock()
        database.withTransaction {
            val current = entryDao.getById(entryId) ?: return@withTransaction
            val updated = current.copy(
                isDeleted = true,
                isPinned = false,
                updatedAt = now,
                localVersion = current.localVersion + 1,
                syncStatus = if (current.cloudVersion == 0 && current.syncStatus == SyncStatus.PENDING_CREATE.value) {
                    SyncStatus.PENDING_DELETE.value
                } else {
                    SyncStatus.PENDING_DELETE.value
                }
            )
            entryDao.upsert(updated)
            enqueueEntryOperation(updated, SyncOperation.DELETE, now)
        }
    }

    suspend fun restoreEntry(entryId: String) {
        val now = clock()
        database.withTransaction {
            val current = entryDao.getById(entryId) ?: return@withTransaction
            val nextStatus = if (current.cloudVersion == 0) {
                SyncStatus.PENDING_CREATE
            } else {
                SyncStatus.PENDING_UPDATE
            }
            val updated = current.copy(
                isDeleted = false,
                updatedAt = now,
                localVersion = current.localVersion + 1,
                syncStatus = nextStatus.value
            )
            entryDao.upsert(updated)
            enqueueEntryOperation(
                updated,
                if (nextStatus == SyncStatus.PENDING_CREATE) SyncOperation.CREATE else SyncOperation.UPDATE,
                now
            )
        }
    }

    suspend fun permanentlyDeleteEntry(entryId: String) {
        val existing = entryDao.getById(entryId)
        database.withTransaction {
            if (existing != null && existing.cloudVersion > 0) {
                val tombstone = existing.copy(
                    isDeleted = true,
                    updatedAt = clock(),
                    localVersion = existing.localVersion + 1,
                    syncStatus = SyncStatus.PENDING_DELETE.value
                )
                enqueueEntryOperation(tombstone, SyncOperation.DELETE, tombstone.updatedAt)
            } else {
                syncQueueDao.deleteByEntityId(entryId)
            }
            entryDao.hardDeleteById(entryId)
        }
        if (existing != null) {
            val extraPaths = parseExtraImagePaths(existing.extraImagesJson)
            imageStorage?.deleteEntryImages(existing.localImagePath, existing.thumbnailPath, extraPaths)
        }
    }

    suspend fun saveCategory(
        id: String? = null,
        name: String,
        color: String
    ): CategoryEntity {
        val now = clock()
        return database.withTransaction {
            val existing = id?.let { categoryDao.getById(it) }
            val catId = existing?.id ?: (id ?: UUID.randomUUID().toString())
            val nextStatus = when {
                existing == null -> SyncStatus.PENDING_CREATE
                existing.syncStatus == SyncStatus.PENDING_CREATE.value -> SyncStatus.PENDING_CREATE
                else -> SyncStatus.PENDING_UPDATE
            }
            val category = CategoryEntity(
                id = catId,
                name = name.trim(),
                color = color,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
                syncStatus = nextStatus.value,
                localVersion = (existing?.localVersion ?: 0) + 1,
                cloudVersion = existing?.cloudVersion ?: 0
            )
            categoryDao.upsert(category)
            enqueueCategoryOperation(
                category,
                if (nextStatus == SyncStatus.PENDING_CREATE) SyncOperation.CREATE else SyncOperation.UPDATE,
                now
            )
            category
        }
    }

    suspend fun deleteCategory(categoryId: String) {
        val now = clock()
        database.withTransaction {
            val existing = categoryDao.getById(categoryId)
            entryDao.clearCategoryFromEntries(categoryId, now)
            categoryDao.deleteById(categoryId)
            if (existing != null && existing.cloudVersion > 0) {
                val queueItem = SyncQueueEntity(
                    id = UUID.randomUUID().toString(),
                    entityId = categoryId,
                    entityType = ENTITY_TYPE_CATEGORY,
                    operation = SyncOperation.DELETE.value,
                    payload = json.encodeToString(existing.toBackupDto()),
                    createdAt = now,
                    retryCount = 0,
                    lastError = null
                )
                syncQueueDao.upsert(queueItem)
            } else {
                syncQueueDao.deleteByEntityId(categoryId)
            }
        }
    }

    suspend fun exportBackupJson(): String {
        val deviceId = getOrCreateDeviceVaultId()
        val categories = categoryDao.getAllSnapshot().map { it.toBackupDto() }
        val entries = entryDao.getAllSnapshot().map { it.toBackupDto() }
        val payload = SnapKeepBackupPayload(
            exportedAt = clock(),
            deviceVaultId = deviceId,
            categories = categories,
            entries = entries
        )
        return json.encodeToString(payload)
    }

    suspend fun importBackupJson(rawJson: String): Pair<Int, Int> {
        val payload = json.decodeFromString<SnapKeepBackupPayload>(rawJson)
        val now = clock()
        var importedEntries = 0
        var importedCategories = 0
        database.withTransaction {
            payload.categories.forEach { dto ->
                val entity = CategoryEntity(
                    id = dto.id,
                    name = dto.name,
                    color = dto.color,
                    createdAt = dto.createdAt,
                    updatedAt = dto.updatedAt,
                    syncStatus = SyncStatus.PENDING_CREATE.value,
                    localVersion = dto.localVersion.coerceAtLeast(1),
                    cloudVersion = 0
                )
                categoryDao.upsert(entity)
                enqueueCategoryOperation(entity, SyncOperation.CREATE, now)
                importedCategories++
            }
            payload.entries.forEach { dto ->
                val existing = entryDao.getById(dto.id)
                if (existing == null || dto.updatedAt >= existing.updatedAt) {
                    val entity = EntryEntity(
                        id = dto.id,
                        type = dto.type,
                        title = dto.title,
                        description = dto.description,
                        localImagePath = dto.localImagePath,
                        thumbnailPath = dto.thumbnailPath,
                        cloudImageUrl = dto.cloudImageUrl,
                        extraImagesJson = dto.extraImagesJson,
                        categoryId = dto.categoryId,
                        price = dto.price,
                        color = dto.color,
                        isPinned = dto.isPinned,
                        isArchived = dto.isArchived,
                        isDeleted = dto.isDeleted,
                        isCompleted = dto.isCompleted,
                        checklistJson = dto.checklistJson,
                        createdAt = dto.createdAt,
                        updatedAt = dto.updatedAt,
                        syncStatus = SyncStatus.PENDING_CREATE.value,
                        localVersion = dto.localVersion.coerceAtLeast(1),
                        cloudVersion = 0
                    )
                    entryDao.upsert(entity)
                    enqueueEntryOperation(entity, SyncOperation.CREATE, now)
                    importedEntries++
                }
            }
        }
        return importedEntries to importedCategories
    }

    suspend fun clearAllLocalData() {
        database.withTransaction {
            syncQueueDao.deleteAll()
            entryDao.deleteAll()
            categoryDao.deleteAll()
        }
        imageStorage?.deleteAllSavedImages()
    }

    private suspend fun mutateEntry(
        entryId: String,
        transform: (EntryEntity, Long) -> EntryEntity
    ) {
        val now = clock()
        database.withTransaction {
            val current = entryDao.getById(entryId) ?: return@withTransaction
            val nextStatus = if (current.syncStatus == SyncStatus.PENDING_CREATE.value) {
                SyncStatus.PENDING_CREATE
            } else {
                SyncStatus.PENDING_UPDATE
            }
            val updated = transform(current, now).copy(
                localVersion = current.localVersion + 1,
                syncStatus = nextStatus.value
            )
            entryDao.upsert(updated)
            enqueueEntryOperation(
                updated,
                if (nextStatus == SyncStatus.PENDING_CREATE) SyncOperation.CREATE else SyncOperation.UPDATE,
                now
            )
        }
    }

    private suspend fun enqueueEntryOperation(
        entry: EntryEntity,
        operation: SyncOperation,
        now: Long
    ) {
        val existingQueue = syncQueueDao.getByEntityId(entry.id)
        val coalescedOp = when {
            existingQueue?.operation == SyncOperation.CREATE.value && operation == SyncOperation.UPDATE ->
                SyncOperation.CREATE
            else -> operation
        }
        val queueItem = SyncQueueEntity(
            id = existingQueue?.id ?: UUID.randomUUID().toString(),
            entityId = entry.id,
            entityType = ENTITY_TYPE_ENTRY,
            operation = coalescedOp.value,
            payload = json.encodeToString(entry.toBackupDto()),
            createdAt = existingQueue?.createdAt ?: now,
            retryCount = 0,
            lastError = null
        )
        syncQueueDao.upsert(queueItem)
    }

    private suspend fun enqueueCategoryOperation(
        category: CategoryEntity,
        operation: SyncOperation,
        now: Long
    ) {
        val existingQueue = syncQueueDao.getByEntityId(category.id)
        val coalescedOp = when {
            existingQueue?.operation == SyncOperation.CREATE.value && operation == SyncOperation.UPDATE ->
                SyncOperation.CREATE
            else -> operation
        }
        val queueItem = SyncQueueEntity(
            id = existingQueue?.id ?: UUID.randomUUID().toString(),
            entityId = category.id,
            entityType = ENTITY_TYPE_CATEGORY,
            operation = coalescedOp.value,
            payload = json.encodeToString(category.toBackupDto()),
            createdAt = existingQueue?.createdAt ?: now,
            retryCount = 0,
            lastError = null
        )
        syncQueueDao.upsert(queueItem)
    }

    companion object {
        const val KEY_THEME = "theme_preference"
        const val KEY_LAST_SYNC_AT = "last_sync_at"
        const val KEY_GRID_VIEW = "home_grid_view"
        const val KEY_DEVICE_VAULT_ID = "device_vault_id"
        const val ENTITY_TYPE_ENTRY = "entry"
        const val ENTITY_TYPE_CATEGORY = "category"
    }
}

fun EntryEntity.toBackupDto(): EntryBackupDto = EntryBackupDto(
    id = id,
    type = type,
    title = title,
    description = description,
    localImagePath = localImagePath,
    thumbnailPath = thumbnailPath,
    cloudImageUrl = cloudImageUrl,
    extraImagesJson = extraImagesJson,
    categoryId = categoryId,
    price = price,
    color = color,
    isPinned = isPinned,
    isArchived = isArchived,
    isDeleted = isDeleted,
    isCompleted = isCompleted,
    checklistJson = checklistJson,
    createdAt = createdAt,
    updatedAt = updatedAt,
    syncStatus = syncStatus,
    localVersion = localVersion,
    cloudVersion = cloudVersion
)

private val sharedJson = Json { ignoreUnknownKeys = true }

fun parseChecklist(raw: String): List<ChecklistItemDto> =
    runCatching {
        if (raw.isBlank() || raw == "[]") emptyList()
        else sharedJson.decodeFromString<List<ChecklistItemDto>>(raw)
    }.getOrDefault(emptyList())

fun parseExtraImagePaths(raw: String): List<String> =
    runCatching {
        if (raw.isBlank() || raw == "[]") emptyList()
        else sharedJson.decodeFromString<List<String>>(raw)
    }.getOrDefault(emptyList())

fun CategoryEntity.toBackupDto(): CategoryBackupDto = CategoryBackupDto(
    id = id,
    name = name,
    color = color,
    createdAt = createdAt,
    updatedAt = updatedAt,
    localVersion = localVersion,
    cloudVersion = cloudVersion
)
