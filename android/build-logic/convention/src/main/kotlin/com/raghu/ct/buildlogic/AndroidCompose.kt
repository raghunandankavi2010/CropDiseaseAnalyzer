package com.raghu.ct.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.compose.compiler.gradle.ComposeCompilerGradlePluginExtension

/**
 * Compose for any module that declares a composable. One stability file for the whole app
 * (`config/compose_stability.conf`) so two modules can't disagree about the same type.
 * `./gradlew assembleDevDebug -PcomposeReports` writes per-module skippability reports.
 */
internal fun Project.configureAndroidCompose(android: CommonExtension) {
    pluginManager.apply("org.jetbrains.kotlin.plugin.compose")
    android.buildFeatures.compose = true

    dependencies {
        val bom = platform(libs.lib("androidx-compose-bom"))
        add("implementation", bom)
        add("androidTestImplementation", bom)
        add("implementation", libs.lib("androidx-compose-ui"))
        add("implementation", libs.lib("androidx-compose-ui-graphics"))
        add("implementation", libs.lib("androidx-compose-ui-tooling-preview"))
        add("implementation", libs.lib("androidx-compose-material3"))
        add("implementation", libs.lib("androidx-compose-material-icons-extended"))
        add("debugImplementation", libs.lib("androidx-compose-ui-tooling"))
        add("debugImplementation", libs.lib("androidx-compose-ui-test-manifest"))
        add("androidTestImplementation", libs.lib("androidx-compose-ui-test-junit4"))
    }

    extensions.configure<ComposeCompilerGradlePluginExtension> {
        stabilityConfigurationFiles.add(isolated.rootProject.projectDirectory.file("config/compose_stability.conf"))
        if (providers.gradleProperty("composeReports").isPresent) {
            val dir = layout.buildDirectory.dir("compose-reports")
            reportsDestination.set(dir)
            metricsDestination.set(dir)
        }
    }
}
