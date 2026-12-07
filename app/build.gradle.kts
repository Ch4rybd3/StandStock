plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "fr.standstock"
    compileSdk = 36

    defaultConfig {
        // ⚠️ La clé affiliée SumUp est liée à cet identifiant : créez-la avec "fr.standstock"
        applicationId = "fr.standstock"
        minSdk = 26
        targetSdk = 36
        // En CI, chaque build a un numéro croissant : l'APK s'installe par-dessus l'ancien
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.0.$build"
    }

    // Signature : clé fournie par variables d'environnement (secrets GitHub), sinon clé de debug.
    // ⚠️ Toujours signer avec la MÊME clé, sinon Android refuse la mise à jour (et il faudrait désinstaller = perte des données).
    val keystorePath = System.getenv("STANDSTOCK_KEYSTORE")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("STANDSTOCK_STORE_PASSWORD")
                keyAlias = System.getenv("STANDSTOCK_KEY_ALIAS")
                keyPassword = System.getenv("STANDSTOCK_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // Pas de R8 pour l'instant : évite les surprises avec le SDK SumUp (APK un peu plus gros)
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true // requis par le SDK SumUp
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.sumup.merchant.sdk)

    // QR codes : génération (core) et scan caméra (embedded), 100 % hors ligne
    implementation(libs.zxing.core)
    implementation(libs.zxing.android.embedded) { isTransitive = false }
    coreLibraryDesugaring(libs.desugar.jdk.libs)
}
