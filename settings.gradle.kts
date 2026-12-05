pluginManagement {
    repositories {
        maven {
            name = "Fabric"
            url = uri("https://maven.fabricmc.net/")
        }
        gradlePluginPortal()
    }
}

plugins {
    // 本机 JDK 是 8/21, 1.20.1 要 17 的工具链, 让 Gradle 按需自动下一个
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

rootProject.name = "PortableStorage"
