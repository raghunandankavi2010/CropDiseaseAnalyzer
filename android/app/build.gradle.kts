plugins {
    id("ct.android.application.compose")
    id("ct.hilt")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "com.raghu.croptriage"

    defaultConfig {
        applicationId = "com.raghu.croptriage"
        versionCode = 1
        versionName = "1.0.0"
        // LiteRT-LM ships 64-bit libraries only; 32-bit phones can't run the assistant and are rare now.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    // The .tflite and .litertlm files are already compressed; storing them uncompressed lets LiteRT map them directly.
    androidResources { noCompress += listOf("tflite") }
    packaging { jniLibs { useLegacyPackaging = false } }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:data"))
    implementation(project(":feature:scan"))
    implementation(project(":feature:history"))
    implementation(project(":feature:ask"))
    implementation(project(":feature:settings"))

    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.hilt.lifecycle.viewmodel.compose)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    implementation(libs.kotlinx.serialization.json)
}
