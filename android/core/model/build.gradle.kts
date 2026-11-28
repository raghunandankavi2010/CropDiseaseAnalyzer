plugins {
    id("ct.jvm.library")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Domain types and pure rules (triage, calibration, blur score, answer guard). No Android, so all of it is unit-tested on the JVM.
dependencies {
    api(libs.kotlinx.coroutines.core)
    api(libs.javax.inject)
    api(libs.kotlinx.serialization.json)
}
