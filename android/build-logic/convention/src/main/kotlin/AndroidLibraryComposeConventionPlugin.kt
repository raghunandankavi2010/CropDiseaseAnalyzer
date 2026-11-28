import com.android.build.api.dsl.LibraryExtension
import com.raghu.ct.buildlogic.configureAndroidCompose
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure

class AndroidLibraryComposeConventionPlugin : Plugin<Project> {
    override fun apply(target: Project) = with(target) {
        pluginManager.apply("ct.android.library")
        extensions.configure<LibraryExtension> { configureAndroidCompose(this) }
    }
}
