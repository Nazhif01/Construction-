package com.example.kameranstruksi

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore

/**
 * Berjalan selama kamera dipakai. Begitu ada foto/video baru, muncul notifikasi
 * "Ketuk untuk pilih album" supaya tidak perlu balik ke app secara manual.
 */
class WatchService : Service() {

    companion object {
        const val NOTIF_ONGOING = 1
        const val NOTIF_NEW = 2
        private const val CH_ONGOING = "ongoing"
        private const val CH_NEW = "new_media"
        private const val MAX_RUN_MS = 3 * 60 * 60 * 1000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var store: AlbumStore

    private val check = Runnable { notifyIfNew() }
    private val observer = object : ContentObserver(handler) {
        override fun onChange(selfChange: Boolean) {
            handler.removeCallbacks(check)
            handler.postDelayed(check, 1500)
        }
    }

    override fun onCreate() {
        super.onCreate()
        store = AlbumStore(this)

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "Pemantauan kamera", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_NEW, "Foto/video baru", NotificationManager.IMPORTANCE_HIGH)
        )

        val ongoing = Notification.Builder(this, CH_ONGOING)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("Kamera Konstruksi aktif")
            .setContentText("Memantau foto/video baru dari kamera")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ONGOING, ongoing, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ONGOING, ongoing)
        }

        contentResolver.registerContentObserver(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true, observer)
        contentResolver.registerContentObserver(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, observer)

        handler.postDelayed({ stopSelf() }, MAX_RUN_MS)
    }

    private fun openAppIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
    }

    private fun notifyIfNew() {
        val since = store.getSince()
        if (since <= 0L) return
        val items = MediaSaver.queryNew(this, since)
        if (items.isEmpty()) return
        val photos = items.count { !it.isVideo }
        val videos = items.count { it.isVideo }

        val n = Notification.Builder(this, CH_NEW)
            .setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("$photos foto, $videos video baru")
            .setContentText("Ketuk untuk pilih album tujuan")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        getSystemService(NotificationManager::class.java).notify(NOTIF_NEW, n)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        contentResolver.unregisterContentObserver(observer)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}