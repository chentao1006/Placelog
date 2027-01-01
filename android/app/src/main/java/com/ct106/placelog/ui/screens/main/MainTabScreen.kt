package com.ct106.placelog.ui.screens.main

import com.aptabase.Aptabase
import com.ct106.placelog.tr
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ct106.placelog.ui.screens.history.ReviewScreen
import com.ct106.placelog.ui.screens.settings.SettingsScreen
import java.util.Date

/** iOS TimelineDestination: an explicit navigation request, including repeated requests for the same day. */
data class TimelineDestination(
    val date: Date,
    val footprintID: String? = null,
    val id: Long = System.nanoTime()
)

private enum class MainTab(val label: String, val icon: ImageVector) {
    RECORDS("足迹", Icons.Default.Timeline),
    TRIP("旅程", Icons.Outlined.Map),
    REVIEW("回顾", Icons.Outlined.BarChart),
    SETTINGS("设置", Icons.Outlined.Settings)
}
/**
 * iOS MainTabView: owns app navigation. Only Records hosts the map and the
 * resizable timeline sheet. Review presents its own details.
 */
@Composable
fun MainTabScreen(
    initialDate: Date?,
    onNavigate: (String) -> Unit,
    onNavigateToRawPoints: (Date) -> Unit,
    onNavigateToAddPlace: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableStateOf(MainTab.RECORDS) }
    var showingDashboard by remember { mutableStateOf(false) }

    BackHandler(enabled = selectedTab != MainTab.RECORDS) { selectedTab = MainTab.RECORDS }

    Scaffold(
        bottomBar = {
            NavigationBar {
                MainTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = selectedTab == tab,
                        onClick = {
                            if (selectedTab != tab) {
                                when (tab) {
                                    MainTab.RECORDS -> Aptabase.instance.trackEvent("records_tab_opened")
                                    MainTab.TRIP -> Aptabase.instance.trackEvent("trip_tab_opened")
                                    MainTab.REVIEW -> Aptabase.instance.trackEvent("review_tab_opened")
                                    MainTab.SETTINGS -> Aptabase.instance.trackEvent("settings_tab_opened")
                                }
                                selectedTab = tab
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        label = { Text(tr(tab.label)) }
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0)
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            // Records stays composed beneath the other tabs so its map and
            // timeline position survive tab switches (iOS keeps its scene).
            MainScreen(
                initialDate = initialDate,
                isActive = selectedTab == MainTab.RECORDS,
                onNavigateToRawPoints = onNavigateToRawPoints,
                onNavigateToPlaces = onNavigateToAddPlace,
                onOpenDashboard = {
                    Aptabase.instance.trackEvent("dashboard_opened")
                    showingDashboard = true
                }
            )
            when (selectedTab) {
                MainTab.RECORDS -> Unit
                MainTab.TRIP -> TripScreen()
                MainTab.REVIEW -> ReviewScreen()
                MainTab.SETTINGS -> SettingsScreen(onNavigate = onNavigate)
            }
        }
    }
    if (showingDashboard) {
        Dialog(onDismissRequest = { showingDashboard = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            TrackingDashboardScreen(onClose = { showingDashboard = false })
        }
    }
}
