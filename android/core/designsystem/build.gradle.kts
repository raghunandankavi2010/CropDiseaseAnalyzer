plugins {
    id("ct.android.library.compose")
}

android { namespace = "com.raghu.croptriage.core.designsystem" }

dependencies {
    api(libs.androidx.compose.material3)
    api(libs.androidx.compose.material.icons.extended)
    api(project(":core:model"))
    implementation(libs.kotlinx.coroutines.android)
}
