plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// A stable signing key keeps every build upgradable over the last one. The key lives in the
// repository's Actions secrets (HILM_KEYSTORE_B64 plus its two passwords) and the workflow
// writes it to a file before the build; nothing secret is committed to the repository.
// With no secret set the build still runs and falls back to the runner's throwaway debug key.
val keystoreFile = System.getenv("HILM_KEYSTORE_PATH")?.let { file(it) }
val keystorePassword = System.getenv("HILM_KEYSTORE_PASSWORD")
val keystoreKeyAlias = System.getenv("HILM_KEY_ALIAS") ?: "hilm"
val keystoreKeyPassword = System.getenv("HILM_KEY_PASSWORD")
val hasSigningKey =
    keystoreFile != null && keystoreFile.exists() && !keystorePassword.isNullOrEmpty()

android {
    namespace = "com.hilm.adhan"
    compileSdk = 36

    signingConfigs {
        if (hasSigningKey) {
            create("hilm") {
                storeFile = keystoreFile
                storePassword = keystorePassword
                keyAlias = keystoreKeyAlias
                keyPassword = keystoreKeyPassword
            }
        }
    }

    defaultConfig {
        applicationId = "com.hilm.adhan"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            if (hasSigningKey) signingConfig = signingConfigs.getByName("hilm")
        }
        release {
            isMinifyEnabled = false
            if (hasSigningKey) signingConfig = signingConfigs.getByName("hilm")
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

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation(platform("androidx.compose:compose-bom:2025.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
