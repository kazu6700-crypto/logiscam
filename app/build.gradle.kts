plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.brinworks.logiscam"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.brinworks.logiscam"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "0.3.0"

        ndk {
            // 시험본 배포용으로 실제 휴대폰에서 쓰는 두 ABI만 담습니다.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        create("prototypeKey") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("prototypeKey")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("prototypeKey")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")

    // Apache 2.0. 자동 사각형 검출에만 사용합니다. 실패해도 수동 네 모서리 지정으로 동작합니다.
    implementation("org.opencv:opencv:4.9.0")

    // AR 줄자(ARMeasureActivity)에만 사용합니다. ARCore가 없는 기기에서도 앱은 설치·실행됩니다.
    implementation("com.google.ar:core:1.45.0")

    testImplementation("junit:junit:4.13.2")
}
