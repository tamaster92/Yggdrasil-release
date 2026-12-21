plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "dev.yggdrasil.core.input"
}

dependencies {
    api(project(":core-model"))
    implementation(libs.androidx.core.ktx)
    testImplementation(libs.junit)
}
