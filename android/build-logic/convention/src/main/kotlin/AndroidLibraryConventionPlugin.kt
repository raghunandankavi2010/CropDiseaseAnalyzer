import com.android.build.api.dsl.LibraryExtension
import com.raghu.ct.buildlogic.configureKotlinAndroid
import com.raghu.ct.buildlogic.lib
import com.raghu.ct.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies

/** Baseline for every Android library. No flavors here: :app owns them (see Flavors.kt). */
class AndroidLibraryConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.library")

        extensions.configure<LibraryExtension> {
            configureKotlinAndroid(this)
            defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
            // Keep rules travel with the module, so :app's R8 config needn't know each library.
            defaultConfig.consumerProguardFiles("consumer-rules.pro")
        }

        dependencies {
            add("implementation", libs.lib("androidx-core-ktx"))
            add("androidTestImplementation", libs.lib("androidx-junit"))
            add("androidTestImplementation", libs.lib("androidx-test-runner"))
        }
    }
}
