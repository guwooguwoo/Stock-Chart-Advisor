plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.my.stockai"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.my.stockai"
        minSdk = 26 // Android 8.0 이상 (갤럭시 S24 울트라 완벽 지원)
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    
    // 안드로이드 공식 암호화 저장소 (API 키 안전 보관용)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    
    // Groq 및 Gemini REST API 통신용 OkHttp
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    
    // 백그라운드 비동기 작업용 코루틴
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
