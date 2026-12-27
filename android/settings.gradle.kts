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
        // OsmAnd SDK Ivy / Maven repository for Core native binaries
        maven {
            url = java.net.URI("https://builder.osmand.net/ivy/")
        }
        maven {
            url = java.net.URI("https://jitpack.io")
        }
    }
}

rootProject.name = "AchourNavigation"
include(":app")
