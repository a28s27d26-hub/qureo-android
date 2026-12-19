plugins {
    id("com.android.application")
}

android {
    namespace = "com.qureo.webapp"
    compileSdk = 34

    defaultConfig {
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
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

    buildTypes {
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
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
