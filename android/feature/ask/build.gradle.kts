plugins {
    id("ct.android.feature")
}

android { namespace = "com.raghu.croptriage.feature.ask" }

dependencies {
    implementation(project(":core:data"))
}
