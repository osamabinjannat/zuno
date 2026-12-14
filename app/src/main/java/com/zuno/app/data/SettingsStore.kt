package com.zuno.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class Settings(
    val apiUrl: String = "",
    val apiKey: String = "",
    val quality: String = "1080",
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("zuno_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        Settings(
            apiUrl = prefs.getString("api_url", "").orEmpty(),
            apiKey = prefs.getString("api_key", "").orEmpty(),
            quality = prefs.getString("quality", "1080") ?: "1080",
        )
    )
    val state: StateFlow<Settings> = _state.asStateFlow()

    fun update(transform: (Settings) -> Settings) {
        val next = transform(_state.value)
        prefs.edit()
            .putString("api_url", next.apiUrl.trim())
            .putString("api_key", next.apiKey.trim())
            .putString("quality", next.quality)
            .apply()
        _state.value = next
    }
}
