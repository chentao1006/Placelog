package com.ct106.placelog.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration

private const val RegularWidthDp = 600

// Shared by Records, Trips and Review. Use the window, not the height left
// after the tab bar, keyboard or a sheet has consumed space.
internal enum class WindowLayout(val tripColumns: Int) {
    Compact(1), Landscape(2), Tablet(3);

    val usesColumns get() = this != Compact
}

@Composable
internal fun currentWindowLayout(): WindowLayout {
    val window = LocalConfiguration.current
    return when {
        window.smallestScreenWidthDp >= RegularWidthDp -> WindowLayout.Tablet
        window.orientation == Configuration.ORIENTATION_LANDSCAPE ||
            window.screenWidthDp >= RegularWidthDp -> WindowLayout.Landscape
        else -> WindowLayout.Compact
    }
}
