import com.raghu.ct.buildlogic.lib
import com.raghu.ct.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.dependencies

/** Hilt through KSP (not kapt). Android modules get the Gradle plugin; JVM modules only hilt-core. */
class HiltConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        // LiteRT-LM (on-device Gemma) is compiled with Kotlin 2.4 metadata, which the kotlin-metadata-jvm
        // that Hilt 2.59 brings (2.3.0) refuses to read. Use a reader that understands it.
        configurations.configureEach {
            resolutionStrategy.eachDependency {
                if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") useVersion("2.4.0")
            }
        }
        pluginManager.apply("com.google.devtools.ksp")
        dependencies { add("ksp", libs.lib("hilt-compiler")) }

        pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
            dependencies { add("implementation", libs.lib("hilt-core")) }
        }
        pluginManager.withPlugin("com.android.base") {
            pluginManager.apply("com.google.dagger.hilt.android")
            dependencies { add("implementation", libs.lib("hilt-android")) }
        }
    }
}
