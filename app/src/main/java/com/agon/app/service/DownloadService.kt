package com.agon.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.agon.app.MainActivity
import com.agon.app.data.DownloadEngine
import com.agon.app.data.DownloadItem
import com.agon.app.data.DownloadStatus
import com.agon.app.data.NetworkGate
import com.agon.app.ui.formatBytes
import com.agon.app.ui.formatSpeed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Keeps the process alive and shows progress while downloads run in the background. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStartId = 0
    private var watching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        running = true
        try {
            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
            ServiceCompat.startForeground(this, PROGRESS_ID, progressNotification(), type)
        } catch (e: Exception) {
            // Android can refuse while the app is in the background; downloads then run only while it stays open.
            running = false
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_PAUSE_ALL) DownloadEngine.pauseAll()
        if (wakeLock == null) {
            wakeLock = getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "avdownload:transfer").apply { setReferenceCounted(false) }
        }
        if (!watching) {
            watching = true
            scope.launch { watch() }
        }
        return START_NOT_STICKY
    }

    private suspend fun watch() {
        var idle = 0
        while (true) {
            delay(1_000)
            val items = DownloadEngine.items.value
            if (items.any { it.status.isRunning }) wakeLock?.acquire(60_000L) else if (wakeLock?.isHeld == true) wakeLock?.release()
            if (items.any { it.status.isRunning || it.status == DownloadStatus.QUEUED }) {
                idle = 0
                post(this, PROGRESS_ID, progressNotification())
            } else if (++idle >= 2) {
                running = false
                if (stopSelfResult(lastStartId)) return
                running = true
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        DownloadEngine.pauseAll()
        running = false
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        scope.cancel()
        if (wakeLock?.isHeld == true) wakeLock?.release()
        super.onDestroy()
    }

    private fun progressNotification(): Notification {
        val items = DownloadEngine.items.value
        val active = items.filter { it.status.isRunning }
        val known = active.filter { it.totalBytes > 0 }
        val total = known.sumOf { it.totalBytes }
        val done = known.sumOf { it.downloadedBytes }
        val title = when {
            active.size == 1 -> active.first().fileName
            active.size > 1 -> "Downloading ${active.size} files"
            DownloadEngine.gate.value == NetworkGate.WAITING_FOR_WIFI -> "Waiting for Wi-Fi"
            DownloadEngine.gate.value == NetworkGate.OFFLINE -> "Waiting for a connection"
            else -> "Preparing downloads"
        }
        val pause = PendingIntent.getService(
            this, 1, Intent(this, DownloadService::class.java).setAction(ACTION_PAUSE_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (active.isEmpty()) null else "${formatSpeed(active.sumOf { it.speed })}  ·  ${formatBytes(done)} of ${formatBytes(total)}")
            .setProgress(1000, if (total > 0) (done * 1000 / total).toInt() else 0, active.isNotEmpty() && total <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setColor(0xFF0F6350.toInt())
            .setContentIntent(openApp(this))
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Pause all", pause)
            .build()
    }

    companion object {
        private const val CHANNEL_PROGRESS = "progress"
        private const val CHANNEL_DONE = "done"
        private const val PROGRESS_ID = 1
        private const val ACTION_PAUSE_ALL = "com.agon.app.PAUSE_ALL"

        @Volatile private var running = false

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL_PROGRESS, "Download progress", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "Finished downloads", NotificationManager.IMPORTANCE_DEFAULT))
        }

        fun ensureRunning(context: Context) {
            if (running) return
            runCatching { ContextCompat.startForegroundService(context, Intent(context, DownloadService::class.java)) }
        }

        fun notifyComplete(context: Context, item: DownloadItem) = post(
            context, item.id.hashCode(),
            NotificationCompat.Builder(context, CHANNEL_DONE)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(item.fileName)
                .setContentText("Downloaded, ${formatBytes(item.totalBytes)}")
                .setColor(0xFF0F6350.toInt())
                .setAutoCancel(true)
                .setContentIntent(openApp(context))
                .build(),
        )

        private fun openApp(context: Context) =
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

        private fun post(context: Context, id: Int, notification: Notification) {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
        }
    }
}
