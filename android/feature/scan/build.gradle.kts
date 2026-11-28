plugins {
    id("ct.android.feature")
}

android { namespace = "com.raghu.croptriage.feature.scan" }

dependencies {
    implementation(project(":core:data"))
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.activity.compose)
}
