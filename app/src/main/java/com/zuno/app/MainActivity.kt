package com.zuno.app

import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.zuno.app.data.Platform
import com.zuno.app.ui.ZunoRoot
import com.zuno.app.ui.components.toast
import com.zuno.app.ui.theme.ZunoTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val sharedLink = MutableStateFlow<String?>(null)
    private var pasteWanted = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val fromRecents = intent?.flags?.and(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
        if (savedInstanceState == null && !fromRecents) handleIntent(intent)
        setContent {
            ZunoTheme {
                ZunoRoot(sharedLink, onLinkConsumed = { sharedLink.value = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) pasteIfAsked()
    }

    /** From the "Save link" tile. Android hides the clipboard until ZUNO is in front, so this waits for that. */
    private fun pasteIfAsked() {
        if (!pasteWanted) return
        pasteWanted = false
        val text = runCatching {
            getSystemService(ClipboardManager::class.java)?.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()
        }.getOrNull().orEmpty()
        if (!openLinks(text)) toast("Copy a link first, then tap Save link.")
    }

    /** "Share → ZUNO" from another app drops the link straight into the paste field. */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == ACTION_PASTE) {
            pasteWanted = true
            if (hasWindowFocus()) pasteIfAsked()
        }
        if (intent?.action == Intent.ACTION_SEND) openLinks(intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty())
    }

    /** False if there's no link in [text]. */
    private fun openLinks(text: String): Boolean {
        // Several links (a shared list) are kept together for the Queue button.
        val links = Platform.extractUrls(text)
        if (links.isEmpty()) return false
        sharedLink.value = links.joinToString("\n")
        return true
    }

    companion object {
        const val ACTION_PASTE = "com.zuno.app.PASTE"
    }
}
