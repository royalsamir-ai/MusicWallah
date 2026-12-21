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
        maven { url = uri("https://jitpack.io") }
    }
}

rootProject.name = "MusicWallah"

// All Phases (1–8) Active Modules
include(
    ":app",
    ":core:model",
    ":core:common",
    ":core:domain",
    ":core:database",
    ":core:datastore",
    ":core:network",
    ":core:extractor",
    ":core:audiofx",
    ":core:lyrics",
    ":core:recognition",
    ":core:downloads",
    ":core:p2p",
    ":core:importers",
    ":core:analytics-local",
    ":core:remote-config",
    ":core:feature-flags",
    ":core:player",
    ":core:ui",
    ":core:widgets",
    ":core:auto",
    ":core:alarm",
    ":feature:home",
    ":feature:search",
    ":feature:player",
    ":feature:studio",
    ":feature:lyrics",
    ":feature:vault",
    ":feature:social",
    ":feature:wrapped",
    ":feature:settings",
)
