plugins {
    id("com.android.application")
}

android {
    namespace = "id.hu.cm390"
    compileSdk = 33

    defaultConfig {
        applicationId = "id.hu.diplay.wireless"
        minSdk = 21
        targetSdk = 28
        versionCode = 150
        versionName = "0.1.148-id.1"
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = false
            enableV3Signing = false
            enableV4Signing = false
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}

// Uses only Android framework APIs. Keep AndroidX out of the APK for old HU parsers.
dependencies {}
