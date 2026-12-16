package com.example.data.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import androidx.room.withTransaction
import com.example.data.local.SnapKeepDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.local.entity.SyncQueueEntity
import com.example.data.model.EntryBackupDto
import com.example.data.model.SyncOperation
import com.example.data.model.SyncStatus
import com.example.data.repository.SnapKeepRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

interface ConnectivityMonitor {
    val isOnline: StateFlow<Boolean>
}

class AndroidConnectivityMonitor(
    context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : ConnectivityMonitor {
    private val appContext = context.applicationContext
    private val connectivityManager by lazy {
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    }

    private val _isOnline = MutableStateFlow(true)
    override val isOnline: StateFlow<Boolean> = _isOnline

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onLost(network: Network) {
            _isOnline.value = checkCurrentConnectivity()
        }

        override fun onCapabilitiesChanged(
            network: Network,
            networkCapabilities: NetworkCapabilities
        ) {
            _isOnline.value = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }

    init {
        scope.launch {
            runCatching {
                _isOnline.value = checkCurrentConnectivity()
                val request = NetworkRequest.Builder()
                    .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                connectivityManager.registerNetworkCallback(request, callback)
            }
        }
    }

    private fun checkCurrentConnectivity(): Boolean {
        val active = connectivityManager.activeNetwork ?: return false
        val caps = connectivityManager.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}

interface CloudSyncBackend {
    val isConfigured: Boolean
    suspend fun isReachable(): Boolean
    suspend fun uploadImage(deviceVaultId: String, entryId: String, localImagePath: String): Result<String>
    suspend fun upsertEntry(deviceVaultId: String, entry: EntryEntity): Result<Int>
    suspend fun deleteEntry(deviceVaultId: String, entryId: String): Result<Unit>
    suspend fun upsertCategory(deviceVaultId: String, category: CategoryEntity): Result<Int>
    suspend fun deleteCategory(deviceVaultId: String, categoryId: String): Result<Unit>
    suspend fun pullEntries(deviceVaultId: String, sinceUpdatedAt: Long): Result<List<EntryBackupDto>>
}

/**
 * Honest local-only backend used when cloud provisioning (Firebase) is not configured.
 * Preserves offline queue & local SQLite truth without fabricating fake remote syncs.
 */
class LocalOnlyCloudBackend : CloudSyncBackend {
    override val isConfigured: Boolean = false
    override suspend fun isReachable(): Boolean = false
    override suspend fun uploadImage(deviceVaultId: String, entryId: String, localImagePath: String): Result<String> =
        Result.failure(IllegalStateException("Cloud backend not configured"))
    override suspend fun upsertEntry(deviceVaultId: String, entry: EntryEntity): Result<Int> =
        Result.failure(IllegalStateException("Cloud backend not configured"))
    override suspend fun deleteEntry(deviceVaultId: String, entryId: String): Result<Unit> =
        Result.failure(IllegalStateException("Cloud backend not configured"))
    override suspend fun upsertCategory(deviceVaultId: String, category: CategoryEntity): Result<Int> =
        Result.failure(IllegalStateException("Cloud backend not configured"))
    override suspend fun deleteCategory(deviceVaultId: String, categoryId: String): Result<Unit> =
        Result.failure(IllegalStateException("Cloud backend not configured"))
    override suspend fun pullEntries(deviceVaultId: String, sinceUpdatedAt: Long): Result<List<EntryBackupDto>> =
        Result.success(emptyList())
}

enum class SyncPhase {
    OFFLINE,
    LOCAL_ONLY,
    SYNCED,
    SYNCING,
    PENDING,
    ERROR
}

data class SyncState(
    val phase: SyncPhase = SyncPhase.LOCAL_ONLY,
    val pendingCount: Int = 0,
    val isOnline: Boolean = false,
    val lastSyncTime: Long? = null,
    val lastError: String? = null
)

class SyncManager(
    private val database: SnapKeepDatabase,
    private val repository: SnapKeepRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val cloudBackend: CloudSyncBackend,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private val syncMutex = Mutex()
    private val _isSyncing = MutableStateFlow(false)
    private val _lastError = MutableStateFlow<String?>(null)
    private val json = Json { ignoreUnknownKeys = true }

    private val syncQueueDao = database.syncQueueDao()
    private val entryDao = database.entryDao()
    private val categoryDao = database.categoryDao()

    val syncState: StateFlow<SyncState> = combine(
        connectivityMonitor.isOnline,
        repository.pendingQueueCount,
        _isSyncing,
        repository.lastSyncTime,
        _lastError
    ) { isOnline, pendingCount, isSyncing, lastSync, lastError ->
        val phase = when {
            isSyncing -> SyncPhase.SYNCING
            !isOnline -> SyncPhase.OFFLINE
            !cloudBackend.isConfigured -> SyncPhase.LOCAL_ONLY
            lastError != null && pendingCount > 0 -> SyncPhase.ERROR
            pendingCount > 0 -> SyncPhase.PENDING
            else -> SyncPhase.SYNCED
        }
        SyncState(
            phase = phase,
            pendingCount = pendingCount,
            isOnline = isOnline,
            lastSyncTime = lastSync,
            lastError = lastError
        )
    }.stateIn(
        scope = scope,
        started = SharingStarted.Eagerly,
        initialValue = SyncState()
    )

    fun startAutoSyncObserver() {
        scope.launch {
            connectivityMonitor.isOnline
                .collect { online ->
                    if (online && cloudBackend.isConfigured) {
                        syncNow()
                    }
                }
        }
    }

    suspend fun syncNow(): Boolean {
        if (!cloudBackend.isConfigured) return false
        if (!connectivityMonitor.isOnline.value) return false
        if (syncMutex.isLocked) return false

        return syncMutex.withLock {
            _isSyncing.value = true
            _lastError.value = null
            try {
                if (!connectivityMonitor.isOnline.value || !cloudBackend.isReachable()) {
                    _lastError.value = "Cloud backend unreachable"
                    return@withLock false
                }

                val deviceId = repository.getOrCreateDeviceVaultId()

                // 1. Pull remote updates first with conflict protection (never overwrite unsynced local data)
                val lastSync = repository.lastSyncTime.let { 0L }
                val pullResult = cloudBackend.pullEntries(deviceId, lastSync)
                if (pullResult.isSuccess) {
                    applyRemotePull(pullResult.getOrDefault(emptyList()))
                }

                // 2. Push pending queue in bounded batches
                while (connectivityMonitor.isOnline.value) {
                    val batch = syncQueueDao.getBatch(limit = 10)
                    if (batch.isEmpty()) break

                    var batchFailed = false
                    for (item in batch) {
                        if (!connectivityMonitor.isOnline.value) {
                            batchFailed = true
                            break
                        }
                        val ok = processQueueItem(deviceId, item)
                        if (!ok) {
                            batchFailed = true
                        }
                    }
                    if (batchFailed) break
                }

                val remaining = syncQueueDao.getBatch(limit = 1).size
                if (remaining == 0) {
                    repository.setLastSyncTime(clock())
                    _lastError.value = null
                    true
                } else {
                    false
                }
            } catch (t: Throwable) {
                _lastError.value = t.message ?: "Sync failed"
                false
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private suspend fun applyRemotePull(remoteEntries: List<EntryBackupDto>) {
        if (remoteEntries.isEmpty()) return
        database.withTransaction {
            remoteEntries.forEach { remote ->
                val local = entryDao.getById(remote.id)
                when {
                    // Never overwrite pending local edits or deletes
                    local != null && local.syncStatus != SyncStatus.SYNCED.value -> Unit
                    // Remote tombstone for synced local entry -> delete locally
                    remote.isDeleted && local != null -> {
                        entryDao.hardDeleteById(remote.id)
                    }
                    remote.isDeleted -> Unit
                    local == null || remote.cloudVersion > local.cloudVersion || remote.updatedAt > local.updatedAt -> {
                        entryDao.upsert(
                            EntryEntity(
                                id = remote.id,
                                type = remote.type,
                                title = remote.title,
                                description = remote.description,
                                localImagePath = local?.localImagePath ?: remote.localImagePath,
                                thumbnailPath = local?.thumbnailPath ?: remote.thumbnailPath,
                                cloudImageUrl = remote.cloudImageUrl,
                                extraImagesJson = remote.extraImagesJson,
                                categoryId = remote.categoryId,
                                price = remote.price,
                                color = remote.color,
                                isPinned = remote.isPinned,
                                isArchived = remote.isArchived,
                                isDeleted = false,
                                isCompleted = remote.isCompleted,
                                checklistJson = remote.checklistJson,
                                createdAt = remote.createdAt,
                                updatedAt = remote.updatedAt,
                                syncStatus = SyncStatus.SYNCED.value,
                                localVersion = local?.localVersion ?: remote.localVersion,
                                cloudVersion = remote.cloudVersion
                            )
                        )
                    }
                }
            }
        }
    }

    private suspend fun processQueueItem(deviceId: String, item: SyncQueueEntity): Boolean {
        return try {
            when (item.entityType) {
                SnapKeepRepository.ENTITY_TYPE_CATEGORY -> processCategoryQueueItem(deviceId, item)
                else -> processEntryQueueItem(deviceId, item)
            }
        } catch (t: Throwable) {
            markQueueRetry(item, t.message ?: "Unexpected sync error")
            false
        }
    }

    private suspend fun processCategoryQueueItem(deviceId: String, item: SyncQueueEntity): Boolean {
        val op = SyncOperation.fromValue(item.operation)
        if (op == SyncOperation.DELETE) {
            val res = cloudBackend.deleteCategory(deviceId, item.entityId)
            if (res.isFailure) {
                markQueueRetry(item, res.exceptionOrNull()?.message)
                return false
            }
            syncQueueDao.deleteById(item.id)
            return true
        }

        val current = categoryDao.getById(item.entityId)
        if (current == null) {
            syncQueueDao.deleteById(item.id)
            return true
        }
        val res = cloudBackend.upsertCategory(deviceId, current)
        if (res.isFailure) {
            markQueueRetry(item, res.exceptionOrNull()?.message)
            return false
        }
        val newCloudVersion = res.getOrThrow()
        database.withTransaction {
            val latest = categoryDao.getById(current.id)
            if (latest != null && latest.localVersion == current.localVersion) {
                categoryDao.upsert(
                    latest.copy(
                        syncStatus = SyncStatus.SYNCED.value,
                        cloudVersion = newCloudVersion
                    )
                )
                syncQueueDao.deleteById(item.id)
            }
        }
        return true
    }

    private suspend fun processEntryQueueItem(deviceId: String, item: SyncQueueEntity): Boolean {
        val op = SyncOperation.fromValue(item.operation)
        val current = entryDao.getById(item.entityId)

        if (op == SyncOperation.DELETE || current?.isDeleted == true) {
            val res = cloudBackend.deleteEntry(deviceId, item.entityId)
            if (res.isFailure) {
                markQueueRetry(item, res.exceptionOrNull()?.message)
                return false
            }
            database.withTransaction {
                val latest = entryDao.getById(item.entityId)
                if (latest == null) {
                    syncQueueDao.deleteById(item.id)
                } else if (latest.isDeleted) {
                    entryDao.upsert(latest.copy(syncStatus = SyncStatus.SYNCED.value))
                    syncQueueDao.deleteById(item.id)
                }
            }
            return true
        }

        if (current == null) {
            syncQueueDao.deleteById(item.id)
            return true
        }

        // Upload image first if local image exists and has not been uploaded yet
        var entryToUpload = current
        if (!current.localImagePath.isNullOrBlank() && current.cloudImageUrl.isNullOrBlank()) {
            val imgResult = cloudBackend.uploadImage(deviceId, current.id, current.localImagePath)
            if (imgResult.isFailure) {
                val errorMsg = imgResult.exceptionOrNull()?.message ?: "Image upload failed"
                markEntrySyncError(current, errorMsg)
                markQueueRetry(item, errorMsg)
                return false
            }
            val cloudUrl = imgResult.getOrThrow()
            entryToUpload = current.copy(cloudImageUrl = cloudUrl)
            entryDao.upsert(entryToUpload)
        }

        val pushResult = cloudBackend.upsertEntry(deviceId, entryToUpload)
        if (pushResult.isFailure) {
            val errorMsg = pushResult.exceptionOrNull()?.message ?: "Entry sync failed"
            markEntrySyncError(entryToUpload, errorMsg)
            markQueueRetry(item, errorMsg)
            return false
        }

        val newCloudVersion = pushResult.getOrThrow()
        database.withTransaction {
            val latest = entryDao.getById(current.id)
            if (latest != null && latest.localVersion == current.localVersion) {
                entryDao.upsert(
                    latest.copy(
                        cloudImageUrl = entryToUpload.cloudImageUrl,
                        syncStatus = SyncStatus.SYNCED.value,
                        cloudVersion = newCloudVersion
                    )
                )
                syncQueueDao.deleteById(item.id)
            }
        }
        return true
    }

    private suspend fun markEntrySyncError(entry: EntryEntity, error: String) {
        val latest = entryDao.getById(entry.id) ?: return
        if (latest.localVersion == entry.localVersion) {
            entryDao.upsert(latest.copy(syncStatus = SyncStatus.SYNC_ERROR.value))
        }
        _lastError.value = error
    }

    private suspend fun markQueueRetry(item: SyncQueueEntity, error: String?) {
        _lastError.value = error
        syncQueueDao.upsert(
            item.copy(
                retryCount = item.retryCount + 1,
                lastError = error
            )
        )
    }
}
