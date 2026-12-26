package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.SnapKeepDatabase
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.model.ChecklistItemDto
import com.example.data.model.EntryBackupDto
import com.example.data.model.EntryType
import com.example.data.model.SyncStatus
import com.example.data.repository.SnapKeepRepository
import com.example.data.repository.parseChecklist
import com.example.data.sync.CloudSyncBackend
import com.example.data.sync.ConnectivityMonitor
import com.example.data.sync.SyncManager
import com.example.ui.components.RoundingLabelKey
import com.example.ui.components.buildSmartVndScaleSuggestions
import com.example.ui.components.buildVndRoundingSuggestions
import com.example.ui.components.filterMatchingRecentPrices
import com.example.ui.components.formatPrice
import com.example.ui.components.formatVndWords
import com.example.ui.components.parsePriceInput
import com.example.ui.components.roundVnd
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SnapKeepSyncAndRepositoryTest {

    private lateinit var database: SnapKeepDatabase
    private lateinit var repository: SnapKeepRepository
    private lateinit var connectivity: FakeConnectivityMonitor
    private lateinit var fakeCloud: FakeCloudBackend
    private lateinit var syncManager: SyncManager
    private lateinit var syncScope: CoroutineScope
    private var fakeTime = 1_700_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SnapKeepDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = SnapKeepRepository(database, imageStorage = null) { fakeTime += 1000L; fakeTime }
        connectivity = FakeConnectivityMonitor(initialOnline = false)
        fakeCloud = FakeCloudBackend()
        syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        syncManager = SyncManager(
            database = database,
            repository = repository,
            connectivityMonitor = connectivity,
            cloudBackend = fakeCloud,
            scope = syncScope,
            clock = { fakeTime }
        )
    }

    @After
    fun tearDown() {
        runBlocking {
            syncScope.coroutineContext[Job]?.cancelAndJoin()
        }
        database.close()
    }

    @Test
    fun offlineNoteCreatePersistsLocallyWithPendingStatus() = runTest {
        val created = repository.saveEntry(
            type = EntryType.NOTE,
            title = "Offline Shopping List",
            description = "Coffee beans, oats",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = null,
            color = "cream",
            isPinned = true
        )

        val stored = repository.getEntry(created.id)
        assertNotNull(stored)
        assertEquals("Offline Shopping List", stored?.title)
        assertEquals(SyncStatus.PENDING_CREATE.value, stored?.syncStatus)
        assertEquals(1, stored?.localVersion)
        assertEquals(1, repository.pendingQueueCount.first())
    }

    @Test
    fun multipleOfflineEditsCoalesceQueueAndSyncLatestStateOnly() = runTest {
        val product = repository.saveEntry(
            type = EntryType.PRODUCT,
            title = "Desk Lamp v1",
            description = "Initial draft",
            localImagePath = "/tmp/lamp.jpg",
            thumbnailPath = "/tmp/thumb_lamp.jpg",
            categoryId = null,
            price = 25.0,
            color = "default"
        )
        repository.saveEntry(
            id = product.id,
            type = EntryType.PRODUCT,
            title = "Desk Lamp v2",
            description = "Warm LED",
            localImagePath = "/tmp/lamp.jpg",
            thumbnailPath = "/tmp/thumb_lamp.jpg",
            categoryId = null,
            price = 29.5,
            color = "peach"
        )
        repository.saveEntry(
            id = product.id,
            type = EntryType.PRODUCT,
            title = "Desk Lamp Final",
            description = "Matte black LED",
            localImagePath = "/tmp/lamp.jpg",
            thumbnailPath = "/tmp/thumb_lamp.jpg",
            categoryId = null,
            price = 34.0,
            color = "peach"
        )

        // Coalesced into a single pending queue entry
        assertEquals(1, repository.pendingQueueCount.first())
        val localLatest = repository.getEntry(product.id)!!
        assertEquals(3, localLatest.localVersion)
        assertEquals("Desk Lamp Final", localLatest.title)

        // Come online and sync
        connectivity.isOnline.value = true
        val synced = syncManager.syncNow()
        assertTrue(synced)
        assertEquals(0, repository.pendingQueueCount.first())
        assertEquals(1, fakeCloud.upsertCalls.get())
        assertEquals("Desk Lamp Final", fakeCloud.remoteEntries[product.id]?.title)

        val afterSync = repository.getEntry(product.id)!!
        assertEquals(SyncStatus.SYNCED.value, afterSync.syncStatus)
        assertEquals("https://cloud.example/img/${product.id}.jpg", afterSync.cloudImageUrl)
        assertEquals("/tmp/lamp.jpg", afterSync.localImagePath)
    }

    @Test
    fun batchOfflineProductsSyncWithoutDuplicates() = runTest {
        val ids = (1..10).map { i ->
            repository.saveEntry(
                type = EntryType.PRODUCT,
                title = "Product $i",
                description = "Offline batch item",
                localImagePath = "/tmp/p_$i.jpg",
                thumbnailPath = "/tmp/t_$i.jpg",
                categoryId = null,
                price = i * 10.0,
                color = "default"
            ).id
        }

        assertEquals(10, repository.pendingQueueCount.first())
        connectivity.isOnline.value = true
        assertTrue(syncManager.syncNow())

        assertEquals(0, repository.pendingQueueCount.first())
        assertEquals(10, fakeCloud.remoteEntries.size)
        ids.forEach { id ->
            assertEquals(SyncStatus.SYNCED.value, repository.getEntry(id)?.syncStatus)
        }
    }

    @Test
    fun imageUploadFailureKeepsLocalImageAndRetriesSuccessfully() = runTest {
        val product = repository.saveEntry(
            type = EntryType.PRODUCT,
            title = "Camera Lens",
            description = "50mm f/1.8",
            localImagePath = "/tmp/lens.jpg",
            thumbnailPath = "/tmp/thumb_lens.jpg",
            categoryId = null,
            price = 199.0,
            color = "sky"
        )

        connectivity.isOnline.value = true
        fakeCloud.failImageUpload = true

        val firstAttempt = syncManager.syncNow()
        assertFalse(firstAttempt)
        val failedEntry = repository.getEntry(product.id)!!
        assertEquals(SyncStatus.SYNC_ERROR.value, failedEntry.syncStatus)
        assertEquals("/tmp/lens.jpg", failedEntry.localImagePath)
        assertEquals(1, repository.pendingQueueCount.first())

        // Network/backend recovers -> retry succeeds without duplicate
        fakeCloud.failImageUpload = false
        val retryAttempt = syncManager.syncNow()
        assertTrue(retryAttempt)
        assertEquals(SyncStatus.SYNCED.value, repository.getEntry(product.id)?.syncStatus)
        assertEquals(0, repository.pendingQueueCount.first())
    }

    @Test
    fun offlineDeletePreventsResurrectionFromRemotePull() = runTest {
        val item = repository.saveEntry(
            type = EntryType.NOTE,
            title = "Temporary Note",
            description = "Will be deleted offline",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = null,
            color = "default"
        )

        connectivity.isOnline.value = true
        assertTrue(syncManager.syncNow())

        // Go offline and delete
        connectivity.isOnline.value = false
        repository.softDeleteEntry(item.id)
        assertTrue(repository.getEntry(item.id)!!.isDeleted)

        // Come back online -> sync pulls older remote state first, must NOT resurrect deleted item
        connectivity.isOnline.value = true
        assertTrue(syncManager.syncNow())
        assertNull(fakeCloud.remoteEntries[item.id])
        assertEquals(SyncStatus.SYNCED.value, repository.getEntry(item.id)?.syncStatus)
        assertTrue(repository.activeEntries.first().none { it.id == item.id })
    }

    @Test
    fun concurrentSyncTriggersRunSingleFlightWithoutOverlap() = runTest {
        repository.saveEntry(
            type = EntryType.NOTE,
            title = "Concurrency Test",
            description = "Switch Wi-Fi and cellular",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = null,
            color = "mint"
        )

        connectivity.isOnline.value = true
        fakeCloud.artificialDelayMs = 40L

        val results = listOf(
            async { syncManager.syncNow() },
            async { syncManager.syncNow() },
            async { syncManager.syncNow() }
        ).awaitAll()

        assertEquals(1, results.count { it })
        assertEquals(1, fakeCloud.upsertCalls.get())
    }

    @Test
    fun backupExportAndImportRoundTripsCategoriesAndEntries() = runTest {
        val cat = repository.saveCategory(name = "Electronics", color = "sky")
        val note = repository.saveEntry(
            type = EntryType.NOTE,
            title = "Warranty Note",
            description = "2 years coverage",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = cat.id,
            price = null,
            color = "sky"
        )

        val json = repository.exportBackupJson()
        repository.clearAllLocalData()
        assertTrue(repository.activeEntries.first().isEmpty())

        val (importedEntries, importedCategories) = repository.importBackupJson(json)
        assertEquals(1, importedEntries)
        assertEquals(1, importedCategories)
        assertEquals("Warranty Note", repository.getEntry(note.id)?.title)
    }

    @Test
    fun taskChecklistStepsAutoCompleteTaskWhenAllDone() = runTest {
        val steps = listOf(
            ChecklistItemDto(id = "s1", text = "Chụp ảnh sản phẩm", isDone = false),
            ChecklistItemDto(id = "s2", text = "Nhập giá làm tròn", isDone = false)
        )
        val task = repository.saveEntry(
            type = EntryType.TASK,
            title = "Đăng bán bàn phím",
            description = "",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = null,
            color = "mint",
            checklistJson = Json.encodeToString(steps)
        )

        repository.toggleChecklistItem(task.id, "s1")
        val afterFirst = repository.getEntry(task.id)!!
        assertFalse(afterFirst.isCompleted)
        assertEquals(1, parseChecklist(afterFirst.checklistJson).count { it.isDone })

        repository.toggleChecklistItem(task.id, "s2")
        val afterSecond = repository.getEntry(task.id)!!
        assertTrue(afterSecond.isCompleted)
        assertEquals(2, parseChecklist(afterSecond.checklistJson).count { it.isDone })
    }

    @Test
    fun vndFormattingUsesSpacesAndRoundingRoundsCleanly() {
        assertEquals("150 000 ₫", formatPrice(150000.0))
        assertEquals("1 250 000 ₫", formatPrice(1250000.0))
        assertEquals(150000.0, parsePriceInput("150 000 ₫")!!, 0.01)
        assertEquals(150_000L, roundVnd(148_400.0, 10_000L))
        assertEquals(200_000L, roundVnd(189_000.0, 50_000L))
        assertEquals(123_000L, roundVnd(123_450.0, 1_000L))
    }

    @Test
    fun smartVndSuggestionsAndHistoryMatchingWorkAccurately() = runTest {
        assertEquals(
            listOf(45_000L, 450_000L, 4_500_000L),
            buildSmartVndScaleSuggestions("45")
        )
        assertEquals(
            listOf(12_500L, 125_000L, 1_250_000L),
            buildSmartVndScaleSuggestions("1250")
        )

        val rounding = buildVndRoundingSuggestions(148_400L)
        assertEquals(listOf(148_000L, 150_000L, 100_000L), rounding.map { it.targetAmount })
        assertEquals(RoundingLabelKey.STEP_1K, rounding.first().labelKey)

        assertEquals("150 nghìn đồng", formatVndWords(150_000L, isVietnamese = true))
        assertEquals("1,25 triệu đồng", formatVndWords(1_250_000L, isVietnamese = true))

        // Real SQLite recentPrices query ordering & deduplication
        repository.saveEntry(
            type = EntryType.PRODUCT,
            title = "Item A",
            description = "",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = 55_000.0,
            color = "default"
        )
        repository.saveEntry(
            type = EntryType.PRODUCT,
            title = "Item B",
            description = "",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = 150_000.0,
            color = "default"
        )
        repository.saveEntry(
            type = EntryType.PRODUCT,
            title = "Item C",
            description = "",
            localImagePath = null,
            thumbnailPath = null,
            categoryId = null,
            price = 150_000.0,
            color = "default"
        )
        val recent = repository.recentPrices.first()
        assertEquals(listOf(150_000L, 55_000L), recent)
        assertEquals(listOf(150_000L), filterMatchingRecentPrices(recent, "15"))
    }

    private class FakeConnectivityMonitor(initialOnline: Boolean) : ConnectivityMonitor {
        override val isOnline = MutableStateFlow(initialOnline)
    }

    private class FakeCloudBackend : CloudSyncBackend {
        override val isConfigured: Boolean = true
        var failImageUpload: Boolean = false
        var artificialDelayMs: Long = 0L
        val upsertCalls = AtomicInteger(0)
        val remoteEntries = mutableMapOf<String, EntryBackupDto>()

        override suspend fun isReachable(): Boolean = true

        override suspend fun uploadImage(
            deviceVaultId: String,
            entryId: String,
            localImagePath: String
        ): Result<String> {
            if (artificialDelayMs > 0) delay(artificialDelayMs)
            return if (failImageUpload) {
                Result.failure(RuntimeException("Simulated network drop during upload"))
            } else {
                Result.success("https://cloud.example/img/$entryId.jpg")
            }
        }

        override suspend fun upsertEntry(deviceVaultId: String, entry: EntryEntity): Result<Int> {
            if (artificialDelayMs > 0) delay(artificialDelayMs)
            upsertCalls.incrementAndGet()
            val nextCloudVersion = (remoteEntries[entry.id]?.cloudVersion ?: 0) + 1
            remoteEntries[entry.id] = EntryBackupDto(
                id = entry.id,
                type = entry.type,
                title = entry.title,
                description = entry.description,
                localImagePath = null,
                thumbnailPath = null,
                cloudImageUrl = entry.cloudImageUrl,
                categoryId = entry.categoryId,
                price = entry.price,
                color = entry.color,
                isPinned = entry.isPinned,
                isArchived = entry.isArchived,
                isDeleted = entry.isDeleted,
                createdAt = entry.createdAt,
                updatedAt = entry.updatedAt,
                syncStatus = SyncStatus.SYNCED.value,
                localVersion = entry.localVersion,
                cloudVersion = nextCloudVersion
            )
            return Result.success(nextCloudVersion)
        }

        override suspend fun deleteEntry(deviceVaultId: String, entryId: String): Result<Unit> {
            remoteEntries.remove(entryId)
            return Result.success(Unit)
        }

        override suspend fun upsertCategory(deviceVaultId: String, category: CategoryEntity): Result<Int> =
            Result.success(category.cloudVersion + 1)

        override suspend fun deleteCategory(deviceVaultId: String, categoryId: String): Result<Unit> =
            Result.success(Unit)

        override suspend fun pullEntries(
            deviceVaultId: String,
            sinceUpdatedAt: Long
        ): Result<List<EntryBackupDto>> = Result.success(remoteEntries.values.toList())
    }
}
