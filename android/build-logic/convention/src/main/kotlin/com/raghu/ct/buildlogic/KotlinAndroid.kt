package com.raghu.ct.buildlogic

import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Settings shared by every Android module. SDK levels and the JVM target come from the catalog, so
 * there is one place to bump them. AGP 9 compiles Kotlin itself (no `org.jetbrains.kotlin.android`).
 */
internal fun Project.configureKotlinAndroid(android: CommonExtension) {
    android.compileSdk = libs.int("compileSdk")
    android.defaultConfig.minSdk = libs.int("minSdk")
    android.compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    android.compileOptions.targetCompatibility = JavaVersion.VERSION_17
    android.testOptions.unitTests.isReturnDefaultValues = true

    extensions.configure<KotlinAndroidProjectExtension> {
        jvmToolchain(libs.int("jvmTarget"))
        compilerOptions.freeCompilerArgs.add("-Xannotation-default-target=param-property")
    }

    dependencies {
        add("testImplementation", libs.lib("junit"))
        add("testImplementation", libs.lib("kotlinx-coroutines-test"))
        add("testImplementation", libs.lib("turbine"))
    }
}
