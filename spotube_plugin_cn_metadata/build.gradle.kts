import org.spotube.PluginAbility
import org.spotube.PluginCapability
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnPlugin
import org.jetbrains.kotlin.gradle.targets.js.yarn.YarnRootExtension

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlinx.serialization)
    alias(libs.plugins.zipline.gradle.plugin)
    alias(libs.plugins.spotubeGradle)
}

spotubePlugin {
    name = "CN Metadata"
    version = "0.2.0"
    apiVersion = "0.2.0"
    description = "Metadata provider plugin for Spotube backed by NetEase Cloud Music (music.163.com). Pairs with any audio plugin such as the Bilibili audio plugin."
    author = "zgy342"
    contact = "https://github.com/zgy342/spotube-plugin-cn-metadata/issues"
    repository = "https://github.com/zgy342/spotube-plugin-cn-metadata"
    bugs = "https://github.com/zgy342/spotube-plugin-cn-metadata/issues"
    capabilities = listOf(
        PluginCapability.NETWORK_REQUESTS,
        PluginCapability.PERSISTENT_STORAGE,
        PluginCapability.WEBVIEW,
    )
    abilities = listOf(PluginAbility.METADATA)
    cookieDomains = listOf("music.163.com", "*.music.163.com")
    license = "AGPL-3.0-or-later"
}

kotlin {
    js {
        browser()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.spotube.plugin.interfaces)
            implementation(libs.semver)
        }
        jsMain.dependencies {
            implementation(libs.zipline.core)
        }
    }
}

zipline {
    mainFunction.set("me.dsh.cnmetadata.main")
}

plugins.withType<YarnPlugin> {
    the<YarnRootExtension>().yarnLockAutoReplace = true
}
