package com.zuno.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zuno.app.ui.screens.HomeScreen
import com.zuno.app.ui.screens.HomeViewModel
import com.zuno.app.ui.screens.LibraryScreen
import com.zuno.app.ui.screens.SettingsScreen
import com.zuno.app.ui.screens.StatusScreen
import com.zuno.app.ui.theme.Z
import kotlinx.coroutines.flow.StateFlow

enum class Tab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    STATUS("Status", Icons.Rounded.DonutLarge),
    LIBRARY("Library", Icons.Rounded.PhotoLibrary),
    SETTINGS("Settings", Icons.Rounded.Tune),
}

@Composable
fun ZunoRoot(sharedLink: StateFlow<String?>, onLinkConsumed: () -> Unit) {
    val homeVm: HomeViewModel = viewModel()
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val link by sharedLink.collectAsStateWithLifecycle()
    val tasks by homeVm.tasks.collectAsStateWithLifecycle()
    val activeCount = tasks.count { it.active }

    // A link shared from another app goes straight to Home and starts fetching.
    LaunchedEffect(link) {
        link?.let {
            tab = Tab.HOME
            homeVm.onInput(it)
            homeVm.fetch()
            onLinkConsumed()
        }
    }

    Scaffold(
        containerColor = Z.Bg,
        bottomBar = {
            Column {
                Box(Modifier.fillMaxWidth().height(1.dp).background(Z.Outline))
                NavigationBar(containerColor = Z.Surface, tonalElevation = 0.dp) {
                    Tab.entries.forEach { t ->
                        NavigationBarItem(
                            selected = tab == t,
                            onClick = { tab = t },
                            icon = {
                                if (t == Tab.LIBRARY && activeCount > 0) {
                                    BadgedBox(badge = { Badge(containerColor = Z.Pink) { Text("$activeCount") } }) {
                                        Icon(t.icon, t.label)
                                    }
                                } else {
                                    Icon(t.icon, t.label)
                                }
                            },
                            label = { Text(t.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Z.Text, selectedTextColor = Z.Text,
                                unselectedIconColor = Z.TextFaint, unselectedTextColor = Z.TextFaint,
                                indicatorColor = Z.Violet.copy(alpha = 0.25f),
                            ),
                        )
                    }
                }
            }
        },
    ) { pad ->
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.98f)) togetherWith fadeOut(tween(120))
            },
            modifier = Modifier.fillMaxSize().padding(pad),
            label = "tabs",
        ) { t ->
            when (t) {
                Tab.HOME -> HomeScreen(homeVm, onOpenSettings = { tab = Tab.SETTINGS }, onOpenStatus = { tab = Tab.STATUS })
                Tab.STATUS -> StatusScreen(viewModel())
                Tab.LIBRARY -> LibraryScreen(viewModel())
                Tab.SETTINGS -> SettingsScreen()
            }
        }
    }
}
