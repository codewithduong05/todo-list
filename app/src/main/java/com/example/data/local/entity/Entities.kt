package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "entries",
    indices = [
        Index(value = ["type"]),
        Index(value = ["categoryId"]),
        Index(value = ["isPinned"]),
        Index(value = ["isArchived"]),
        Index(value = ["isDeleted"]),
        Index(value = ["syncStatus"]),
        Index(value = ["updatedAt"])
    ]
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val type: String,
    val title: String,
    val description: String,
    val localImagePath: String?,
    val thumbnailPath: String?,
    val cloudImageUrl: String?,
    val extraImagesJson: String = "[]",
    val categoryId: String?,
    val price: Double?,
    val color: String,
    val isPinned: Boolean,
    val isArchived: Boolean,
    val isDeleted: Boolean,
    val isCompleted: Boolean = false,
    val checklistJson: String = "[]",
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String,
    val localVersion: Int,
    val cloudVersion: Int
)

@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["name"]),
        Index(value = ["syncStatus"])
    ]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: String,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String,
    val localVersion: Int,
    val cloudVersion: Int
)

@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["entityId"]),
        Index(value = ["createdAt"])
    ]
)
data class SyncQueueEntity(
    @PrimaryKey val id: String,
    val entityId: String,
    val entityType: String,
    val operation: String,
    val payload: String,
    val createdAt: Long,
    val retryCount: Int,
    val lastError: String?
)

@Entity(tableName = "app_settings")
data class AppSettingEntity(
    @PrimaryKey val key: String,
    val value: String
)
