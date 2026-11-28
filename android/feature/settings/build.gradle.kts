plugins {
    id("ct.android.feature")
}

android { namespace = "com.raghu.croptriage.feature.settings" }

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:database")) // TelemetryEntity rows for the benchmark table
}
