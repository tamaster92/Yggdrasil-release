pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "yggdrasil"

include(
    ":app",
    ":core-model",
    ":core-design",
    ":core-data",
    ":core-display",
    ":core-input",
    ":feature-home",
    ":feature-library",
    ":feature-showcase",
    ":feature-apps",
    ":feature-trophies",
    ":feature-settings",
    ":feature-emulators",
    ":feature-search",
    ":feature-edithome",
    ":feature-options",
    ":feature-launch",
    ":feature-companion",
    ":feature-overlay",
    ":feature-setup",
    ":feature-theme",
    ":feature-playtime",
    ":feature-transfer",
)
