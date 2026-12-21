package dev.yggdrasil.app

/**
 * The ScreenScraper developer pair that release builds carry, read from the CI secrets `YGG_SS_DEV_ID` and `YGG_SS_DEV_PASSWORD`
 * when the app is built. Blank in a build made without them. The pair is the developer's, not a user's: users only add their own login.
 */
object BuiltInKeys {
    val ssDevId: String get() = BuildConfig.SS_DEV_ID
    val ssDevPassword: String get() = BuildConfig.SS_DEV_PASSWORD

    /** True when this build carries a developer pair, so the developer boxes are not shown. */
    val screenScraperDeveloper: Boolean get() = ssDevId.isNotBlank() && ssDevPassword.isNotBlank()
}
