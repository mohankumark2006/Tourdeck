import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// TOUR DECK OS: the dashboard. It knows nothing about Android Auto; the app gives it an OsHost.
plugins {
    id("com.android.library")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.tourdeck.os"
    compileSdk = 36
    // A library's resources lose silently to same-named ones in the app.
    resourcePrefix = "os_"

    defaultConfig { minSdk = (findProperty("testMinSdk") as String?)?.toInt() ?: 26 }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

dependencies {
    // Newer Compose needs Android Gradle plugin 9.1 and compileSdk 37, which the receiver is not on.
    implementation(platform("androidx.compose:compose-bom:2025.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("org.maplibre.gl:android-sdk:13.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}
