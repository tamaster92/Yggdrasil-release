plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val releaseKeystorePath: String? = System.getenv("YGG_KEYSTORE_FILE")

/** A CI secret as a Kotlin string literal for BuildConfig; blank when the secret is not set. */
fun buildSecret(name: String): String = "\"" + System.getenv(name).orEmpty().replace("\\", "\\\\").replace("\"", "\\\"") + "\""

android {
    namespace = "dev.yggdrasil.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.yggdrasil.launcher"
        minSdk = 33
        targetSdk = 33
        versionCode = 37
        versionName = "0.23.1"
        // The ScreenScraper developer pair, from the CI secrets. Builds made without them get blanks and ask for the pair.
        buildConfigField("String", "SS_DEV_ID", buildSecret("YGG_SS_DEV_ID"))
        buildConfigField("String", "SS_DEV_PASSWORD", buildSecret("YGG_SS_DEV_PASSWORD"))
        // Where feedback is sent (the relay Worker). Blank builds only offer the share sheet.
        buildConfigField("String", "FEEDBACK_URL", buildSecret("YGG_FEEDBACK_URL"))
    }

    signingConfigs {
        // Wired from repository secrets by .github/workflows/release.yml. Debug builds use the default debug keystore.
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("YGG_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("YGG_KEY_ALIAS")
                keyPassword = System.getenv("YGG_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // The developer tools (Debug menu, probes, route jump) are in every debug build, and in a release build only when
        // YGG_DEV_MENU=true is set. The public release is built without it.
        debug {
            buildConfigField("boolean", "DEV_MENU", "true")
        }
        release {
            buildConfigField("boolean", "DEV_MENU", (System.getenv("YGG_DEV_MENU") == "true").toString())
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    // profiles/systems/*.json ship inside the app as assets/systems/*.json.
    sourceSets["main"].assets.srcDirs("$rootDir/profiles")
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

// The screen tests need the debug-only Compose test manifest, so unit tests run for the debug variant only.
androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enableUnitTest = false }
}

dependencies {
    implementation(project(":core-model"))
    implementation(project(":core-design"))
    implementation(project(":core-data"))
    implementation(project(":core-display"))
    implementation(project(":core-input"))
    implementation(project(":feature-home"))
    implementation(project(":feature-library"))
    implementation(project(":feature-showcase"))
    implementation(project(":feature-apps"))
    implementation(project(":feature-trophies"))
    implementation(project(":feature-settings"))
    implementation(project(":feature-emulators"))
    implementation(project(":feature-search"))
    implementation(project(":feature-edithome"))
    implementation(project(":feature-options"))
    implementation(project(":feature-launch"))
    implementation(project(":feature-companion"))
    implementation(project(":feature-overlay"))
    implementation(project(":feature-setup"))
    implementation(project(":feature-theme"))
    implementation(project(":feature-playtime"))
    implementation(project(":feature-transfer"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.work.runtime)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.kotlinx.coroutines.test)
}
