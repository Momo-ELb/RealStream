plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "be.streaming.realstream.core.network"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        minSdk = 24
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // Adresse des mises à jour (ADR-009)
        debug {
            // Aucune : Android refuserait d'installer une release par-dessus, sa signature n'est pas la même
            buildConfigField("String", "RELEASES_URL", "\"\"")
        }
        release {
            // La CI en donne une autre pour essayer une vraie mise à jour : voir .github/scripts/self_update.py
            val releasesUrl = providers.gradleProperty("releasesUrl").getOrElse("https://github.com/Momo-ELb/RealStream/releases/")
            buildConfigField("String", "RELEASES_URL", "\"$releasesUrl\"")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    implementation(project(":core:domain"))

    api(libs.retrofit)
    api(libs.retrofit.converter.gson)
    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging.interceptor)

    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)

    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    testImplementation(libs.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
}
