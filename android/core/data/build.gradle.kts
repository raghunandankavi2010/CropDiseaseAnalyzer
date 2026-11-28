plugins {
    id("ct.android.library")
    id("ct.hilt")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android { namespace = "com.raghu.croptriage.core.data" }

dependencies {
    api(project(":core:model"))
    api(project(":core:ml"))
    implementation(project(":core:database"))
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.ktor.client.mock)
}
