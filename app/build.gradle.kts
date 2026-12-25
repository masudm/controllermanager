plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Where "This isn't happening" reports go. The QR code on the report screen opens a
// pre-filled "new issue" page here. Override with -PreportUrl=... or in gradle.properties.
val reportUrl: String = (project.findProperty("reportUrl") as String?)
    ?: "https://github.com/masudm/controllermanager/issues/new"

val unreleasedVersionCode = 1
val unreleasedVersionName = "0.1.0-prototype"
val majorVersionMultiplier = 10_000
val minorVersionMultiplier = 100
val releaseVersionPattern = Regex("""(0|[1-9]\d?)\.(0|[1-9]\d?)\.(0|[1-9]\d?)""")

fun versionCodeFor(version: String): Int {
    val match = requireNotNull(releaseVersionPattern.matchEntire(version)) {
        "releaseVersion must be MAJOR.MINOR.PATCH, each 0-99 without leading zeros, but was '$version'."
    }
    val (major, minor, patch) = match.destructured
    val versionCode = major.toInt() * majorVersionMultiplier +
        minor.toInt() * minorVersionMultiplier +
        patch.toInt()
    require(versionCode > 0) { "releaseVersion must be greater than 0.0.0." }
    return versionCode
}

val releaseVersion: String? = providers.gradleProperty("releaseVersion").orNull
val appVersionCode = releaseVersion?.let(::versionCodeFor) ?: unreleasedVersionCode
val appVersionName = releaseVersion ?: unreleasedVersionName

android {
    namespace = "com.padpilot"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.padpilot"
        minSdk = 24
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        buildConfigField("String", "REPORT_URL", "\"$reportUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Power-user backends
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:6.1")

    // QR code for scenario reports
    implementation("com.google.zxing:core:3.5.3")

    testImplementation("junit:junit:4.13.2")
}
