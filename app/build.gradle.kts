import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
    alias(libs.plugins.baselineprofile)
}

// Release signing: keystore.properties (local, git-ignored) or MUTEIFY_* environment
// variables (CI). Without either, assembleRelease produces an unsigned APK.
val signingProps = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.isFile }?.inputStream()?.use(::load)
}
fun signingValue(key: String, env: String): String? =
    signingProps.getProperty(key) ?: System.getenv(env)?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("storeFile", "MUTEIFY_KEYSTORE_FILE")

android {
    namespace = "com.muteify.app"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.muteify.app"
        minSdk = 26
        targetSdk = 36
        // CI passes these from the release tag (-PversionName=1.2.3 -PversionCode=10203).
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Where the app looks for new versions. -PupdateApi=<url> points it elsewhere, for
        // testing the updater against a local server.
        val updateApi = findProperty("updateApi") as String?
        buildConfigField(
            "String",
            "UPDATE_API",
            "\"${updateApi ?: "https://api.github.com/repos/vitorferreira9/Muteify/releases/latest"}\"",
        )
        // Release builds update themselves; debug builds only when given a test source.
        buildConfigField("boolean", "UPDATES_ENABLED", (updateApi != null).toString())
    }

    signingConfigs {
        if (releaseStoreFile != null) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile)
                storePassword = signingValue("storePassword", "MUTEIFY_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "MUTEIFY_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "MUTEIFY_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            buildConfigField("boolean", "UPDATES_ENABLED", "true")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipeExtractor uses java.nio.file, which Android has only from API 33.
        isCoreLibraryDesugaringEnabled = true
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    // Unit tests run classes that log (android.util.Log) and read SystemClock: the stubs
    // return 0/null instead of throwing, so player and ViewModel logic runs on the JVM.
    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    // Lists the app's languages (values-*/strings.xml) to Android 13+, which then offers
    // a per-app language in system settings. Without a choice the device language is used;
    // English is the fallback for any language without a translation.
    androidResources {
        generateLocaleConfig = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    // Installs the app's and libraries' Baseline Profiles on sideloaded installs (no Play Store).
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.youtube.player.core)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.mediarouter)
    implementation(libs.androidx.palette)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.work.runtime)
    implementation(libs.newpipe.extractor)
    // Draws the QR code that shares a playlist, and reads it from the camera in Import.
    implementation(libs.zxing.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    coreLibraryDesugaring(libs.desugar.jdk.libs.nio)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
