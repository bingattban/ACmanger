
pluginManagement {
    // The Compose marker POM has failed intermittently on independent CI runners.
    // Resolve the same official implementation directly, using the catalog's version.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                requested.version?.let { version ->
                    useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:$version")
                }
            }
        }
    }
    repositories {
        google()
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

rootProject.name = "نجم واي فاي"

include(":app")
