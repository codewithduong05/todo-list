package com.example.di

import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import coil.request.CachePolicy
import com.example.data.local.SnapKeepDatabase
import com.example.data.media.ImageStorageManager
import com.example.data.repository.SnapKeepRepository
import com.example.data.sync.AndroidConnectivityMonitor
import com.example.data.sync.LocalOnlyCloudBackend
import com.example.data.sync.SyncManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SnapKeepContainer private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: SnapKeepDatabase by lazy { SnapKeepDatabase.getInstance(appContext) }
    val imageStorage: ImageStorageManager by lazy { ImageStorageManager(appContext) }
    val repository: SnapKeepRepository by lazy { SnapKeepRepository(database, imageStorage) }
    val connectivityMonitor by lazy { AndroidConnectivityMonitor(appContext, ioScope) }
    val cloudBackend by lazy { LocalOnlyCloudBackend() }
    val syncManager: SyncManager by lazy {
        SyncManager(
            database = database,
            repository = repository,
            connectivityMonitor = connectivityMonitor,
            cloudBackend = cloudBackend,
            scope = ioScope
        )
    }

    init {
        // Warm up Coil ImageLoader, Room, and ConnectivityMonitor off the main thread after startup
        ioScope.launch {
            configureImageLoader(appContext)
            syncManager.startAutoSyncObserver()
        }
    }

    private fun configureImageLoader(context: Context) {
        val loader = ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder(context)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("coil_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .crossfade(false)
            .diskCachePolicy(CachePolicy.ENABLED)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .build()
        Coil.setImageLoader(loader)
    }

    companion object {
        @Volatile
        private var INSTANCE: SnapKeepContainer? = null

        fun getInstance(context: Context): SnapKeepContainer {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SnapKeepContainer(context).also { INSTANCE = it }
            }
        }
    }
}
