plugins {
    id("ct.android.feature")
}

android { namespace = "com.raghu.croptriage.feature.history" }

dependencies {
    implementation(project(":core:data"))
}
