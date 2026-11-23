// A tiny app with one focused text box, used only by the test scripts to type into on the hidden emulator.
plugins {
    id("com.android.application")
}

android {
    namespace = "app.frosttech.testfield"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.frosttech.testfield"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "1"
    }
    buildTypes {
        release { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
