package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.LocalAppStrings
import com.example.core.ThemeMode
import com.example.core.stringsFor
import com.example.ui.SmartStockViewModel
import com.example.ui.screens.*
import com.example.ui.theme.SmartStockTheme

private enum class MainTab(
    val tag: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    DASHBOARD("nav_dashboard", Icons.Rounded.Dashboard, Icons.Outlined.Dashboard),
    POS("nav_pos", Icons.Rounded.PointOfSale, Icons.Outlined.PointOfSale),
    STOCK_IN("nav_stock_in", Icons.Rounded.MoveToInbox, Icons.Outlined.MoveToInbox),
    INVENTORY("nav_inventory", Icons.Rounded.Inventory2, Icons.Outlined.Inventory2),
    MORE("nav_more", Icons.Rounded.Apps, Icons.Outlined.Apps)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val appContainer = (application as SmartStockApp).container
        setContent {
            val vm: SmartStockViewModel = viewModel(factory = SmartStockViewModel.factory(appContainer))
            val prefs by vm.preferences.collectAsStateWithLifecycle()
            val currentUser by vm.currentUser.collectAsStateWithLifecycle()
            val hasAnyUser by vm.hasAnyUser.collectAsStateWithLifecycle()
            val snackbarMsg by vm.snackbarMessage.collectAsStateWithLifecycle()
            val pendingSync by vm.pendingSyncCount.collectAsStateWithLifecycle()
            val lowStock by vm.lowStockProducts.collectAsStateWithLifecycle()

            val darkTheme = when (prefs.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val strings = remember(prefs.language) { stringsFor(prefs.language) }
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(snackbarMsg) {
                if (!snackbarMsg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(snackbarMsg!!)
                    vm.clearSnackbar()
                }
            }

            CompositionLocalProvider(LocalAppStrings provides strings) {
                SmartStockTheme(
                    darkTheme = darkTheme,
                    isRtl = prefs.language.isRtl
                ) {
                    if (hasAnyUser == null) {
                        Surface(modifier = Modifier.fillMaxSize()) {}
                    } else if (currentUser == null) {
                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            contentWindowInsets = WindowInsets(0, 0, 0, 0)
                        ) { _ ->
                            AuthScreen(
                                vm = vm,
                                hasExistingUsers = hasAnyUser == true
                            )
                        }
                    } else {
                        var currentTab by remember { mutableStateOf(MainTab.DASHBOARD) }
                        var moreSubScreen by remember { mutableStateOf(MoreSubScreen.HUB) }

                        BackHandler(enabled = currentTab != MainTab.DASHBOARD && !(currentTab == MainTab.MORE && moreSubScreen != MoreSubScreen.HUB)) {
                            currentTab = MainTab.DASHBOARD
                        }

                        val tabLabel: (MainTab) -> String = { tab ->
                            when (tab) {
                                MainTab.DASHBOARD -> strings.navDashboard
                                MainTab.POS -> strings.navPos
                                MainTab.STOCK_IN -> strings.navStockIn
                                MainTab.INVENTORY -> strings.navInventory
                                MainTab.MORE -> strings.navMore
                            }
                        }

                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 700.dp

                            if (useRail) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    NavigationRail(
                                        windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start)
                                    ) {
                                        Spacer(Modifier.height(12.dp))
                                        MainTab.entries.forEach { tab ->
                                            val selected = currentTab == tab
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = {
                                                    currentTab = tab
                                                    if (tab == MainTab.MORE) moreSubScreen = MoreSubScreen.HUB
                                                },
                                                icon = {
                                                    Icon(
                                                        if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = tabLabel(tab)
                                                    )
                                                },
                                                label = { Text(tabLabel(tab), maxLines = 1) },
                                                modifier = Modifier.testTag(tab.tag)
                                            )
                                        }
                                    }
                                    Scaffold(
                                        snackbarHost = { SnackbarHost(snackbarHostState) },
                                        contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                                    ) { innerPadding ->
                                        MainContentRouter(
                                            vm = vm,
                                            currentTab = currentTab,
                                            moreSubScreen = moreSubScreen,
                                            onSelectTab = { currentTab = it },
                                            onSelectMoreSub = { moreSubScreen = it },
                                            modifier = Modifier.padding(innerPadding)
                                        )
                                    }
                                }
                            } else {
                                Scaffold(
                                    snackbarHost = { SnackbarHost(snackbarHostState) },
                                    contentWindowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                                    bottomBar = {
                                        NavigationBar(windowInsets = WindowInsets.navigationBars) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = {
                                                        currentTab = tab
                                                        if (tab == MainTab.MORE) moreSubScreen = MoreSubScreen.HUB
                                                    },
                                                    icon = {
                                                        BadgedBox(
                                                            badge = {
                                                                if (tab == MainTab.INVENTORY && lowStock.isNotEmpty()) {
                                                                    Badge { Text("${lowStock.size}") }
                                                                } else if (tab == MainTab.MORE && pendingSync > 0) {
                                                                    Badge { Text("$pendingSync") }
                                                                }
                                                            }
                                                        ) {
                                                            Icon(
                                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                                contentDescription = tabLabel(tab)
                                                            )
                                                        }
                                                    },
                                                    label = {
                                                        Text(
                                                            text = tabLabel(tab),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    },
                                                    modifier = Modifier.testTag(tab.tag)
                                                )
                                            }
                                        }
                                    }
                                ) { innerPadding ->
                                    MainContentRouter(
                                        vm = vm,
                                        currentTab = currentTab,
                                        moreSubScreen = moreSubScreen,
                                        onSelectTab = { currentTab = it },
                                        onSelectMoreSub = { moreSubScreen = it },
                                        modifier = Modifier.padding(innerPadding)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainContentRouter(
    vm: SmartStockViewModel,
    currentTab: MainTab,
    moreSubScreen: MoreSubScreen,
    onSelectTab: (MainTab) -> Unit,
    onSelectMoreSub: (MoreSubScreen) -> Unit,
    modifier: Modifier = Modifier
) {
    when (currentTab) {
        MainTab.DASHBOARD -> DashboardScreen(
            vm = vm,
            onNavigatePos = { onSelectTab(MainTab.POS) },
            onNavigateStockIn = { onSelectTab(MainTab.STOCK_IN) },
            onNavigateInventory = { onSelectTab(MainTab.INVENTORY) },
            onNavigateFinance = {
                onSelectMoreSub(MoreSubScreen.FINANCE)
                onSelectTab(MainTab.MORE)
            },
            onNavigateSync = {
                onSelectMoreSub(MoreSubScreen.SYNC)
                onSelectTab(MainTab.MORE)
            },
            modifier = modifier
        )
        MainTab.POS -> PosScreen(vm = vm, modifier = modifier)
        MainTab.STOCK_IN -> StockInScreen(vm = vm, modifier = modifier)
        MainTab.INVENTORY -> InventoryScreen(vm = vm, modifier = modifier)
        MainTab.MORE -> MoreHubScreen(
            vm = vm,
            activeSubScreen = moreSubScreen,
            onChangeSubScreen = onSelectMoreSub,
            modifier = modifier
        )
    }
}
