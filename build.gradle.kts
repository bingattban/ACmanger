
// AGP 9.3 has built-in Android Kotlin. Avoid a duplicate Kotlin Gradle plugin classpath.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
    alias(libs.plugins.ksp) apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}
