plugins {
    id("com.android.application")
}

android {
    namespace = "jp.ac.example.virtualpetwatch"
    compileSdk = 36

    defaultConfig {
        applicationId = "jp.ac.example.virtualpetwatch"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
