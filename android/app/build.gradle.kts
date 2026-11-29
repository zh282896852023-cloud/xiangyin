plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.xiangyin.miedoutong"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.xiangyin.miedoutong"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // 调试包通过 adb reverse 访问电脑上的 Flask 服务，仅调试包放行本地 HTTP
            buildConfigField("String", "APP_BASE_URL", "\"http://127.0.0.1:5003/\"")
        }
        release {
            // 正式版只走 HTTPS，部署后替换为真实域名
            buildConfigField("String", "APP_BASE_URL", "\"https://api.xiangyin.example.com/\"")
            isMinifyEnabled = false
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
    // FileProvider：给系统相机提供可写的缓存文件 URI
    implementation("androidx.core:core:1.12.0")
    // 端侧中文文字识别（模型随安装包，不联网、不上传图片）
    implementation("com.google.mlkit:text-recognition-chinese:16.0.0")
}
