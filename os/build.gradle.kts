import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

// TOUR DECK OS: the dashboard. It knows nothing about Android Auto; the app gives it an OsHost.
plugins {
    id("com.android.library")
    kotlin("android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The address of a Valhalla server for motorcycle routes, for example "tourdeck.motorcycle.server=https://routes.example.org"
// in local.properties, which is not in Git, or with -P for one build. Without it the app offers car routes only.
fun local(name: String) = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}.getProperty(name) ?: findProperty(name) as String? ?: ""

val motorcycleServer = local("tourdeck.motorcycle.server")
// A public page or address where the weather service can reach whoever publishes the app, for example
// "tourdeck.contact=https://example.org/tourdeck". It is sent with every weather question; MET Norway wants one.
val contact = local("tourdeck.contact")

android {
    namespace = "app.tourdeck.os"
    compileSdk = 36
    // A library's resources lose silently to same-named ones in the app.
    resourcePrefix = "os_"

    defaultConfig {
        minSdk = (findProperty("testMinSdk") as String?)?.toInt() ?: 26
        buildConfigField("String", "MOTORCYCLE_SERVER", "\"$motorcycleServer\"")
        buildConfigField("String", "CONTACT", "\"$contact\"")
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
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
    // The one with both renderers: Vulkan where the phone has it, as before, and OpenGL ES on older phones without it.
    // The plain "android-sdk" is Vulkan only and cannot draw there at all.
    implementation("org.maplibre.gl:android-sdk-vulkan-opengl:13.8.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}

// The whole set draws screens for two Android versions, which needs more than Gradle's default of 512 MB. Up to eight
// versions are loaded and never let go, so a new process takes over after some classes.
tasks.withType<Test>().configureEach {
    maxHeapSize = "1024m"
    setForkEvery(6)
}
