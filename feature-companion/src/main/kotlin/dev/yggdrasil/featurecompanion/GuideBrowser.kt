package dev.yggdrasil.featurecompanion

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Holds the browser between tab switches, so leaving the Guides tab does not lose the page. The route that owns the companion also asks
 * it for Back, and destroys it when the companion closes.
 */
class BrowserHandle {
    internal var view: WebView? = null

    /** Set by the screen while it is shown: moves to the previous (-1) or next (1) tab. */
    internal var tabStepper: ((Int) -> Unit)? = null

    /** LB and RB step through the companion's tabs. Returns false when the screen is not showing, or a guide is open. */
    fun stepTab(delta: Int): Boolean = tabStepper?.also { it(delta) } != null

    /** True while the browser is on screen, so Back only goes through its history then. */
    var active: Boolean = false
        internal set

    fun canGoBack() = view?.canGoBack() == true

    fun goBack() {
        view?.goBack()
    }

    fun destroy() {
        view?.destroy()
        view = null
    }
}

/** A small browser for the owner's own guides: it opens on [startUrl] and stays on web pages. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ColumnScope.GuideBrowser(handle: BrowserHandle, startUrl: String, modifier: Modifier = Modifier) {
    DisposableEffect(handle) {
        handle.active = true
        onDispose { handle.active = false }
    }
    AndroidView(
        factory = { context ->
            handle.view?.also { (it.parent as? ViewGroup)?.removeView(it) }
                ?: WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.setSupportZoom(true)
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    isFocusable = true
                    isFocusableInTouchMode = true
                    webViewClient =
                        object : WebViewClient() {
                            // Only web pages: anything else, such as an app link, is ignored.
                            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                                request.url.scheme !in setOf("http", "https")
                        }
                    loadUrl(startUrl)
                    handle.view = this
                }
        },
        modifier = modifier.fillMaxSize(),
    )
}
