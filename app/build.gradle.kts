plugins {
    id("com.android.application")
}

android {
    namespace = "de.jahreskalender.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.jahreskalender.app"
        minSdk = 29          // Android 10 und neuer
        targetSdk = 35
        versionCode = 1      // bei jedem Update um 1 erhöhen
        versionName = "1.0"
    }

    signingConfigs {
        create("release") {
            // Werte kommen aus den GitHub-Secrets (siehe .github/workflows/apk.yml)
            storeFile = file("release.jks")
            storePassword = System.getenv("JK_KEYSTORE_PASSWORD")
            keyAlias = System.getenv("JK_KEY_ALIAS")
            keyPassword = System.getenv("JK_KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
