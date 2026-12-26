package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.EntryEntity
import com.example.data.media.ImageStorageManager
import com.example.data.model.EntryType
import com.example.data.repository.SnapKeepRepository
import com.example.data.sync.SyncManager
import com.example.data.sync.SyncState
import com.example.di.SnapKeepContainer
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

enum class HomeFilter {
    ALL, NOTES, PRODUCTS, TASKS, ARCHIVED, TRASH
}

data class HomeUiState(
    val entries: List<EntryEntity> = emptyList(),
    val pinnedEntries: List<EntryEntity> = emptyList(),
    val regularEntries: List<EntryEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val categoryMap: Map<String, CategoryEntity> = emptyMap(),
    val searchQuery: String = "",
    val activeFilter: HomeFilter = HomeFilter.ALL,
    val selectedCategoryId: String? = null,
    val isGridView: Boolean = true
)

data class ProductsUiState(
    val products: List<EntryEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val categoryMap: Map<String, CategoryEntity> = emptyMap(),
    val selectedCategoryId: String? = null,
    val searchQuery: String = "",
    val totalValue: Double = 0.0
)

data class SettingsUiState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val syncState: SyncState = SyncState(),
    val storageBytes: Long = 0L,
    val deviceVaultId: String = ""
)

class SnapKeepViewModel(
    private val repository: SnapKeepRepository,
    private val syncManager: SyncManager,
    private val imageStorage: ImageStorageManager
) : ViewModel() {

    private val _searchQuery = MutableStateFlow("")
    private val _homeFilter = MutableStateFlow(HomeFilter.ALL)
    private val _selectedCategoryId = MutableStateFlow<String?>(null)
    private val _productsCategoryId = MutableStateFlow<String?>(null)
    private val _productsSearch = MutableStateFlow("")
    private val _storageBytes = MutableStateFlow(0L)
    private val _deviceVaultId = MutableStateFlow("")
    private val _events = MutableSharedFlow<String>()
    val events = _events.asSharedFlow()

    val syncState: StateFlow<SyncState> = syncManager.syncState

    val themePreference: StateFlow<ThemePreference> = repository.themePreference
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ThemePreference.SYSTEM)

    val categories: StateFlow<List<CategoryEntity>> = repository.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentPrices: StateFlow<List<Long>> = repository.recentPrices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeUiState: StateFlow<HomeUiState> = combine(
        repository.activeEntries,
        repository.archivedEntries,
        repository.deletedEntries,
        repository.categories,
        combine(_searchQuery, _homeFilter, _selectedCategoryId, repository.isGridView) { q, f, cat, grid ->
            HomeQueryParams(q, f, cat, grid)
        }
    ) { active, archived, deleted, cats, params ->
        val source = when (params.filter) {
            HomeFilter.ALL -> active
            HomeFilter.NOTES -> active.filter { it.type == EntryType.NOTE.value }
            HomeFilter.PRODUCTS -> active.filter { it.type == EntryType.PRODUCT.value }
            HomeFilter.TASKS -> active.filter { it.type == EntryType.TASK.value }
            HomeFilter.ARCHIVED -> archived
            HomeFilter.TRASH -> deleted
        }
        val catMap = cats.associateBy { it.id }
        val q = params.query.trim().lowercase()
        val filtered = source.filter { entry ->
            val matchesCat = params.categoryId == null || entry.categoryId == params.categoryId
            val catName = entry.categoryId?.let { catMap[it]?.name?.lowercase() }.orEmpty()
            val matchesQuery = q.isEmpty() ||
                entry.title.lowercase().contains(q) ||
                entry.description.lowercase().contains(q) ||
                catName.contains(q)
            matchesCat && matchesQuery
        }
        val pinned = if (params.filter == HomeFilter.ARCHIVED || params.filter == HomeFilter.TRASH) {
            emptyList()
        } else {
            filtered.filter { it.isPinned }
        }
        val regular = if (pinned.isEmpty()) filtered else filtered.filterNot { it.isPinned }

        HomeUiState(
            entries = filtered,
            pinnedEntries = pinned,
            regularEntries = regular,
            categories = cats,
            categoryMap = catMap,
            searchQuery = params.query,
            activeFilter = params.filter,
            selectedCategoryId = params.categoryId,
            isGridView = params.isGrid
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    val productsUiState: StateFlow<ProductsUiState> = combine(
        repository.activeProducts,
        repository.categories,
        _productsCategoryId,
        _productsSearch
    ) { products, cats, selectedCat, query ->
        val catMap = cats.associateBy { it.id }
        val q = query.trim().lowercase()
        val filtered = products.filter { item ->
            val matchesCat = selectedCat == null || item.categoryId == selectedCat
            val catName = item.categoryId?.let { catMap[it]?.name?.lowercase() }.orEmpty()
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase().contains(q) ||
                item.description.lowercase().contains(q) ||
                catName.contains(q)
            matchesCat && matchesQuery
        }
        ProductsUiState(
            products = filtered,
            categories = cats,
            categoryMap = catMap,
            selectedCategoryId = selectedCat,
            searchQuery = query,
            totalValue = filtered.sumOf { it.price ?: 0.0 }
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ProductsUiState())

    val settingsUiState: StateFlow<SettingsUiState> = combine(
        themePreference,
        syncState,
        _storageBytes,
        _deviceVaultId
    ) { theme, sync, bytes, vaultId ->
        SettingsUiState(
            themePreference = theme,
            syncState = sync,
            storageBytes = bytes,
            deviceVaultId = vaultId
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    val categoryEntryCounts: StateFlow<Map<String, Int>> = repository.activeEntries
        .combine(repository.categories) { entries, cats ->
            cats.associate { cat ->
                cat.id to entries.count { it.categoryId == cat.id }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    fun refreshStorageInfo() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            _storageBytes.value = imageStorage.calculateSavedStorageBytes()
            _deviceVaultId.value = repository.getOrCreateDeviceVaultId()
        }
    }

    fun observeEntry(id: String) = repository.observeEntry(id)

    suspend fun getEntry(id: String): EntryEntity? = repository.getEntry(id)

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setHomeFilter(filter: HomeFilter) {
        _homeFilter.value = filter
    }

    fun setSelectedCategoryId(categoryId: String?) {
        _selectedCategoryId.value = categoryId
    }

    fun setProductsSearch(query: String) {
        _productsSearch.value = query
    }

    fun setProductsCategoryId(categoryId: String?) {
        _productsCategoryId.value = categoryId
    }

    fun toggleGridView() {
        val next = !homeUiState.value.isGridView
        viewModelScope.launch {
            repository.setGridView(next)
        }
    }

    fun saveEntry(
        id: String?,
        type: EntryType,
        title: String,
        description: String,
        localImagePath: String?,
        thumbnailPath: String?,
        extraImagesJson: String = "[]",
        categoryId: String?,
        price: Double?,
        color: String,
        isPinned: Boolean,
        isCompleted: Boolean = false,
        checklistJson: String = "[]",
        onSaved: (EntryEntity) -> Unit = {}
    ) {
        viewModelScope.launch {
            val saved = repository.saveEntry(
                id = id,
                type = type,
                title = title,
                description = description,
                localImagePath = localImagePath,
                thumbnailPath = thumbnailPath,
                extraImagesJson = extraImagesJson,
                categoryId = categoryId,
                price = price,
                color = color,
                isPinned = isPinned,
                isCompleted = isCompleted,
                checklistJson = checklistJson
            )
            onSaved(saved)
            syncManager.syncNow()
        }
    }

    fun togglePin(entryId: String) {
        viewModelScope.launch {
            repository.togglePin(entryId)
            syncManager.syncNow()
        }
    }

    fun toggleTaskCompleted(entryId: String) {
        viewModelScope.launch {
            repository.toggleTaskCompleted(entryId)
            syncManager.syncNow()
        }
    }

    fun toggleChecklistItem(entryId: String, itemId: String) {
        viewModelScope.launch {
            repository.toggleChecklistItem(entryId, itemId)
            syncManager.syncNow()
        }
    }

    fun toggleArchive(entryId: String) {
        viewModelScope.launch {
            repository.toggleArchive(entryId)
            syncManager.syncNow()
        }
    }

    fun softDelete(entryId: String) {
        viewModelScope.launch {
            repository.softDeleteEntry(entryId)
            syncManager.syncNow()
        }
    }

    fun restore(entryId: String) {
        viewModelScope.launch {
            repository.restoreEntry(entryId)
            syncManager.syncNow()
        }
    }

    fun permanentlyDelete(entryId: String) {
        viewModelScope.launch {
            repository.permanentlyDeleteEntry(entryId)
            refreshStorageInfo()
            syncManager.syncNow()
        }
    }

    fun saveCategory(id: String?, name: String, color: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.saveCategory(id = id, name = name, color = color)
            syncManager.syncNow()
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCategory(categoryId)
            if (_selectedCategoryId.value == categoryId) _selectedCategoryId.value = null
            if (_productsCategoryId.value == categoryId) _productsCategoryId.value = null
            syncManager.syncNow()
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            repository.setThemePreference(preference)
        }
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            syncManager.syncNow()
        }
    }

    fun createCameraCaptureUri(entryId: String): Pair<Uri, File> =
        imageStorage.createCameraCaptureUri(entryId)

    suspend fun importGalleryImage(uri: Uri, entryId: String) =
        imageStorage.importAndCompressUri(uri, entryId)

    suspend fun compressCameraImage(file: File, entryId: String) =
        imageStorage.compressCapturedFile(file, entryId)

    suspend fun exportBackupJson(): String = repository.exportBackupJson()

    suspend fun importBackupJson(rawJson: String): Pair<Int, Int> {
        val result = repository.importBackupJson(rawJson)
        refreshStorageInfo()
        return result
    }

    suspend fun clearTempCache(): Long = imageStorage.clearTemporaryCache()

    fun clearAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
            refreshStorageInfo()
        }
    }

    private data class HomeQueryParams(
        val query: String,
        val filter: HomeFilter,
        val categoryId: String?,
        val isGrid: Boolean
    )

    companion object {
        fun factory(container: SnapKeepContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SnapKeepViewModel(
                        repository = container.repository,
                        syncManager = container.syncManager,
                        imageStorage = container.imageStorage
                    ) as T
                }
            }
    }
}
