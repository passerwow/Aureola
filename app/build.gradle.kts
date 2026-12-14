import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.luckring.self"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.luckring.self"
        minSdk = 26
        targetSdk = 34
        versionCode = 24
        versionName = "1.0.0"
    }

    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    val releaseStorePath = keystoreProps.getProperty("storeFile")
        ?: System.getenv("LUCKRING_STORE_FILE")
        ?: "luckring-self-release.jks"
    val releaseKsFile = file(releaseStorePath)
    val releaseStorePass = keystoreProps.getProperty("storePassword") ?: System.getenv("LUCKRING_STORE_PASS")
    val releaseKeyAlias = keystoreProps.getProperty("keyAlias") ?: System.getenv("LUCKRING_KEY_ALIAS")
    val releaseKeyPass = keystoreProps.getProperty("keyPassword") ?: System.getenv("LUCKRING_KEY_PASS")
    val hasReleaseSigning = releaseKsFile.exists() && !releaseStorePass.isNullOrBlank() && !releaseKeyAlias.isNullOrBlank() && !releaseKeyPass.isNullOrBlank()

    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = releaseKsFile
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
        buildConfig = true
    }
}

base {
    archivesName.set("LuckRingSelf-v${android.defaultConfig.versionName}")
}

dependencies {
    implementation(project(":ui"))
    implementation(project(":service"))
    implementation(project(":data"))
    implementation(project(":domain"))
    implementation(project(":ble"))
    implementation(project(":protocol"))
    implementation(platform(libs.compose.bom))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.timber)
}
