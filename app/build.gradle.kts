import java.util.Properties

plugins {
    id("com.android.application")
}

// リリース署名（Q-06）。鍵と設定はリポジトリ外: プロジェクト直下の keystore.properties（.gitignore 済み）
//   storeFile=C:/keys/vpw-release.jks
//   storePassword=...
//   keyAlias=vpw
//   keyPassword=...
// 無いときは release も debug 鍵で署名する（CI や他の開発者のビルドを止めない）。
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseKey = keystoreProperties.getProperty("storeFile") != null
if (hasReleaseKey) {
    // 4 項目そろっていないと assembleRelease が分かりにくい null エラーで落ちるので、先に確かめる
    val missing = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
        .filter { keystoreProperties.getProperty(it).isNullOrBlank() }
    require(missing.isEmpty()) { "keystore.properties に ${missing.joinToString()} がありません（docs/release.md §3）" }
    require(rootProject.file(keystoreProperties.getProperty("storeFile")).exists()) {
        "keystore.properties の storeFile が見つかりません: ${keystoreProperties.getProperty("storeFile")}"
    }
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
        versionCode = 2
        versionName = "0.9.0"
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
