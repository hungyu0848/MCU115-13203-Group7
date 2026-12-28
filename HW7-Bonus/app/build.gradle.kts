import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// 金鑰放在 local.properties (MAPS_API_KEY=...)，建置時才填入 AndroidManifest.xml，不會被 commit
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.example.hw7bonus"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.hw7bonus"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        manifestPlaceholders["MAPS_API_KEY"] = localProperties.getProperty("MAPS_API_KEY", "")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    testOptions {
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")

    // Google 地圖
    implementation("com.google.android.gms:play-services-maps:19.2.0")
    // Directions API
    implementation("com.google.maps:google-maps-services:2.2.0")
    // PolyUtil：把 Directions API 回傳的編碼路線解成座標
    implementation("com.google.maps.android:android-maps-utils:3.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.10.0")
    testImplementation("org.robolectric:robolectric:4.16")
}
