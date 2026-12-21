package dev.yggdrasil.app

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat
import dev.yggdrasil.core.model.NowPlaying

/**
 * Declared only so Android lets us ask for the active media sessions. It never reads a notification:
 * the grant is the "Notification access" switch the Now playing widget asks for.
 */
class NowPlayingListener : NotificationListenerService()

/** Reads what any app is playing through its media session. */
object NowPlayingSource {
    fun allowed(context: Context): Boolean = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

    fun current(context: Context): NowPlaying? {
        if (!allowed(context)) return null
        val manager = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val sessions =
            runCatching { manager.getActiveSessions(ComponentName(context, NowPlayingListener::class.java)) }
                .getOrDefault(emptyList())
        val playing = sessions.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: sessions.firstOrNull()
        val meta = playing?.metadata
        val title = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
        return if (playing == null || title.isNullOrBlank()) {
            null
        } else {
            NowPlaying(
                title = title,
                artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
                app = appLabel(context, playing.packageName),
                playing = playing.playbackState?.state == PlaybackState.STATE_PLAYING,
            )
        }
    }

    private fun appLabel(context: Context, pkg: String): String =
        runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg)
}
