package com.example.ui.navigation

import kotlinx.serialization.Serializable

sealed interface SnapKeepRoute {
    @Serializable
    data object Home : SnapKeepRoute

    @Serializable
    data object Products : SnapKeepRoute

    @Serializable
    data object Categories : SnapKeepRoute

    @Serializable
    data object Settings : SnapKeepRoute

    @Serializable
    data class EntryDetail(val entryId: String) : SnapKeepRoute

    @Serializable
    data class EntryEditor(
        val entryType: String,
        val entryId: String? = null,
        val defaultCategoryId: String? = null
    ) : SnapKeepRoute
}
