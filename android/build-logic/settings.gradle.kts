// The build that builds the build: convention plugins applied by id (`ct.*`) from every module.
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    versionCatalogs {
        // Same catalog as the main build, so plugins pin the versions the modules compile against.
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "build-logic"
include(":convention")
