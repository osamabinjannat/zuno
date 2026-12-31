package com.zuno.app

import android.annotation.SuppressLint
import kotlinx.coroutines.flow.combine
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.zuno.app.data.DownloadTask
import com.zuno.app.data.TaskState
import com.zuno.app.ui.components.formatBytes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Keeps ZUNO alive while downloads run, so they finish even after the user leaves the app.
 * Shows one progress notification for everything in flight, then a short "Saved" summary.
 */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var started = false
    private var watcher: Job? = null
    private var lastStartId = 0
    /** Tasks that had already ended before this run began; everything else belongs to this run. */
    private val before = mutableSetOf<String>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        val downloader = container.downloader
        if (intent?.action == ACTION_CANCEL_ALL) cancelEverything()
        if (!started) {
            started = true
            createChannels(this)
            before += downloader.tasks.value.filterNot { it.active }.map { it.id }
            val active = downloader.tasks.value.filter { it.active }
            ServiceCompat.startForeground(
                this, PROGRESS_ID, progressNotification(active),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
            )
            watcher?.cancel()
            watcher = scope.launch {
                // Stays in the foreground while a pasted list is still being fetched, too.
                combine(downloader.tasks, container.batch.state) { t, b -> t to b.running }.collect { (tasks, batching) ->
                    val running = tasks.filter { it.active }
                    if (running.isEmpty() && !batching) {
                        finish(tasks)
                    } else {
                        notifySafely(PROGRESS_ID, progressNotification(running))
                        delay(500) // at most two notification updates a second
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun finish(tasks: List<DownloadTask>) {
        val mine = tasks.filter { it.id !in before }
        val done = mine.count { it.state == TaskState.DONE }
        val failed = mine.count { it.state == TaskState.FAILED }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (done + failed > 0) notifySafely(SUMMARY_ID, summaryNotification(done, failed, mine))
        before += tasks.map { it.id }
        started = false
        // With the id, a download that was started just now keeps the service: a plain stopSelf() would
        // end it before it could show its notification, which Android answers with a crash.
        stopSelf(lastStartId)
        watcher?.cancel()
    }

    private fun cancelEverything() {
        container.batch.stop()
        container.downloader.cancelAll()
    }

    /** Android 15 limits data-sync services to 6 hours a day; stopping on time avoids a crash. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        cancelEverything()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        started = false
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        this, 0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun progressNotification(active: List<DownloadTask>): Notification {
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_zuno)
            .setColor(0xFF7C5CFF.toInt())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setContentIntent(openApp())
            .addAction(0, "Cancel all", cancel)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        when (active.size) {
            0 -> b.setContentTitle("Preparing download…").setProgress(0, 0, true)
            1 -> {
                val t = active.first()
                b.setContentTitle(t.title)
                    .setContentText(t.note ?: if (t.total > 0) "${(t.progress * 100).toInt()}% · ${formatBytes(t.bytes)} of ${formatBytes(t.total)}" else "Downloading · ${formatBytes(t.bytes)}")
                if (t.total > 0 && t.note == null) b.setProgress(1000, (t.progress * 1000).toInt(), false) else b.setProgress(0, 0, true)
            }
            else -> {
                val known = active.filter { it.total > 0 }
                b.setContentTitle("Downloading ${active.size} files")
                    .setContentText("${formatBytes(active.sumOf { it.bytes })} so far")
                if (known.size == active.size) {
                    val p = known.sumOf { it.bytes }.toFloat() / known.sumOf { it.total }.coerceAtLeast(1)
                    b.setProgress(1000, (p * 1000).toInt().coerceIn(0, 1000), false)
                } else b.setProgress(0, 0, true)
            }
        }
        return b.build()
    }

    private fun summaryNotification(done: Int, failed: Int, tasks: List<DownloadTask>): Notification {
        val title = when {
            done > 0 && failed == 0 -> if (done == 1) "Saved to your gallery" else "$done files saved to your gallery"
            done == 0 -> if (failed == 1) "Download failed" else "$failed downloads failed"
            else -> "$done saved, $failed failed"
        }
        val text = if (done == 1 && failed == 0) tasks.first { it.state == TaskState.DONE }.title
        else tasks.firstOrNull { it.state == TaskState.FAILED }?.error ?: "Tap to open ZUNO"
        return NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_stat_zuno)
            .setColor(0xFF7C5CFF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()
    }

    @SuppressLint("MissingPermission") // a refused permission throws, and runCatching handles it
    private fun notifySafely(id: Int, n: Notification) {
        // Without the notification permission (Android 13+) this is simply a no-op.
        runCatching { NotificationManagerCompat.from(this).notify(id, n) }
    }

    companion object {
        private const val CHANNEL_PROGRESS = "downloads"
        private const val CHANNEL_DONE = "downloads_done"
        private const val PROGRESS_ID = 1001
        private const val SUMMARY_ID = 1002
        private const val ACTION_CANCEL_ALL = "com.zuno.app.CANCEL_ALL"

        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
        }

        private fun createChannels(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PROGRESS, "Download progress", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shows progress while ZUNO saves media"
                    setShowBadge(false)
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Tells you when media has been saved"
                }
            )
        }
    }
}
