import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension
import org.gradle.api.tasks.testing.logging.TestExceptionFormat

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.sonarqube)
}

// Un test JVM en échec écrit son message dans le journal, pas seulement le numéro de ligne.
subprojects {
    tasks.withType<Test>().configureEach {
        testLogging { exceptionFormat = TestExceptionFormat.FULL }
    }
}

// ── Couverture (-Pcoverage) : mesurée pour SonarQube seulement, les autres builds restent tels quels ─────────────
if (providers.gradleProperty("coverage").isPresent) {
    val jacoco = libs.versions.jacoco.get()
    subprojects {
        plugins.withId("com.android.application") {
            configure<ApplicationExtension> {
                testCoverage.jacocoVersion = jacoco
                buildTypes.getByName("debug").enableUnitTestCoverage = true
            }
        }
        plugins.withId("com.android.library") {
            configure<LibraryExtension> {
                testCoverage.jacocoVersion = jacoco
                buildTypes.getByName("debug").enableUnitTestCoverage = true
            }
        }
        plugins.withId("org.jetbrains.kotlin.jvm") {
            apply(plugin = "jacoco")
            configure<JacocoPluginExtension> { toolVersion = jacoco }
            tasks.named<JacocoReport>("jacocoTestReport") {
                dependsOn("test")
                reports.xml.required = true
            }
        }
        // Robolectric charge les classes sans emplacement : sans ce réglage, JaCoCo ne les compte pas.
        tasks.withType<Test>().configureEach {
            extensions.findByType<JacocoTaskExtension>()?.apply {
                isIncludeNoLocationClasses = true
                excludes = listOf("jdk.internal.*")
            }
        }
    }
}

// ── SonarQube : `.github/workflows/sonarqube.yml` ───────────────────────────────────────────────────────────────
sonar {
    properties {
        property("sonar.projectKey", "realstream")
        property("sonar.projectName", "RealStream")
        property("sonar.sourceEncoding", "UTF-8")
        // Écrans (et vues du lecteur) et injection de dépendances : vérifiés par les tests E2E, que JaCoCo ne mesure pas ici.
        property(
            "sonar.coverage.exclusions",
            "**/di/**,**/*Screen.kt,**/MainActivity.kt,**/RealStreamApp.kt," +
                "**/player/VideoView.kt,**/player/TrackPanel.kt,**/player/ExoPlayerFactory.kt"
        )
        // Traductions : le même texte dans 8 fichiers n'est pas du code dupliqué.
        property("sonar.cpd.exclusions", "**/res/values*/**")
    }
}

subprojects {
    sonar {
        properties {
            property(
                "sonar.coverage.jacoco.xmlReportPaths",
                "$projectDir/build/reports/coverage/test/debug/report.xml," +
                    "$projectDir/build/reports/jacoco/test/jacocoTestReport.xml"
            )
        }
    }
}
