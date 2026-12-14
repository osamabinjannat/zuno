package com.zuno.app.ui

import androidx.activity.compose.BackHandler
import com.zuno.app.data.Platform
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.zuno.app.ui.screens.UpdateDialog
import com.zuno.app.container
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.CompositionLocalProvider
import com.zuno.app.ui.components.LocalNavInset
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import com.zuno.app.ui.components.ambientGlow
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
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
            // Several links are left for the Queue button, which checks storage access first.
            if (Platform.extractUrls(it).size <= 1) homeVm.fetch()
            onLinkConsumed()
        }
    }

    // Back from another tab returns to Home instead of closing the app.
    BackHandler(enabled = tab != Tab.HOME) { tab = Tab.HOME }

    val ctx = LocalContext.current
    // Keeps each tab's remembered state (scroll position, clipboard check, greeting) while it's hidden.
    val tabStates = rememberSaveableStateHolder()
    LaunchedEffect(Unit) { ctx.container.updater.checkIfDue() }
    UpdateDialog()

    Box(Modifier.fillMaxSize().ambientGlow()) {
    Scaffold(
        containerColor = Color.Transparent,
        bottomBar = { FloatingNav(tab, activeCount) { tab = it } },
    ) { pad ->
        AnimatedContent(
            targetState = tab,
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(tween(220), initialScale = 0.98f)) togetherWith fadeOut(tween(120))
            },
            modifier = Modifier.fillMaxSize().padding(top = pad.calculateTopPadding()),
            label = "tabs",
        ) { t ->
          CompositionLocalProvider(LocalNavInset provides pad.calculateBottomPadding()) {
          tabStates.SaveableStateProvider(t) {
            when (t) {
                Tab.HOME -> HomeScreen(homeVm, onOpenSettings = { tab = Tab.SETTINGS }, onOpenStatus = { tab = Tab.STATUS }, onOpenLibrary = { tab = Tab.LIBRARY })
                Tab.STATUS -> StatusScreen(viewModel())
                Tab.LIBRARY -> LibraryScreen(viewModel())
                Tab.SETTINGS -> SettingsScreen()
            }
          }
          }
        }
    }
    }
}

/** A floating pill bar: the selected tab expands into a gradient capsule with its label. */
@Composable
private fun FloatingNav(current: Tab, activeCount: Int, onSelect: (Tab) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .shadow(28.dp, CircleShape, ambientColor = Z.Violet, spotColor = Z.Violet)
                .clip(CircleShape)
                .background(Z.SurfaceHigh)
                .border(1.dp, Z.Outline, CircleShape)
                .padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val selected = t == current
                val fill by animateFloatAsState(if (selected) 1f else 0f, spring(stiffness = 500f), label = "fill")
                Row(
                    Modifier
                        .clip(CircleShape)
                        .drawBehind { if (fill > 0f) drawRect(Z.brandBrush, alpha = fill) }
                        .selectable(selected = selected, role = Role.Tab) {
                            if (!selected) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelect(t)
                        }
                        .animateContentSize(spring(dampingRatio = 0.8f, stiffness = 500f))
                        .padding(horizontal = if (selected) 18.dp else 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val tint = if (selected) Color.White else Z.TextDim
                    if (t == Tab.LIBRARY && activeCount > 0) {
                        BadgedBox(badge = { Badge(containerColor = Z.Pink, contentColor = Color.White) { Text("$activeCount") } }) {
                            Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(22.dp))
                        }
                    } else {
                        Icon(t.icon, t.label, tint = tint, modifier = Modifier.size(22.dp))
                    }
                    if (selected) {
                        Spacer(Modifier.width(8.dp))
                        Text(t.label, color = Color.White, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    }
                }
            }
        }
    }
}
