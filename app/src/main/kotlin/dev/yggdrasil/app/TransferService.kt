package dev.yggdrasil.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager

/** Keeps the process, the CPU and the Wi-Fi radio awake while games are being sent, even with the screen off. */
class TransferService : Service() {
    private var wifiLock: WifiManager.WifiLock? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Transfer", NotificationManager.IMPORTANCE_LOW))
        val notification =
            Notification.Builder(this, CHANNEL)
                .setContentTitle("Yggdrasil Transfer is on")
                .setContentText("Games can be sent to this Thor. Go back from Transfer to stop.")
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setOngoing(true)
                .build()
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        // Stopping goes through here too: a service stopped before it has called startForeground crashes the app, so the stop
        // request is itself a start that promotes the service first and then ends it.
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (wifiLock == null) {
            val wifi = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiLock = wifi.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "yggdrasil:transfer").apply { acquire() }
            val power = getSystemService(Context.POWER_SERVICE) as PowerManager
            wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "yggdrasil:transfer").apply { acquire(MAX_HOLD_MS) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        wifiLock?.takeIf { it.isHeld }?.release()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "dev.yggdrasil.app.TRANSFER_STOP"
        private const val CHANNEL = "transfer"
        private const val NOTIFICATION_ID = 41
        private const val MAX_HOLD_MS = 6L * 60 * 60 * 1000
    }
}
