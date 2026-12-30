plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.park.nurselog"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.park.nurselog"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    // 앱 안에 내장한 웹 자산(assets/www)은 이미 압축된 woff2·png·zip 이라 다시 압축하지 않는다
    androidResources {
        noCompress += listOf("woff2")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Gradle이 사용자 home을 찾지 못하는 환경에서도 Robolectric 캐시가 쓰이도록
                val home = System.getenv("HOME") ?: System.getProperty("user.home")
                if (!home.isNullOrEmpty()) it.systemProperty("user.home", home)
                val roboDir = System.getenv("ROBOLECTRIC_DEPS_DIR")
                if (!roboDir.isNullOrEmpty()) {
                    it.systemProperty("robolectric.offline", "true")
                    it.systemProperty("robolectric.dependency.dir", roboDir)
                }
            }
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.webkit:webkit:1.12.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.6.1")
}
