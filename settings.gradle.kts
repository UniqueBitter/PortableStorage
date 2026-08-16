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
    // ModDevGradle 的 legacyforge 变体: 用现代工具链构建 1.20.1 的 MinecraftForge mod。
    // 版本只在这里写一次, build.gradle.kts 里 apply 时不带版本号。
    id("net.neoforged.moddev.repositories") version "2.0.144"
    // 本机没装 JDK 17, 让 Gradle 按需自动下一个(1.20.1 Forge 要 Java 17)。
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

// 注意: 依赖仓库都声明在 build.gradle.kts 的 repositories {} 里, 不在这里。
// legacyforge 插件会往项目级注册仓库, 而项目级一旦有仓库, Gradle 就会忽略 settings 这一层。

rootProject.name = "PortableStorage"
