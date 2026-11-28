plugins {
    id("ct.android.library")
    id("ct.hilt")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android { namespace = "com.raghu.croptriage.core.ml" }

dependencies {
    api(project(":core:model"))
    implementation(libs.litert)
    implementation(libs.litert.gpu)
    implementation(libs.litertlm.android)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
}
