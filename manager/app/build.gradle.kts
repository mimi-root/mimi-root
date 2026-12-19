// Mimi Manager 应用模块构建脚本
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.mimi.manager"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mimi.manager"
        // 最低 Android 12（API 31）
        minSdk = 31
        targetSdk = 35
        versionCode = 2
        versionName = "v0.2-beta"
        // 仅保留 arm64-v8a（工程本身无 native 库，此配置为后续扩展预留）
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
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
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    // Compose BOM 统一管理 Compose 各库版本
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose UI 与 Material 3
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    debugImplementation("androidx.compose.ui:ui-tooling")

    // Navigation Compose：底部 Tab 的页面切换
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // 协程：执行 su 命令时切到 IO 线程
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
