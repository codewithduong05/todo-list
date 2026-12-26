package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Label
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.entity.EntryEntity
import com.example.data.model.EntryType
import com.example.di.SnapKeepContainer
import com.example.ui.navigation.SnapKeepRoute
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.EntryDetailScreen
import com.example.ui.screens.EntryEditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProductsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.SnapKeepTheme
import com.example.ui.viewmodel.SnapKeepViewModel

class MainActivity : ComponentActivity() {
    private lateinit var container: SnapKeepContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        container = SnapKeepContainer.getInstance(applicationContext)

        setContent {
            val viewModel: SnapKeepViewModel = viewModel(
                factory = SnapKeepViewModel.factory(container)
            )
            val themePreference by viewModel.themePreference.collectAsStateWithLifecycle()

            SnapKeepTheme(themePreference = themePreference) {
                SnapKeepAppShell(viewModel = viewModel)
            }
        }
    }
}

private data class TopLevelTab(
    val route: SnapKeepRoute,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun SnapKeepAppShell(viewModel: SnapKeepViewModel) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val homeState by viewModel.homeUiState.collectAsStateWithLifecycle()
    val productsState by viewModel.productsUiState.collectAsStateWithLifecycle()
    val settingsState by viewModel.settingsUiState.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val recentPrices by viewModel.recentPrices.collectAsStateWithLifecycle()
    val categoryCounts by viewModel.categoryEntryCounts.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()

    val tabs = remember {
        listOf(
            TopLevelTab(
                route = SnapKeepRoute.Home,
                labelRes = R.string.nav_home,
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_home"
            ),
            TopLevelTab(
                route = SnapKeepRoute.Products,
                labelRes = R.string.nav_products,
                selectedIcon = Icons.Filled.Inventory2,
                unselectedIcon = Icons.Outlined.Inventory2,
                testTag = "nav_products"
            ),
            TopLevelTab(
                route = SnapKeepRoute.Categories,
                labelRes = R.string.nav_categories,
                selectedIcon = Icons.Filled.Label,
                unselectedIcon = Icons.Outlined.Label,
                testTag = "nav_categories"
            ),
            TopLevelTab(
                route = SnapKeepRoute.Settings,
                labelRes = R.string.nav_settings,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings"
            )
        )
    }

    val showTopLevelNav = currentDestination?.let { dest ->
        dest.hasRoute<SnapKeepRoute.Home>() ||
            dest.hasRoute<SnapKeepRoute.Products>() ||
            dest.hasRoute<SnapKeepRoute.Categories>() ||
            dest.hasRoute<SnapKeepRoute.Settings>()
    } ?: true

    fun navigateToTab(route: SnapKeepRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (showTopLevelNav && !useNavRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (showTopLevelNav && useNavRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        tabs.forEach { tab ->
                            val selected = currentDestination?.hasRoute(tab.route::class) == true
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("${tab.testTag}_rail")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    NavHost(
                        navController = navController,
                        startDestination = SnapKeepRoute.Home
                    ) {
                        composable<SnapKeepRoute.Home> {
                            HomeScreen(
                                uiState = homeState,
                                syncState = syncState,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onFilterChange = viewModel::setHomeFilter,
                                onCategorySelect = viewModel::setSelectedCategoryId,
                                onToggleGridView = viewModel::toggleGridView,
                                onEntryClick = { entryId ->
                                    navController.navigate(SnapKeepRoute.EntryDetail(entryId))
                                },
                                onToggleTaskDone = viewModel::toggleTaskCompleted,
                                onNewNote = {
                                    navController.navigate(
                                        SnapKeepRoute.EntryEditor(
                                            entryType = EntryType.NOTE.value,
                                            defaultCategoryId = homeState.selectedCategoryId
                                        )
                                    )
                                },
                                onNewProduct = {
                                    navController.navigate(
                                        SnapKeepRoute.EntryEditor(
                                            entryType = EntryType.PRODUCT.value,
                                            defaultCategoryId = homeState.selectedCategoryId
                                        )
                                    )
                                },
                                onNewTask = {
                                    navController.navigate(
                                        SnapKeepRoute.EntryEditor(
                                            entryType = EntryType.TASK.value,
                                            defaultCategoryId = homeState.selectedCategoryId
                                        )
                                    )
                                },
                                onSyncClick = {
                                    viewModel.triggerSyncNow()
                                    navigateToTab(SnapKeepRoute.Settings)
                                }
                            )
                        }

                        composable<SnapKeepRoute.Products> {
                            ProductsScreen(
                                uiState = productsState,
                                onSearchQueryChange = viewModel::setProductsSearch,
                                onCategorySelect = viewModel::setProductsCategoryId,
                                onProductClick = { entryId ->
                                    navController.navigate(SnapKeepRoute.EntryDetail(entryId))
                                },
                                onAddProduct = {
                                    navController.navigate(
                                        SnapKeepRoute.EntryEditor(
                                            entryType = EntryType.PRODUCT.value,
                                            defaultCategoryId = productsState.selectedCategoryId
                                        )
                                    )
                                }
                            )
                        }

                        composable<SnapKeepRoute.Categories> {
                            CategoriesScreen(
                                categories = categories,
                                entryCounts = categoryCounts,
                                onSaveCategory = viewModel::saveCategory,
                                onDeleteCategory = viewModel::deleteCategory,
                                onCategoryClick = { categoryId ->
                                    viewModel.setSelectedCategoryId(categoryId)
                                    navigateToTab(SnapKeepRoute.Home)
                                }
                            )
                        }

                        composable<SnapKeepRoute.Settings> {
                            LaunchedEffect(Unit) {
                                viewModel.refreshStorageInfo()
                            }
                            SettingsScreen(
                                uiState = settingsState,
                                onThemeChange = viewModel::setThemePreference,
                                onSyncNow = viewModel::triggerSyncNow,
                                onExportBackup = viewModel::exportBackupJson,
                                onImportBackup = viewModel::importBackupJson,
                                onClearCache = viewModel::clearTempCache,
                                onClearAllData = viewModel::clearAllLocalData
                            )
                        }

                        composable<SnapKeepRoute.EntryDetail> { entryBackStack ->
                            val args = entryBackStack.toRoute<SnapKeepRoute.EntryDetail>()
                            val entry by viewModel.observeEntry(args.entryId)
                                .collectAsStateWithLifecycle(initialValue = null)
                            val category = entry?.categoryId?.let { id ->
                                categories.firstOrNull { it.id == id }
                            }
                            EntryDetailScreen(
                                entry = entry,
                                category = category,
                                onBack = { navController.popBackStack() },
                                onEdit = { current ->
                                    navController.navigate(
                                        SnapKeepRoute.EntryEditor(
                                            entryType = current.type,
                                            entryId = current.id
                                        )
                                    )
                                },
                                onTogglePin = viewModel::togglePin,
                                onToggleTaskDone = viewModel::toggleTaskCompleted,
                                onToggleChecklistItem = viewModel::toggleChecklistItem,
                                onToggleArchive = viewModel::toggleArchive,
                                onSoftDelete = viewModel::softDelete,
                                onRestore = viewModel::restore,
                                onDeleteForever = viewModel::permanentlyDelete
                            )
                        }

                        composable<SnapKeepRoute.EntryEditor> { editorBackStack ->
                            val args = editorBackStack.toRoute<SnapKeepRoute.EntryEditor>()
                            var existing by remember(args.entryId) {
                                mutableStateOf<EntryEntity?>(null)
                            }
                            LaunchedEffect(args.entryId) {
                                existing = args.entryId?.let { viewModel.getEntry(it) }
                            }
                            EntryEditorScreen(
                                entryType = EntryType.fromValue(args.entryType),
                                existingEntry = existing,
                                defaultCategoryId = args.defaultCategoryId,
                                categories = categories,
                                recentPrices = recentPrices,
                                onCreateCameraTarget = viewModel::createCameraCaptureUri,
                                onImportGalleryImage = viewModel::importGalleryImage,
                                onCompressCameraFile = viewModel::compressCameraImage,
                                onSave = { id, type, title, desc, img, thumb, extraImgs, catId, price, color, pinned, completed, checklist ->
                                    viewModel.saveEntry(
                                        id = id,
                                        type = type,
                                        title = title,
                                        description = desc,
                                        localImagePath = img,
                                        thumbnailPath = thumb,
                                        extraImagesJson = extraImgs,
                                        categoryId = catId,
                                        price = price,
                                        color = color,
                                        isPinned = pinned,
                                        isCompleted = completed,
                                        checklistJson = checklist
                                    )
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
