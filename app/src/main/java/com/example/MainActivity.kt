package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.MainViewModel
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.SavedRulesScreen
import com.example.ui.theme.EkranTahlilTheme
import kotlinx.coroutines.launch

enum class AppTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("dashboard", R.string.nav_dashboard, Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    BROWSER("browser", R.string.nav_browser, Icons.Rounded.Public, Icons.Outlined.Public),
    SAVED("saved", R.string.nav_saved, Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            EkranTahlilTheme {
                EkranTahlilRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EkranTahlilRoot(viewModel: MainViewModel = viewModel()) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshAccessibilityStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    BackHandler(enabled = currentTab != AppTab.DASHBOARD) {
        currentTab = AppTab.DASHBOARD
    }

    val allRules by viewModel.allRules.collectAsStateWithLifecycle()
    val filteredRules by viewModel.filteredRules.collectAsStateWithLifecycle()
    val isAccessibilityEnabled by viewModel.isAccessibilityEnabled.collectAsStateWithLifecycle()
    val isMasterPatchingEnabled by viewModel.masterPatchingEnabled.collectAsStateWithLifecycle()
    val isVolumeShortcutEnabled by viewModel.volumeShortcutEnabled.collectAsStateWithLifecycle()
    val isAutoDoubleClickEnabled by viewModel.autoDoubleClickEnabled.collectAsStateWithLifecycle()
    val isWebInspectArmed by viewModel.isWebInspectArmed.collectAsStateWithLifecycle()
    val currentBrowserUrl by viewModel.currentBrowserUrl.collectAsStateWithLifecycle()
    val currentHost by viewModel.currentHost.collectAsStateWithLifecycle()
    val currentHostRules by viewModel.currentHostRules.collectAsStateWithLifecycle()
    val activeWebTarget by viewModel.activeWebTarget.collectAsStateWithLifecycle()
    val activeWebExistingRule by viewModel.activeWebExistingRule.collectAsStateWithLifecycle()
    val selectedFilter by viewModel.savedFilter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                if (currentTab != AppTab.BROWSER) {
                    TopAppBar(
                        title = {
                            Text(
                                text = stringResource(id = R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            titleContentColor = MaterialTheme.colorScheme.onBackground
                        )
                    )
                }
            },
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        savedCount = allRules.size
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_tab_${tab.route}")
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
                if (useNavigationRail) {
                    NavigationRail(
                        modifier = Modifier.fillMaxHeight(),
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        savedCount = allRules.size
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag("nav_rail_${tab.route}")
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AppTab.DASHBOARD -> {
                            DashboardScreen(
                                rules = allRules,
                                isAccessibilityEnabled = isAccessibilityEnabled,
                                isMasterPatchingEnabled = isMasterPatchingEnabled,
                                isVolumeShortcutEnabled = isVolumeShortcutEnabled,
                                isAutoDoubleClickEnabled = isAutoDoubleClickEnabled,
                                onToggleMasterPatching = viewModel::toggleMasterPatching,
                                onToggleVolumeShortcut = viewModel::toggleVolumeShortcut,
                                onToggleAutoDoubleClick = viewModel::toggleAutoDoubleClick,
                                onOpenBrowserTab = { currentTab = AppTab.BROWSER },
                                onOpenSavedTab = { currentTab = AppTab.SAVED }
                            )
                        }

                        AppTab.BROWSER -> {
                            BrowserScreen(
                                currentUrl = currentBrowserUrl,
                                currentHost = currentHost,
                                currentHostRules = currentHostRules,
                                isWebInspectArmed = isWebInspectArmed,
                                activeTarget = activeWebTarget,
                                activeExistingRule = activeWebExistingRule,
                                buildRulesJson = viewModel::buildCurrentHostRulesJson,
                                onToggleWebInspectArmed = {
                                    val armed = viewModel.toggleWebInspectArmed()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar(
                                            if (armed) "Tahlil rejimi ochildi" else "Tahlil rejimi yopildi"
                                        )
                                    }
                                },
                                onNavigateUrl = viewModel::normalizeAndSetBrowserUrl,
                                onUrlChangedFromWebView = viewModel::updateCurrentBrowserLocation,
                                onElementDoubleTapped = viewModel::onWebElementDoubleTapped,
                                onDismissEditor = viewModel::dismissWebEditor,
                                onSaveText = { newText ->
                                    viewModel.saveWebTextEdit(newText)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Matn doimiy saqlandi")
                                    }
                                },
                                onHideElement = {
                                    viewModel.hideWebElement()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Element yashirildi va saqlandi")
                                    }
                                },
                                onSaveImage = { uri ->
                                    viewModel.saveWebImageEdit(uri)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Rasm almashtirildi va saqlandi")
                                    }
                                },
                                onRestoreOriginal = {
                                    viewModel.restoreActiveWebElement()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Asl holatiga qaytarildi")
                                    }
                                }
                            )
                        }

                        AppTab.SAVED -> {
                            SavedRulesScreen(
                                rules = filteredRules,
                                totalRulesCount = allRules.size,
                                selectedFilter = selectedFilter,
                                searchQuery = searchQuery,
                                onSelectFilter = viewModel::setSavedFilter,
                                onSearchQueryChange = viewModel::setSearchQuery,
                                onToggleRule = viewModel::toggleRuleEnabled,
                                onDeleteRule = { rule ->
                                    viewModel.deleteRule(rule)
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Oʻchirildi — asl holatiga qaytarildi")
                                    }
                                },
                                onClearAll = {
                                    viewModel.clearAllRules()
                                    coroutineScope.launch {
                                        snackbarHostState.showSnackbar("Barcha oʻzgarishlar tozalandi")
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabIconWithBadge(
    tab: AppTab,
    selected: Boolean,
    savedCount: Int
) {
    val icon = if (selected) tab.selectedIcon else tab.unselectedIcon
    if (tab == AppTab.SAVED && savedCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (savedCount > 99) "99+" else savedCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
        }
    } else {
        Icon(imageVector = icon, contentDescription = stringResource(tab.labelRes))
    }
}
