plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.vst.walls"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.vst.walls"
        minSdk = 26
        targetSdk = 36
        // 1.2.3 -> 10203. Raise both for every release; the git tag must be "v" + versionName.
        versionCode = 10200
        versionName = "1.2.0"
        // A test build one version higher, which android.yml packs into the normal test build to try updating (-PtestUpdate).
        if (project.hasProperty("testUpdate")) versionCode = versionCode!! + 1

        // Where the app downloads the nightly catalog (GitHub Pages, see catalog.yml).
        // Until it is published, or without internet, the app uses the catalog bundled into the APK.
        buildConfigField("String", "CATALOG_URL", "\"https://vst007.github.io/vst-walls/\"")
        // The newest published release, written by the same job.
        buildConfigField("String", "UPDATE_URL", "\"https://vst007.github.io/vst-walls/app.json\"")
    }

    // One fixed debug key in the repo, so every CI build is signed the same way and a new
    // APK installs over the old one. A debug key is not a secret: never use it for a store release.
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        // The real key is never in the repo: release.yml passes it in from GitHub's secrets (see RELEASING.md).
        // Without it, the release build still compiles but stays unsigned.
        val releaseKey = System.getenv("RELEASE_KEYSTORE")
        if (!releaseKey.isNullOrEmpty()) create("release") {
            storeFile = file(releaseKey)
            storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            keyAlias = "vst-walls"
            keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
        }
    }

    buildTypes {
        debug {
            // The published catalog doesn't know what is still being built, so a test build shows the one inside it.
            buildConfigField("String", "CATALOG_URL", "\"\"")
            // The real update would install the real app, so a test build only knows the pretend update inside it.
            buildConfigField("String", "UPDATE_URL", "\"asset:update/app.json\"")
            if (project.hasProperty("testUpdate")) versionNameSuffix = "-updated"
            applicationIdSuffix = ".debug" // a separate app, so test and release versions install side by side
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // release-notes/<version>.md is also the app's What's new.
    sourceSets.getByName("main").assets.srcDir("../release-notes")

    // Leaves out a block that only Google can read. F-Droid doesn't accept it.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true // AppScreensTest starts the real app
        // There is no local build, so the build log has to say why a test failed.
        unitTests.all { it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.work:work-runtime-ktx:2.10.0") // newer ones may need a newer toolchain

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")

    testImplementation("junit:junit:4.13.2")
    // Real Android drawing inside unit tests, to compare the preview with the finished wallpaper.
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.work:work-testing:2.10.0")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
}
