plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.qureo.webapp"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "1.1.3"
    }

    flavorDimensions += "app"

    productFlavors {
        create("user") {
            dimension = "app"
            applicationId = "com.qureo.portal"
            resValue("string", "app_name", "Qureo")
            resValue("string", "app_tagline", "حل الفصول")
            buildConfigField("String", "START_URL", "\"https://qureo-portal.vercel.app/\"")
            manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher"
            manifestPlaceholders["appIconRound"] = "@mipmap/ic_launcher_round"
        }
        create("admin") {
            dimension = "app"
            applicationId = "com.qureo.portal.admin"
            resValue("string", "app_name", "Qureo Admin")
            resValue("string", "app_tagline", "لوحة التحكم")
            buildConfigField("String", "START_URL", "\"https://qureo-portal.vercel.app/admin\"")
            manifestPlaceholders["appIcon"] = "@mipmap/ic_launcher_admin"
            manifestPlaceholders["appIconRound"] = "@mipmap/ic_launcher_admin_round"
        }
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        create("stable") {
            storeFile = rootProject.file("signing/qureo-release.jks")
            storePassword = "qureo-release-2026"
            keyAlias = "qureo"
            keyPassword = "qureo-release-2026"
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            // Same key as the published builds, so a new APK installs over the old one
            // and keeps the app data.
            signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("stable")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation("com.google.firebase:firebase-messaging:24.1.0")
}
