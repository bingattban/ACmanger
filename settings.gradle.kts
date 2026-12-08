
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
        // Kotlin artifacts are published to Maven Central, not Google Maven.
        // Avoid querying Google for them (including Compose compiler).
        google {
            content {
                excludeGroupByRegex("org[.]jetbrains[.]kotlin([.].*)?")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        // Kotlin artifacts are published to Maven Central, not Google Maven.
        // Avoid querying Google for them (including Compose compiler).
        google {
            content {
                excludeGroupByRegex("org[.]jetbrains[.]kotlin([.].*)?")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "نجم واي فاي"

include(":app")
