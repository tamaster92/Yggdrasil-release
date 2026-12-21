package dev.yggdrasil.core.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Installed app icons, drawn once per app and kept in memory. */
internal object AppIconCache {
    private const val MAX_ICONS = 160
    private const val ICON_PX = 192
    private val cache = LruCache<String, ImageBitmap>(MAX_ICONS)

    fun cached(packageName: String): ImageBitmap? = cache.get(packageName)

    /** The app's launcher icon, or null when the package is not installed (the sample data's made-up apps). Call off the main thread. */
    fun load(context: Context, packageName: String): ImageBitmap? {
        cache.get(packageName)?.let { return it }
        val drawable = runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull() ?: return null
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, ICON_PX, ICON_PX)
        drawable.draw(Canvas(bitmap))
        return bitmap.asImageBitmap().also { cache.put(packageName, it) }
    }
}

/** An installed app's own icon. Shows [fallback] while it loads and when the package is not installed. */
@Composable
fun AppIcon(packageName: String, modifier: Modifier = Modifier, fallback: @Composable () -> Unit) {
    val context = LocalContext.current
    // Keyed on the package, so a composable reused for another app never shows the previous app's icon.
    var icon by remember(packageName) { mutableStateOf(AppIconCache.cached(packageName)) }
    LaunchedEffect(packageName) {
        if (icon == null) icon = withContext(Dispatchers.IO) { AppIconCache.load(context, packageName) }
    }
    val loaded = icon
    val clip =
        when (YggTheme.shapes.iconShape) {
            IconShape.Original -> RectangleShape
            IconShape.Rounded -> RoundedCornerShape(ROUNDED_ICON)
            IconShape.Round -> CircleShape
        }
    if (loaded != null) Image(loaded, null, modifier.clip(clip), contentScale = ContentScale.Fit) else fallback()
}

private val ROUNDED_ICON = 22.dp
