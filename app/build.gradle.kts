// :app 组装层：Application（Hilt 入口）、MainActivity、模块组装
import java.util.Properties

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
        versionCode = 9
        versionName = "2.1.0"
    }

    val localProperties = Properties().apply {
        providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
            .asText
            .orNull
            ?.let { load(it.reader()) }
    }
    fun resolveSigningProp(key: String): String? =
        providers.environmentVariable(key).orNull?.takeIf { it.isNotBlank() }
            ?: localProperties.getProperty(key)?.takeIf { it.isNotBlank() }

    // 环境变量优先（CI），本地回落至 gitignored 的 local.properties；均未配置时仅产未签名包（如 CI test 冒烟）。
    val yunayuKeystoreFile = resolveSigningProp("YUNAYU_KEYSTORE_FILE")
    val yunayuReleaseKeystoreFile = resolveSigningProp("YUNAYU_RELEASE_KEYSTORE_FILE")
    signingConfigs {
        if (yunayuKeystoreFile != null) {
            create("yunayuDebug") {
                storeFile = rootProject.file(yunayuKeystoreFile)
                storePassword = resolveSigningProp("YUNAYU_KEYSTORE_PASSWORD") ?: "android"
                keyAlias = resolveSigningProp("YUNAYU_KEY_ALIAS") ?: "androiddebugkey"
                keyPassword = resolveSigningProp("YUNAYU_KEY_PASSWORD") ?: "android"
            }
        }
        if (yunayuReleaseKeystoreFile != null) {
            create("yunayuRelease") {
                storeFile = rootProject.file(yunayuReleaseKeystoreFile)
                storePassword = resolveSigningProp("YUNAYU_RELEASE_KEYSTORE_PASSWORD").orEmpty()
                keyAlias = resolveSigningProp("YUNAYU_RELEASE_KEY_ALIAS").orEmpty()
                keyPassword = resolveSigningProp("YUNAYU_RELEASE_KEY_PASSWORD").orEmpty()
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
            if (yunayuReleaseKeystoreFile != null) {
                signingConfig = signingConfigs.getByName("yunayuRelease")
            }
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
    implementation(libs.androidx.glance.appwidget)
}
