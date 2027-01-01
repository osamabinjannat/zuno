package com.zuno.app.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.os.Build
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material3.TextButton
import com.zuno.app.PasteTileService
import com.zuno.app.R
import android.graphics.drawable.Icon as AndroidIcon
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import com.zuno.app.data.describeError
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import androidx.compose.material.icons.rounded.SystemUpdate
import com.zuno.app.ui.components.Mascot
import com.zuno.app.ui.components.Mood
import com.zuno.app.ui.components.ZunoMark
import com.zuno.app.ui.components.LocalNavInset
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zuno.app.AppContainer
import com.zuno.app.BuildConfig
import com.zuno.app.container
import com.zuno.app.data.QUALITIES
import com.zuno.app.ui.components.GradientButton
import com.zuno.app.ui.components.ScreenTitle
import com.zuno.app.ui.components.ZCard
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.Z
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val settings by c.settings.state.collectAsStateWithLifecycle()
    val focus = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    var url by rememberSaveable { mutableStateOf(settings.apiUrl) }
    var key by rememberSaveable { mutableStateOf(settings.apiKey) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var advanced by rememberSaveable { mutableStateOf(false) }
    val dirty = url.trim() != settings.apiUrl || key.trim() != settings.apiKey

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = LocalNavInset.current)) {
        ScreenTitle("Settings", "No account needed. Everything stays on this device.")

        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (BuildConfig.SELF_UPDATE) ZCard {
                SectionHead(Icons.Rounded.SystemUpdate, "Updates")
                UpdatesCardContent()
            }

            ZCard {
                SectionHead(Icons.Rounded.HighQuality, "Default video quality")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QUALITIES.forEach { (k, label) ->
                        FilterChip(
                            selected = settings.quality == k,
                            onClick = { c.settings.update { it.copy(quality = k) } },
                            label = { Text(label) }, shape = RoundedCornerShape(12.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Z.SurfaceHigh, labelColor = Z.TextDim,
                                selectedContainerColor = Z.Violet.copy(alpha = 0.22f), selectedLabelColor = Z.Text,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true, selected = settings.quality == k,
                                borderColor = Z.Outline, selectedBorderColor = Z.Violet,
                            ),
                        )
                    }
                }
            }

            ZCard {
                SectionHead(Icons.Rounded.Bolt, "Save link button")
                Text(
                    "Put a button in Android's pull-down menu. Copy a link anywhere, tap it, and ZUNO fetches the post.",
                    style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                )
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    TextButton(onClick = {
                        ctx.getSystemService(StatusBarManager::class.java)?.requestAddTileService(
                            ComponentName(ctx, PasteTileService::class.java), ctx.getString(R.string.tile_label),
                            AndroidIcon.createWithResource(ctx, R.drawable.ic_stat_zuno), ctx.mainExecutor,
                        ) { if (it == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) ctx.toast("It's already there") }
                    }) { Text("Add the button", color = Z.Pink) }
                } else {
                    Spacer(Modifier.height(6.dp))
                    Text("To add it, open the pull-down menu, tap the pencil, and drag Save link up.", style = MaterialTheme.typography.bodySmall, color = Z.Text)
                }
            }

            ZCard {
                SectionHead(Icons.Rounded.Folder, "Storage")
                Text("Videos → Movies/ZUNO\nPhotos → Pictures/ZUNO\nAudio → Music/ZUNO", style = MaterialTheme.typography.bodyMedium, color = Z.Text)
                Spacer(Modifier.height(6.dp))
                Text("Files appear in your gallery and stay there if you uninstall ZUNO.", style = MaterialTheme.typography.bodySmall, color = Z.TextDim)
            }

            ZCard {
                SectionHead(Icons.Rounded.Info, "About")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ZunoMark(56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("ZUNO ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                        Text("Your media. Your way.", style = MaterialTheme.typography.bodyMedium.copy(brush = Z.brandBrush))
                    }
                    Mascot(Mood.HAPPY, 72.dp)
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Download only content you own or have the right to save, and respect each platform's terms and creators' rights. ZUNO doesn't get around private accounts, logins or DRM.",
                    style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                )
            }
            ZCard {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { advanced = !advanced },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Dns, null, tint = Z.Violet, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Advanced", style = MaterialTheme.typography.titleMedium, color = Z.Text)
                        Text(
                            if (settings.apiUrl.isNotBlank()) "Media server connected" else "Media server",
                            style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                        )
                    }
                    val turn by animateFloatAsState(if (advanced) 180f else 0f, label = "turn")
                    Icon(Icons.Rounded.ExpandMore, if (advanced) "Hide" else "Show", tint = Z.TextDim, modifier = Modifier.rotate(turn))
                }
                AnimatedVisibility(advanced, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                  Column {
                    Spacer(Modifier.height(16.dp))
                    Text("Media server", style = MaterialTheme.typography.titleSmall, color = Z.Text)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Most people don't need this. If you run your own cobalt media server, or are allowed to use one, add it here. It adds YouTube, Reddit and Snapchat, and is a fallback when a site blocks ZUNO.",
                        style = MaterialTheme.typography.bodySmall, color = Z.TextDim,
                    )
                    Spacer(Modifier.height(14.dp))
                    OutlinedTextField(
                        value = url, onValueChange = { url = it; testResult = null },
                        label = { Text("Server URL") }, placeholder = { Text("https://cobalt.example.com") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = key, onValueChange = { key = it; testResult = null },
                        label = { Text("API key (optional)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp), colors = fieldColors(),
                    )
                    if (url.trim().startsWith("http://", ignoreCase = true)) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "This address isn't encrypted (http://). Anyone on the same network could see your requests" +
                                if (key.isNotBlank()) " and your API key." else ".",
                            style = MaterialTheme.typography.bodySmall, color = Z.Amber,
                        )
                    }
                    testResult?.let { (ok, msg) ->
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline, null,
                                tint = if (ok) Z.Mint else Z.Error, modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = if (ok) Z.Mint else Z.Error)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                testing = true
                                scope.launch {
                                    testResult = testServer(c, url.trim())
                                    testing = false
                                }
                            },
                            enabled = url.isNotBlank() && !testing,
                            modifier = Modifier.weight(1f).height(56.dp), shape = RoundedCornerShape(18.dp),
                        ) {
                            if (testing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Z.Violet)
                            else Text("Test", color = Z.Text)
                        }
                        GradientButton(
                            "Save",
                            onClick = {
                                focus.clearFocus()
                                // Accept "cobalt.example.com" by adding https://, and refuse addresses that can't work.
                                val raw = url.trim()
                                val fixed = if (raw.isEmpty() || raw.contains("://")) raw else "https://$raw"
                                if (fixed.isNotEmpty() && fixed.toHttpUrlOrNull() == null) {
                                    ctx.toast("That server address isn't valid")
                                } else if (key.trim().any { it.code !in 0x20..0x7E }) {
                                    ctx.toast("The API key has characters that can't be sent")
                                } else {
                                    url = fixed
                                    c.settings.update { it.copy(apiUrl = fixed, apiKey = key.trim()) }
                                    ctx.toast("Saved")
                                }
                            },
                            enabled = dirty,
                            modifier = Modifier.weight(1f),
                        )
                    }
                  }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionHead(icon: ImageVector, title: String) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 10.dp)) {
        Icon(icon, null, tint = Z.Violet, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = Z.Text)
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Z.Violet, unfocusedBorderColor = Z.Outline,
    focusedLabelColor = Z.Violet, unfocusedLabelColor = Z.TextDim,
    cursorColor = Z.Violet, focusedTextColor = Z.Text, unfocusedTextColor = Z.Text,
    focusedPlaceholderColor = Z.TextFaint, unfocusedPlaceholderColor = Z.TextFaint,
)

private suspend fun testServer(c: AppContainer, url: String): Pair<Boolean, String> = withContext(Dispatchers.IO) {
    try {
        val raw = url.trim()
        val fixed = if (raw.contains("://")) raw else "https://$raw"
        val req = Request.Builder().url(fixed.trimEnd('/') + "/").header("Accept", "application/json").build()
        c.http.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val version = runCatching { JSONObject(body).optJSONObject("cobalt")?.optString("version") }.getOrNull()
            when {
                !version.isNullOrBlank() -> true to "Connected · cobalt $version"
                resp.isSuccessful -> true to "Server reachable (HTTP ${resp.code})"
                else -> false to "Server responded with HTTP ${resp.code}"
            }
        }
    } catch (e: IllegalArgumentException) {
        false to "That isn't a valid URL"
    } catch (e: Exception) {
        false to "Couldn't connect. " + describeError(e)
    }
}
