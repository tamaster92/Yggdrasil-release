package dev.yggdrasil.featureshowcase

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import java.io.File

/** A muted, looping preview of a downloaded game video. It pauses while the screen is not in front and frees the player when it leaves. */
@Composable
fun VideoPreview(path: String, corner: Dp, modifier: Modifier = Modifier, onFailed: () -> Unit = {}) {
    val context = LocalContext.current
    val player =
        remember(path) {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(File(path))))
                repeatMode = Player.REPEAT_MODE_ALL
                volume = 0f
                addListener(
                    object : Player.Listener {
                        // A video the phone cannot decode (for example H.264 4:4:4) would sit there black, so tell the screen.
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            android.util.Log.w("ygg-video", "cannot play $path: ${error.errorCodeName}")
                            onFailed()
                        }
                    },
                )
                prepare()
                playWhenReady = true
            }
        }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(player, lifecycle) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_PAUSE -> player.pause()
                    Lifecycle.Event.ON_RESUME -> player.play()
                    else -> Unit
                }
            }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            player.release()
        }
    }
    Box(modifier.clip(RoundedCornerShape(corner))) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    this.player = player
                }
            },
            update = { it.player = player },
            modifier = Modifier.fillMaxSize(),
        )
    }
}
