plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/** The commit the app is built from, so a bug report can name the exact build. */
val commit: String = providers.exec {
    commandLine("git", "rev-parse", "--short", "HEAD")
    isIgnoreExitValue = true // A copy without the history still builds.
}.standardOutput.asText.map { it.trim().ifEmpty { "unknown" } }.getOrElse("unknown")

/** Set in CI. Without them a release build is signed with the debug key. */
val keystorePath: String? = System.getenv("PAPIER_KEYSTORE")

android {
    namespace = "io.github.alexanderop.papier"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.alexanderop.papier"
        minSdk = 36
        targetSdk = 37
        versionCode = (System.getenv("PAPIER_VERSION_CODE") ?: "1").toInt()
        versionName = "1.0.0"
        buildConfigField("String", "COMMIT", "\"$commit\"")
        // ML Kit's text recognition brings an 11 MB native library for each processor family; with all four the APK weighs
        // 53 MB instead of 23. Phones that run Android 16 (minSdk 36) are 64-bit ARM, and so is the emulator this is tested
        // on; an x86 Chromebook or emulator would need a build of its own.
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("PAPIER_KEYSTORE_PASSWORD")
                keyAlias = "papier"
                keyPassword = System.getenv("PAPIER_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // The screen tests in src/test run the real activity under Robolectric: they need the app's resources and assets.
    testOptions.unitTests.isIncludeAndroidResources = true

}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.serialization.json)
    // Google's code scanner: the barcode of a book without a camera permission or a camera library of our own.
    implementation(libs.code.scanner)
    // Google's document scanner: finds, crops and straightens a cover or a page, also without a camera permission.
    implementation(libs.document.scanner)
    // ML Kit's text recognition, bundled: reads the title on a cover and a passage on a page, on the phone.
    implementation(libs.text.recognition)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.kotest.property)
    testImplementation(libs.archunit)
    // Screen tests on the JVM: Robolectric is Android without a phone, the Compose test kit taps and reads the screen.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

tasks.withType<Test>().configureEach {
    // The Robolectric tests keep Android resources across screens and exhaust the default worker heap.
    maxHeapSize = "1536m"
    // ReleaseJourneyScreenTest walks the steps the signed APK is tested with.
    inputs.file("../bin/release-journey").withPropertyName("releaseJourney").withPathSensitivity(PathSensitivity.RELATIVE)
}
