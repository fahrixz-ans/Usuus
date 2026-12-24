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
        // Diperlukan untuk MPAndroidChart (com.github.PhilJay:MPAndroidChart:v3.1.0)
        maven(url = "https://jitpack.io")
    }
}

rootProject.name = "TransactionFlow"
include(":app")
