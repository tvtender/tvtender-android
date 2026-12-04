package app.tvtender.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.DrawerValue
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.ModalNavigationDrawer
import androidx.tv.material3.NavigationDrawerItem
import androidx.tv.material3.NavigationDrawerItemDefaults
import androidx.tv.material3.NavigationDrawerScope
import androidx.tv.material3.Text
import androidx.tv.material3.rememberDrawerState
import app.tvtender.tv.R

/** Where the side menu goes. */
enum class MenuItem(val label: String, val icon: ImageVector) {
    LiveTv("Live TV", Icons.Filled.LiveTv),
    Favourites("Favourites", Icons.Filled.Star),
    Guide("TV guide", Icons.Filled.EventNote),
    Settings("Settings", Icons.Filled.Settings),
}

/**
 * Side menu for the TV's main screens: a slim column of icons at the left edge that widens, with
 * names, when focus moves into it (Left from the leftmost column). Right or Back closes it.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun TvMenu(selected: MenuItem, onSelect: (MenuItem) -> Unit, content: @Composable () -> Unit) {
    val state = rememberDrawerState(DrawerValue.Closed)
    val focusManager = LocalFocusManager.current
    // Back closes the menu and returns to the screen, rather than leaving it.
    BackHandler(enabled = state.currentValue == DrawerValue.Open) {
        focusManager.moveFocus(FocusDirection.Right)
        state.setValue(DrawerValue.Closed)
    }
    ModalNavigationDrawer(
        drawerState = state,
        drawerContent = { value -> MenuItems(value, selected, onSelect) },
        scrimBrush = Brush.horizontalGradient(listOf(Palette.bg.copy(alpha = 0.92f), Color.Transparent)),
    ) {
        // Leave room for the collapsed icon column.
        // Coming back from the menu returns to where focus was, not whatever sits level with the menu item.
        Box(Modifier.padding(start = 72.dp).focusRestorer()) { content() }
    }
}

@Composable
private fun NavigationDrawerScope.MenuItems(value: DrawerValue, selected: MenuItem, onSelect: (MenuItem) -> Unit) {
    val open = value == DrawerValue.Open
    Column(
        Modifier
            .fillMaxHeight()
            .background(if (open) Palette.panel else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.height(48.dp).padding(start = 8.dp)) {
            if (open) Image(painterResource(R.drawable.logo), contentDescription = "TV Tender", modifier = Modifier.height(26.dp))
        }
        Spacer(Modifier.height(16.dp))
        MenuItem.entries.forEach { item ->
            NavigationDrawerItem(
                selected = item == selected,
                onClick = { onSelect(item) },
                leadingContent = {
                    Icon(item.icon, contentDescription = null, tint = if (item == MenuItem.Favourites) Palette.amber else LocalContentColor.current, modifier = Modifier.size(22.dp))
                },
                colors = NavigationDrawerItemDefaults.colors(
                    focusedContainerColor = Palette.accent,
                    focusedContentColor = Palette.text,
                    selectedContainerColor = Palette.panel2,
                    selectedContentColor = Palette.text,
                    contentColor = Palette.muted,
                    inactiveContentColor = Palette.muted,
                ),
            ) { Text(item.label, fontSize = 17.sp) }
        }
    }
}
