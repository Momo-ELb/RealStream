import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

// Signature release : keystore.properties (poste de dev) ou variables d'environnement (CI).
// Sans l'un ni l'autre, la release est signée avec la clé de debug pour que la CI puisse compiler
// (le fichier vide faisait planter la configuration : « Cannot convert '' to File »).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val releaseStoreFile: File? = (keystoreProps.getProperty("storeFile") ?: System.getenv("KEYSTORE_FILE"))
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }
    ?.takeIf { it.exists() }
val releaseStorePassword = keystoreProps.getProperty("storePassword") ?: System.getenv("KEYSTORE_PASSWORD")
val releaseKeyAlias = keystoreProps.getProperty("keyAlias") ?: System.getenv("KEY_ALIAS")
val releaseKeyPassword = keystoreProps.getProperty("keyPassword") ?: System.getenv("KEY_PASSWORD")
val hasReleaseKey = releaseStoreFile != null && !releaseStorePassword.isNullOrBlank() && !releaseKeyAlias.isNullOrBlank()

android {
    namespace = "be.streaming.realstream"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        applicationId = "be.streaming.realstream"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.3.0"
        testInstrumentationRunner = "be.streaming.realstream.HiltTestRunner"
        // Une version suivante, pour essayer une vraie mise à jour en CI (.github/scripts/self_update.py)
        if (providers.gradleProperty("nextVersion").isPresent) {
            versionCode = 1_000
            versionName = "99.0.0"
        }
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword ?: releaseStorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKey) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    // Pour le même essai, la release a le droit de parler en clair au serveur local de la CI, comme le build de debug
    if (providers.gradleProperty("releasesUrl").isPresent) sourceSets.getByName("release").res.directories += "src/debug/res"

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    // Google Play ne livrerait que les langues du téléviseur : une langue choisie dans les réglages de l'app manquerait.
    bundle {
        language {
            enableSplit = false
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:data"))
    implementation(project(":core:designsystem"))
    implementation(project(":feature:auth"))
    implementation(project(":feature:torrents"))
    implementation(project(":feature:player"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)

    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.android.compiler)

    // EncryptedSharedPreferences pour AppModule
    implementation(libs.security.crypto)

    // Conscrypt standalone : CA store embarqué à jour pour Android TV anciens firmwares
    implementation("org.conscrypt:conscrypt-android:2.10.0")

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(testFixtures(project(":core:domain")))
    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)

    // Écrans rendus sur la JVM (Robolectric) : télécommande, langues, accessibilité, manifeste fusionné
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // E2E (émulateur Android TV) : Hilt de test, Compose UI test, vrai serveur HTTP local qui joue Real-Debrid
    androidTestImplementation(project(":core:network"))
    androidTestImplementation(project(":core:metadata"))
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.android.compiler)
    androidTestImplementation(platform(libs.okhttp.bom))
    androidTestImplementation(libs.okhttp)
    androidTestImplementation(libs.okhttp.logging.interceptor)
    androidTestImplementation(libs.mockwebserver)
    androidTestImplementation(libs.media3.ui) // interroger le lecteur affiché à l'écran
    androidTestImplementation(libs.retrofit)
    androidTestImplementation(libs.retrofit.converter.gson)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
