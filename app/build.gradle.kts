import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

val releaseProperties = Properties().apply {
    val keystoreProps = rootProject.file("keystore.properties")
    val releaseProps = rootProject.file("release.properties")
    val propertiesFile = when {
        keystoreProps.isFile -> keystoreProps
        releaseProps.isFile -> releaseProps
        else -> null
    }
    if (propertiesFile != null) {
        propertiesFile.inputStream().use { load(it) }
    }
}

// Owner-provided environment secrets override the ignored local properties.
// This allows signing in a protected GitHub Actions environment without
// writing passwords to a project file or committing private credentials.
fun signingValue(vararg properties: String, environment: String): String? =
    System.getenv(environment)?.takeIf { it.isNotBlank() }
        ?: properties.firstNotNullOfOrNull { key ->
            releaseProperties.getProperty(key)?.trim()?.takeIf { it.isNotBlank() }
        }

// Both files belong in the project root, not in app/ and never in source control.
// Use keystore.properties (ignored) or protected CI environment variables.
val defaultRootKeystore = listOf("release-keystore.jks", "bingattban.keystore")
    .map { name -> rootProject.file(name) }.firstOrNull { it.isFile }
val releaseStoreFile = signingValue("storeFile", "key.store", "keystore", environment = "NAJIM_RELEASE_STORE_FILE")
    ?: if (
        defaultRootKeystore != null &&
        (signingValue("storePassword", "key.store.password", environment = "NAJIM_RELEASE_STORE_PASSWORD") != null ||
            signingValue("keyAlias", "key.alias", environment = "NAJIM_RELEASE_KEY_ALIAS") != null)
    ) {
        requireNotNull(defaultRootKeystore).name
    } else {
        null
    }
val releaseStorePassword = signingValue("storePassword", "key.store.password", environment = "NAJIM_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "key.alias", environment = "NAJIM_RELEASE_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "key.alias.password", environment = "NAJIM_RELEASE_KEY_PASSWORD")

val signingParts = listOf(
    releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword
)
require(signingParts.all { it != null } || signingParts.all { it == null }) {
    "Incomplete release signing settings: specify all four values (storeFile, storePassword, keyAlias, keyPassword) in keystore.properties or none."
}
val releaseSigningEnabled = signingParts.all { it != null }
if (releaseSigningEnabled) {
    require(rootProject.file(requireNotNull(releaseStoreFile)).isFile) {
        "Release keystore not found (${releaseStoreFile}); check root project file or protected CI environment."
    }
}

android {
    namespace = "com.najimwifi.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.najimwifi.app"

        minSdk = 30
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        versionCode = 2
        versionName = "1.1"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Exclude duplicate Apache HTTP dependency metadata from Java resource packaging.
    // Keep the HTTP libraries themselves: Google Drive still depends on them.
    packaging {
        resources {
            excludes.add("/META-INF/DEPENDENCIES")
        }

        // Preserve already-stripped vendor native libraries across standard desktop and ARM Gradle hosts.
        jniLibs {
            keepDebugSymbols += listOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so",
                "**/libsqlcipher.so"
            )
        }
    }

    signingConfigs {
        if (releaseSigningEnabled) {
            create("release") {
                storeFile = rootProject.file(requireNotNull(releaseStoreFile))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        getByName("release") {
            isDebuggable = false
            isMinifyEnabled = true
            // Keep resource shrink disabled until Arabic UI and signed release
            // resource verification on real devices is complete.
            isShrinkResources = false

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            if (releaseSigningEnabled) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
}

// Room schema export for versioned migrations and final acceptance tests.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")

    implementation(libs.androidx.activity.compose)
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment:1.8.9")
    implementation(libs.androidx.navigation.compose)

    implementation(libs.google.material.components)

    // Room 2.x stable, including Kotlin/Flow DAO support.
    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")

    // Stable versions verified against the AndroidX and Zetetic releases.
    implementation("androidx.datastore:datastore-preferences:1.2.1")
    implementation("net.zetetic:sqlcipher-android:4.19.1")
    implementation("androidx.sqlite:sqlite:2.7.0")

    // STEP 10.02: explicit Google consent and Android background scheduler.
    implementation("com.google.android.gms:play-services-auth:22.0.0")
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    // PHASE 12.01: unit fixtures and on-device Room/invariant verification.
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Debug builds need no keystore. Release publication requires owner-supplied credentials.
// This check runs only for release packaging, never for ordinary import/sync/tests.
val verifyReleaseSigning = tasks.register("verifyReleaseSigning") {
    group = "verification"
    description = "Verify the owner-supplied release signing configuration before publishing"
    doLast {
        check(releaseSigningEnabled) {
            "Release is not signed. Copy keystore.properties.example to keystore.properties, " +
                "place release-keystore.jks at project root, and fill the four signing fields " +
                "(or NAJIM_RELEASE_* environment variables)."
        }
        check(rootProject.file(requireNotNull(releaseStoreFile)).isFile) {
            "Release keystore file is missing."
        }
    }
}

tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    dependsOn(verifyReleaseSigning)
}
