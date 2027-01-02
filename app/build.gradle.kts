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
        versionCode = 30
        versionName = "0.10.0"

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

    // v0.10.0: 온디바이스 AI 모델(.task·.tflite)은 MediaPipe 가 자산 경로로 바로 읽으므로 압축하지 않습니다.
    androidResources {
        noCompress += listOf("task", "tflite")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all {
                // Robolectric용 Android 14 프레임워크 jar가 이 환경에 미리 받아져 있으면 그것을 씁니다(없으면 기본 해석).
                val depsDir = file("/workspace/_work/robolectric-deps")
                if (depsDir.isDirectory) {
                    it.systemProperty("robolectric.dependency.dir", depsDir.absolutePath)
                    it.systemProperty("robolectric.offline", "true")
                }
                // Robolectric 네이티브 렌더링은 폰트 자산(약 150MB)을 java.io.tmpdir에 먼저 풉니다.
                // 기본 /tmp가 작은(128MB) 환경에서는 이 환경변수로 넓은 임시 폴더를 지정합니다.
                System.getenv("ROBOLECTRIC_TMPDIR")?.takeIf { it.isNotBlank() }?.let { dir ->
                    it.systemProperty("java.io.tmpdir", dir)
                }
            }
        }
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

    // v0.10.0: 온디바이스 무료 AI — 손 21관절(Hand Landmarker) + 사물 감지(Object Detector). Apache 2.0, 오프라인.
    implementation("com.google.mediapipe:tasks-vision:0.10.21")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
}
