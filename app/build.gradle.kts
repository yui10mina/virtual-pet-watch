plugins {
    id("com.android.application")
}

// google-services.json is project-specific and is supplied locally after Firebase setup.
// Keeping this conditional lets the prototype build before Firebase is configured.
if (file("google-services.json").exists()) {
    apply(plugin = "com.google.gms.google-services")
    // Crashlytics（E-05）。参加者に連絡せずクラッシュを把握する。google-services.json が無い環境では外す
    apply(plugin = "com.google.firebase.crashlytics")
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

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    implementation(platform("com.google.firebase:firebase-bom:34.16.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("com.google.firebase:firebase-messaging")
    implementation("com.google.firebase:firebase-crashlytics")

    // domain/ は Android 依存なしの純 Java なので JUnit でそのままテストする
    testImplementation("junit:junit:4.13.2")
}
