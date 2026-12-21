package dev.yggdrasil.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dev.yggdrasil.core.model.AppUpdate
import java.util.concurrent.TimeUnit

private const val TAG = "ygg-updates"

@EntryPoint
@InstallIn(SingletonComponent::class)
interface UpdateEntryPoint {
    fun appUpdates(): AppUpdates
}

/** The weekly check: asks every installed emulator and tool for its newest version, then tells the owner about new ones. */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val updates = EntryPointAccessors.fromApplication(applicationContext, UpdateEntryPoint::class.java).appUpdates()
        val summary = updates.check()
        Log.i(TAG, "weekly check: $summary")
        UpdateNotifier.announce(applicationContext, updates.available.value)
        return Result.success()
    }
}

object UpdateScheduler {
    private const val NAME = "app-updates"
    private const val WEEK_DAYS = 7L

    /** Queues the check once a week, when there is a connection. Safe to call on every start: an existing schedule is updated in place. */
    fun schedule(context: Context) {
        val request =
            PeriodicWorkRequestBuilder<UpdateWorker>(WEEK_DAYS, TimeUnit.DAYS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

/** The "updates available" notification. It names each version once, so a week with nothing new stays quiet. */
object UpdateNotifier {
    private const val CHANNEL = "updates"
    private const val ID = 4201
    private const val LISTED = 3

    fun announce(context: Context, updates: List<AppUpdate>) {
        val prefs = context.getSharedPreferences("update_notified", Context.MODE_PRIVATE)
        // Only updates that were really shown count as told, so allowing notifications later still announces what is waiting.
        val told = prefs.getStringSet("shown", emptySet()).orEmpty()
        val keys = updates.map { "${it.id}@${it.tag}" }.toSet()
        val fresh = updates.filter { "${it.id}@${it.tag}" !in told }
        Log.i(TAG, "updates=${updates.size} new=${fresh.size} allowed=${allowed(context)}")
        if (fresh.isEmpty() || !allowed(context)) return
        prefs.edit().putStringSet("shown", keys).apply()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "App updates", NotificationManager.IMPORTANCE_DEFAULT))
        val names = fresh.take(LISTED).joinToString(", ") { it.name } + if (fresh.size > LISTED) " and ${fresh.size - LISTED} more" else ""
        val open =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(if (fresh.size == 1) "1 update available" else "${fresh.size} updates available")
                .setContentText(names)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
        manager.notify(ID, notification)
    }

    /** True when the app may show notifications (Android 13 and up asks the owner once). */
    fun allowed(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()
}
