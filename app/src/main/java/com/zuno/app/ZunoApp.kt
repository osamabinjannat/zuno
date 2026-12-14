package com.zuno.app

import com.zuno.app.data.BatchQueue
import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import com.zuno.app.data.Downloader
import com.zuno.app.data.Extractor
import com.zuno.app.data.Updater
import com.zuno.app.data.HistoryStore
import com.zuno.app.data.MediaSaver
import com.zuno.app.data.MemoryCookieJar
import com.zuno.app.data.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class ZunoApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient(container.http)
        .components { add(VideoFrameDecoder.Factory()) }
        .crossfade(true)
        .memoryCache { coil.memory.MemoryCache.Builder(this).maxSizePercent(0.15).build() }
        .build()
}

/** Tiny manual DI container: one instance of each service for the whole process. */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val cookies = MemoryCookieJar()
    val http: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookies)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
    val settings = SettingsStore(context)
    val history = HistoryStore(context, appScope)
    val extractor = Extractor(http, settings, cookies)
    val updater = Updater(context, http, appScope)
    val saver = MediaSaver(context)
    val downloader = Downloader(http, saver, history, appScope, context.cacheDir) { DownloadService.start(context) }
    val batch = BatchQueue(extractor, downloader, appScope) { DownloadService.start(context) }

    init {
        // 1.1.0 had an Instagram sign-in that was removed in 1.1.1. Delete anything it may have stored.
        appScope.launch(Dispatchers.IO) {
            runCatching { context.deleteSharedPreferences("ig_session") }
            runCatching {
                java.security.KeyStore.getInstance("AndroidKeyStore").apply {
                    load(null)
                    if (containsAlias("zuno_ig_session")) deleteEntry("zuno_ig_session")
                }
            }
        }
    }
}

val Context.container: AppContainer get() = (applicationContext as ZunoApp).container
