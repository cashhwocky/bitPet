plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.bitdroid.bitpet"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.bitdroid.bitpet"
        minSdk = 31
        targetSdk = 35
        versionCode = 2
        versionName = "1.1.0"
    }

    signingConfigs {
        create("release") {
            val ksPath = System.getenv("BITPET_KEYSTORE") ?: rootProject.file("signing/bitpet.jks").path
            storeFile = file(ksPath)
            storePassword = System.getenv("BITPET_STORE_PASSWORD") ?: "bitpetpublic"
            keyAlias = System.getenv("BITPET_KEY_ALIAS") ?: "bitpet"
            keyPassword = System.getenv("BITPET_KEY_PASSWORD") ?: "bitpetpublic"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures { buildConfig = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
