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
        maven { url = java.net.URI.create("https://jitpack.io") }
    }
}

rootProject.name = "BastionTerm"

include(":app")
include(":core:common")
include(":core:model")
include(":core:domain")
include(":core:designsystem")
include(":core:security")
include(":core:database")
include(":core:network")
include(":core:data")
include(":core:terminal-emulator")
include(":feature:sync-share")
include(":feature:terminal")
include(":feature:hosts")
