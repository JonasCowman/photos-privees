plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Clé de signature fournie par GitHub Actions (secrets). Sans elle : clé de test, et chaque nouvelle
// version demande de désinstaller l'appli avant de l'installer.
val keystore: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "com.photoschantier"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.photoschantier"
        minSdk = 28
        targetSdk = 34
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.$versionCode"
    }

    signingConfigs {
        create("release") {
            if (keystore != null) {
                storeFile = file(keystore)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = "photoschantier"
                keyPassword = System.getenv("KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (keystore != null) "release" else "debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core:1.13.1") // FileProvider : donner les photos au partage
    implementation("com.google.android.material:material:1.12.0") // Material Design 3 : cartes, boutons, recherche, dialogues
    // Appareil photo intégré : photo enregistrée directement, sans étape « OK / Reprendre »
    val camerax = "1.3.4"
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
}
