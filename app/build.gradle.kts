// :app 组装层：Application（Hilt 入口）、MainActivity、模块组装
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.expfal.yunayu.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.expfal.yunayu.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 8
        versionName = "2.0.0"
    }

    // CI 可注入 YUNAYU_KEYSTORE_FILE 使用同一把 debug 钥匙签包；本地无该变量时沿用默认 debug。
    val yunayuKeystoreFile = System.getenv("YUNAYU_KEYSTORE_FILE")?.takeIf { it.isNotBlank() }
    signingConfigs {
        if (yunayuKeystoreFile != null) {
            create("yunayuDebug") {
                storeFile = file(yunayuKeystoreFile)
                storePassword = System.getenv("YUNAYU_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = System.getenv("YUNAYU_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = System.getenv("YUNAYU_KEY_PASSWORD") ?: "android"
            }
        }
    }

    buildTypes {
        debug {
            if (yunayuKeystoreFile != null) {
                signingConfig = signingConfigs.getByName("yunayuDebug")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":data"))
    implementation(project(":domain"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.splashscreen)

    implementation(libs.androidx.work.runtime.ktx)
}
