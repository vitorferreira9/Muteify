// Generates the app's Baseline Profile: the classes and methods used at startup and on the
// main screens, compiled ahead of time on install so the first launches and scrolls are fast.
//
//   ./gradlew :app:generateBaselineProfile
//
// Needs an emulator or device on Android 13+ (or rooted 9+). It installs a release build of
// com.muteify.app, which replaces any copy already there: use an emulator, not the phone
// with your library. The result lands in app/src/release/generated/baselineProfiles/.
plugins {
    alias(libs.plugins.android.test)
    alias(libs.plugins.baselineprofile)
}

android {
    namespace = "com.muteify.baselineprofile"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        minSdk = 28
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    targetProjectPath = ":app"
}

baselineProfile {
    useConnectedDevices = true
}

dependencies {
    implementation(libs.androidx.test.ext.junit)
    implementation(libs.androidx.uiautomator)
    implementation(libs.androidx.benchmark.macro.junit4)
}
