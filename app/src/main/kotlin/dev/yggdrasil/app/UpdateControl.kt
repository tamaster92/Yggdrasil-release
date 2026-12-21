package dev.yggdrasil.app

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.yggdrasil.core.data.scrape.UrlConnectionFetcher
import dev.yggdrasil.core.data.update.UpdateChecker
import dev.yggdrasil.core.data.update.UpdateResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The About page's version and update check. It asks GitHub for the latest release of the public release repository. No login or
 * token is sent.
 */
@Singleton
class UpdateControl
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val scope: CoroutineScope,
    ) {
        private val checker = UpdateChecker(UrlConnectionFetcher(), REPO) { "" }

        init {
            // An earlier build kept a GitHub token here for the private repository; nothing reads it now, so it is removed.
            context.getSharedPreferences("updates", Context.MODE_PRIVATE).edit().remove("token").apply()
        }

        /** The installed version, for example `0.12.0`. */
        val versionName: String =
            runCatching {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    0,
                ).versionName
            }.getOrNull().orEmpty().ifBlank { "unknown" }

        /** The row text for the About page. */
        val versionLabel: String get() = "Version $versionName"

        /** Checks in the background and hands a one-line answer to [onResult] on the main thread's caller (the store toasts it). */
        fun check(onResult: (String) -> Unit) {
            scope.launch(Dispatchers.IO) {
                val text =
                    when (val r = checker.check(versionName)) {
                        UpdateResult.UpToDate -> "You are up to date ($versionName)"
                        is UpdateResult.Available -> "Update available: ${r.release.tag} (you have $versionName)"
                        is UpdateResult.Failed -> r.message
                    }
                onResult(text)
            }
        }

        private companion object {
            const val REPO = "tamaster92/Yggdrasil-release"
        }
    }
