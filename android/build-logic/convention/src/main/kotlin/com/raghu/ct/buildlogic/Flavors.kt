package com.raghu.ct.buildlogic

import com.android.build.api.dsl.ApplicationExtension

/**
 * `dev` talks to a local backend, `prod` to the deployed one. Only :app has flavors; libraries get the
 * base URL at runtime through DI, so their variant count stays at two.
 */
internal fun ApplicationExtension.configureFlavors(devUrl: String, prodUrl: String) {
    flavorDimensions += "env"
    productFlavors {
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            buildConfigField("String", "API_URL", "\"$devUrl\"")
        }
        create("prod") {
            dimension = "env"
            buildConfigField("String", "API_URL", "\"$prodUrl\"")
        }
    }
}
