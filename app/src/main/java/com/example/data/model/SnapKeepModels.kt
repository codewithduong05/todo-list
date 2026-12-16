package com.example.data.model

import kotlinx.serialization.Serializable

enum class EntryType(val value: String) {
    NOTE("note"),
    PRODUCT("product"),
    TASK("task");

    companion object {
        fun fromValue(value: String?): EntryType =
            entries.firstOrNull { it.value == value } ?: NOTE
    }
}

@Serializable
data class ChecklistItemDto(
    val id: String,
    val text: String,
    val isDone: Boolean = false
)

enum class SyncStatus(val value: String) {
    PENDING_CREATE("pending_create"),
    PENDING_UPDATE("pending_update"),
    PENDING_DELETE("pending_delete"),
    SYNCED("synced"),
    SYNC_ERROR("sync_error");

    val isPending: Boolean
        get() = this == PENDING_CREATE || this == PENDING_UPDATE || this == PENDING_DELETE || this == SYNC_ERROR

    companion object {
        fun fromValue(value: String?): SyncStatus =
            entries.firstOrNull { it.value == value } ?: PENDING_CREATE
    }
}

enum class SyncOperation(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete");

    companion object {
        fun fromValue(value: String?): SyncOperation =
            entries.firstOrNull { it.value == value } ?: UPDATE
    }
}

@Serializable
data class EntryBackupDto(
    val id: String,
    val type: String,
    val title: String,
    val description: String,
    val localImagePath: String? = null,
    val thumbnailPath: String? = null,
    val cloudImageUrl: String? = null,
    val extraImagesJson: String = "[]",
    val categoryId: String? = null,
    val price: Double? = null,
    val color: String = "default",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isDeleted: Boolean = false,
    val isCompleted: Boolean = false,
    val checklistJson: String = "[]",
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String,
    val localVersion: Int,
    val cloudVersion: Int
)

@Serializable
data class CategoryBackupDto(
    val id: String,
    val name: String,
    val color: String = "default",
    val createdAt: Long,
    val updatedAt: Long,
    val localVersion: Int = 1,
    val cloudVersion: Int = 0
)

@Serializable
data class SnapKeepBackupPayload(
    val schemaVersion: Int = 1,
    val exportedAt: Long,
    val deviceVaultId: String,
    val categories: List<CategoryBackupDto>,
    val entries: List<EntryBackupDto>
)
