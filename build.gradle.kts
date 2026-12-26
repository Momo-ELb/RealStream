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
            // Les écrans des modules sont testés depuis :app, et le rapport d'un module ne compte que ses propres tests :
            // sans celui-ci, leurs lignes passeraient pour jamais exécutées.
            apply(plugin = "jacoco")
            configure<JacocoPluginExtension> { toolVersion = jacoco }
            tasks.register<JacocoReport>("screensCoverageReport") {
                dependsOn("testDebugUnitTest")
                executionData(tasks.getByName("testDebugUnitTest"))
                rootProject.subprojects.filter { it.plugins.hasPlugin("com.android.library") }.forEach { module ->
                    classDirectories.from(module.tasks.named("bundleLibRuntimeToJarDebug"))
                    sourceDirectories.from(module.file("src/main/kotlin"))
                }
                reports.xml.required = true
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
        // Robolectric charge les classes sans emplacement : sans ce réglage, JaCoCo ne les compte pas. Il se fait une fois le
        // plugin appliqué, qui ajoute l'extension à chaque tâche de test.
        plugins.withId("jacoco") {
            tasks.withType<Test>().configureEach {
                extensions.configure<JacocoTaskExtension> {
                    isIncludeNoLocationClasses = true
                    includes = listOf("be.streaming.realstream.*")
                }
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
        // Démarrage et injection de dépendances : vérifiés par les tests E2E, que JaCoCo ne mesure pas ici.
        property("sonar.coverage.exclusions", "**/di/**,**/MainActivity.kt,**/RealStreamApp.kt")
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
                    "$projectDir/build/reports/jacoco/test/jacocoTestReport.xml," +
                    "$rootDir/app/build/reports/jacoco/screensCoverageReport/screensCoverageReport.xml"
            )
        }
    }
}
