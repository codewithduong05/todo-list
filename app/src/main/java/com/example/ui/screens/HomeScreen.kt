package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.entity.EntryEntity
import com.example.data.sync.SyncState
import com.example.ui.components.EntryCard
import com.example.ui.components.SyncStatusBanner
import com.example.ui.components.SyncStatusPill
import com.example.ui.viewmodel.HomeFilter
import com.example.ui.viewmodel.HomeUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    syncState: SyncState,
    onSearchQueryChange: (String) -> Unit,
    onFilterChange: (HomeFilter) -> Unit,
    onCategorySelect: (String?) -> Unit,
    onToggleGridView: () -> Unit,
    onEntryClick: (String) -> Unit,
    onToggleTaskDone: (String) -> Unit,
    onNewNote: () -> Unit,
    onNewProduct: () -> Unit,
    onNewTask: () -> Unit,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchExpanded by remember { mutableStateOf(false) }
    var fabMenuOpen by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_snapkeep_fg),
                            contentDescription = stringResource(R.string.app_name),
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                        )
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (searchExpanded && uiState.searchQuery.isNotEmpty()) {
                                onSearchQueryChange("")
                            }
                            searchExpanded = !searchExpanded
                        },
                        modifier = Modifier.testTag("home_search_button")
                    ) {
                        Icon(
                            imageVector = if (searchExpanded) Icons.Filled.Close else Icons.Filled.Search,
                            contentDescription = stringResource(R.string.search_hint),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(
                        onClick = onToggleGridView,
                        modifier = Modifier.testTag("home_toggle_view_button")
                    ) {
                        Icon(
                            imageVector = if (uiState.isGridView) Icons.AutoMirrored.Filled.ViewList else Icons.Filled.GridView,
                            contentDescription = if (uiState.isGridView) {
                                stringResource(R.string.toggle_list_view)
                            } else {
                                stringResource(R.string.toggle_grid_view)
                            },
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    SyncStatusPill(
                        syncState = syncState,
                        onClick = onSyncClick,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )

            AnimatedVisibility(visible = searchExpanded || uiState.searchQuery.isNotEmpty()) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    singleLine = true,
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = null)
                    },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchQueryChange("") }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.action_clear_search)
                                )
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("home_search_input")
                )
            }

            SyncStatusBanner(
                syncState = syncState,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(HomeFilter.entries) { filter ->
                    val label = when (filter) {
                        HomeFilter.ALL -> stringResource(R.string.filter_all)
                        HomeFilter.NOTES -> stringResource(R.string.filter_notes)
                        HomeFilter.PRODUCTS -> stringResource(R.string.filter_products)
                        HomeFilter.TASKS -> stringResource(R.string.filter_tasks)
                        HomeFilter.ARCHIVED -> stringResource(R.string.filter_archived)
                        HomeFilter.TRASH -> stringResource(R.string.filter_trash)
                    }
                    FilterChip(
                        selected = uiState.activeFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = { Text(label) },
                        modifier = Modifier.testTag("filter_chip_${filter.name.lowercase()}")
                    )
                }
            }

            if (uiState.categories.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = uiState.selectedCategoryId == null,
                            onClick = { onCategorySelect(null) },
                            label = { Text(stringResource(R.string.filter_all)) }
                        )
                    }
                    items(uiState.categories, key = { it.id }) { category ->
                        FilterChip(
                            selected = uiState.selectedCategoryId == category.id,
                            onClick = {
                                onCategorySelect(
                                    if (uiState.selectedCategoryId == category.id) null else category.id
                                )
                            },
                            label = { Text(category.name) }
                        )
                    }
                }
            }

            if (uiState.entries.isEmpty()) {
                EmptyEntriesState(
                    isSearching = uiState.searchQuery.isNotBlank() || uiState.selectedCategoryId != null,
                    modifier = Modifier.weight(1f)
                )
            } else if (uiState.isGridView) {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Adaptive(minSize = 164.dp),
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 112.dp
                    ),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalItemSpacing = 12.dp,
                    modifier = Modifier.weight(1f)
                ) {
                    if (uiState.pinnedEntries.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            SectionLabel(text = stringResource(R.string.section_pinned))
                        }
                        items(
                            items = uiState.pinnedEntries,
                            key = { "pin_${it.id}" },
                            contentType = { it.type }
                        ) { entry ->
                            EntryCard(
                                entry = entry,
                                category = entry.categoryId?.let { uiState.categoryMap[it] },
                                isGrid = true,
                                onClick = { onEntryClick(entry.id) },
                                onToggleTaskDone = onToggleTaskDone
                            )
                        }
                    }

                    if (uiState.regularEntries.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            SectionLabel(
                                text = when (uiState.activeFilter) {
                                    HomeFilter.ARCHIVED -> stringResource(R.string.section_archived)
                                    HomeFilter.TRASH -> stringResource(R.string.section_trash)
                                    else -> stringResource(R.string.section_all_entries)
                                }
                            )
                        }
                        items(
                            items = uiState.regularEntries,
                            key = { it.id },
                            contentType = { it.type }
                        ) { entry ->
                            EntryCard(
                                entry = entry,
                                category = entry.categoryId?.let { uiState.categoryMap[it] },
                                isGrid = true,
                                onClick = { onEntryClick(entry.id) },
                                onToggleTaskDone = onToggleTaskDone
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = 16.dp,
                        end = 16.dp,
                        top = 8.dp,
                        bottom = 112.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (uiState.pinnedEntries.isNotEmpty()) {
                        item { SectionLabel(text = stringResource(R.string.section_pinned)) }
                        items(
                            items = uiState.pinnedEntries,
                            key = { "pin_${it.id}" },
                            contentType = { it.type }
                        ) { entry ->
                            EntryCard(
                                entry = entry,
                                category = entry.categoryId?.let { uiState.categoryMap[it] },
                                isGrid = false,
                                onClick = { onEntryClick(entry.id) },
                                onToggleTaskDone = onToggleTaskDone
                            )
                        }
                    }
                    if (uiState.regularEntries.isNotEmpty()) {
                        item {
                            SectionLabel(
                                text = when (uiState.activeFilter) {
                                    HomeFilter.ARCHIVED -> stringResource(R.string.section_archived)
                                    HomeFilter.TRASH -> stringResource(R.string.section_trash)
                                    else -> stringResource(R.string.section_all_entries)
                                }
                            )
                        }
                        items(
                            items = uiState.regularEntries,
                            key = { it.id },
                            contentType = { it.type }
                        ) { entry ->
                            EntryCard(
                                entry = entry,
                                category = entry.categoryId?.let { uiState.categoryMap[it] },
                                isGrid = false,
                                onClick = { onEntryClick(entry.id) },
                                onToggleTaskDone = onToggleTaskDone
                            )
                        }
                    }
                }
            }
        }

        // One-handed triple FAB speed-dial (Task, Product, Note)
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        ) {
            AnimatedVisibility(visible = fabMenuOpen) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabMenuOpen = false
                            onNewTask()
                        },
                        icon = { Icon(Icons.Filled.TaskAlt, contentDescription = null) },
                        text = { Text(stringResource(R.string.fab_new_task)) },
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.testTag("fab_new_task")
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabMenuOpen = false
                            onNewProduct()
                        },
                        icon = { Icon(Icons.Filled.AddAPhoto, contentDescription = null) },
                        text = { Text(stringResource(R.string.fab_new_product)) },
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.testTag("fab_new_product")
                    )
                    ExtendedFloatingActionButton(
                        onClick = {
                            fabMenuOpen = false
                            onNewNote()
                        },
                        icon = { Icon(Icons.Filled.EditNote, contentDescription = null) },
                        text = { Text(stringResource(R.string.fab_new_note)) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.testTag("fab_new_note")
                    )
                }
            }

            FloatingActionButton(
                onClick = { fabMenuOpen = !fabMenuOpen },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("fab_add_toggle")
            ) {
                Icon(
                    imageVector = if (fabMenuOpen) Icons.Filled.Close else Icons.Filled.Add,
                    contentDescription = if (fabMenuOpen) {
                        stringResource(R.string.action_cancel)
                    } else {
                        stringResource(R.string.fab_new_note)
                    }
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun EmptyEntriesState(
    isSearching: Boolean,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 360.dp)
                .padding(24.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_vault),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (isSearching) {
                    stringResource(R.string.empty_search_title)
                } else {
                    stringResource(R.string.empty_home_title)
                },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isSearching) {
                    stringResource(R.string.empty_search_subtitle)
                } else {
                    stringResource(R.string.empty_home_subtitle)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}
