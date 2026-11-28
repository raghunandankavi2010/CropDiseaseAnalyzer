import com.android.build.api.dsl.ApplicationExtension
import com.raghu.ct.buildlogic.configureFlavors
import com.raghu.ct.buildlogic.configureKotlinAndroid
import com.raghu.ct.buildlogic.int
import com.raghu.ct.buildlogic.libs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

/** The app module: SDK levels, R8 for release, dev/prod flavors with the backend URL in BuildConfig. */
class AndroidApplicationConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("com.android.application")

        extensions.configure<ApplicationExtension> {
            configureKotlinAndroid(this)
            defaultConfig.targetSdk = libs.int("targetSdk")
            buildFeatures.buildConfig = true
            buildTypes.getByName("release") {
                isMinifyEnabled = true
                isShrinkResources = true
            }
            // 10.0.2.2 is the host machine from the emulator; on a real phone pass -PapiUrlDev=http://<pc-lan-ip>:8000/
            configureFlavors(
                devUrl = providers.gradleProperty("apiUrlDev").getOrElse("http://10.0.2.2:8000/"),
                prodUrl = providers.gradleProperty("apiUrlProd").getOrElse("https://croptriage.example.com/"),
            )
        }
    }
}
