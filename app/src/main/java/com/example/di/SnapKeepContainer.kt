package com.example.di

import android.content.Context
import com.example.data.local.SnapKeepDatabase
import com.example.data.media.ImageStorageManager
import com.example.data.repository.SnapKeepRepository
import com.example.data.sync.AndroidConnectivityMonitor
import com.example.data.sync.LocalOnlyCloudBackend
import com.example.data.sync.SyncManager

class SnapKeepContainer(context: Context) {
    val database: SnapKeepDatabase = SnapKeepDatabase.getInstance(context)
    val imageStorage: ImageStorageManager = ImageStorageManager(context)
    val repository: SnapKeepRepository = SnapKeepRepository(database, imageStorage)
    val connectivityMonitor = AndroidConnectivityMonitor(context)
    val cloudBackend = LocalOnlyCloudBackend()
    val syncManager: SyncManager = SyncManager(
        database = database,
        repository = repository,
        connectivityMonitor = connectivityMonitor,
        cloudBackend = cloudBackend
    ).apply {
        startAutoSyncObserver()
    }
}
