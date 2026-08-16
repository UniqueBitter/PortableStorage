pluginManagement {
    repositories {
        gradlePluginPortal()
        maven {
            name = "NeoForged"
            url = uri("https://maven.neoforged.net/releases")
        }
    }
}

plugins {
    // 注册 NeoForged / Mojang / NeoForm 的工件仓库。ModDevGradle 的版本只在这里写一次,
    // build.gradle.kts 里 apply `net.neoforged.moddev` 时不再带版本号。
    id("net.neoforged.moddev.repositories") version "2.0.144"
}

// 所有依赖仓库集中在这里。注意: 一旦 build.gradle.kts 里再写 repositories {},
// Gradle 会优先用项目级的那份、忽略这里的, NeoForge 工件就会解析不到。
dependencyResolutionManagement {
    repositories {
        mavenCentral()
        // PinIn(拼音模糊匹配引擎, NEI/NEC 同款)只在 JitPack 上发布
        maven {
            name = "JitPack"
            url = uri("https://jitpack.io")
            content { includeGroup("com.github.Towdium") }
        }
    }
}

rootProject.name = "PortableStorage"
