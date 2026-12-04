import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
}

fun envOrNull(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

android {
    namespace = "com.spine.projectspine"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.spine.projectspine"
        minSdk = 27
        versionCode = 1
        versionName = "0.6.0"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        create("release") {
            val keystorePath = envOrNull("ANDROID_KEYSTORE_PATH")
            val keystorePassword = envOrNull("ANDROID_KEYSTORE_PASSWORD")
            val keyAlias = envOrNull("ANDROID_KEY_ALIAS")
            val keyPassword = envOrNull("ANDROID_KEY_PASSWORD")

            if (keystorePath != null && keystorePassword != null && keyAlias != null && keyPassword != null) {
                storeFile = file(keystorePath)
                storePassword = keystorePassword
                this.keyAlias = keyAlias
                this.keyPassword = keyPassword
            }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        checkReleaseBuilds = false
    }

    packaging {
        resources {
            excludes += setOf("META-INF/**", "**.bin")
        }
    }
}

// Release builds use debug signing in this repo (no production keystore committed).

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        freeCompilerArgs.addAll(
            "-Xno-param-assertions",
            "-Xno-receiver-assertions",
            "-Xno-call-assertions"
        )
    }
}

dependencies {
    implementation(libs.annotation)
    implementation(libs.dexkit)
    implementation(libs.flatbuffers.java)
    compileOnly(libs.xposed)
    compileOnly(project(":stub"))
}
