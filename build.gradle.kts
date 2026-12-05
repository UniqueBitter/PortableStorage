plugins {
    id("java")
    // 版本在 settings.gradle.kts 的 moddev.repositories 里定, 这里只应用
    id("net.neoforged.moddev")
}

val modId: String by project
val modVersion: String by project
val modGroup: String by project

group = modGroup
version = modVersion
base.archivesName = "PortableStorage"

java.toolchain.languageVersion = JavaLanguageVersion.of(21)

// 仓库全部声明在 settings.gradle.kts 的 dependencyResolutionManagement 里 —— 这里不要再写
// repositories {}, 否则会覆盖掉那份、导致 NeoForge / NeoForm 工件解析不到。

neoForge {
    version = project.property("neoForgeVersion") as String

    // neoforge.mods.toml 里的占位符由 gradle.properties 填充, 版本号只有一处真相
    val props = mapOf(
        "modId" to modId,
        "modVersion" to modVersion,
        "modName" to project.property("modName"),
        "modAuthors" to project.property("modAuthors"),
        "modLicense" to project.property("modLicense"),
        "modDescription" to project.property("modDescription"),
        "neoForgeVersionRange" to project.property("neoForgeVersionRange"),
        "minecraftVersionRange" to project.property("minecraftVersionRange"),
        "loaderVersionRange" to project.property("loaderVersionRange"),
    )

    runs {
        register("client") {
            client()
            gameDirectory = file("run/client")
            systemProperty("neoforge.enabledGameTestNamespaces", modId)
        }
        register("server") {
            server()
            gameDirectory = file("run/server")
            programArgument("--nogui")
        }
    }

    mods {
        register(modId) {
            sourceSet(sourceSets.main.get())
        }
    }

    // 生成 assets/data 时需要, 同时把占位符注入资源
    unitTest {
        enable()
        testedMod = mods.getByName(modId)
    }

    tasks.named<ProcessResources>("processResources") {
    from(rootProject.file("LICENSE")) { into("META-INF") }
    from(rootProject.file("LICENSES")) { into("META-INF/LICENSES") }
        inputs.properties(props)
        filesMatching(listOf("META-INF/neoforge.mods.toml", "pack.mcmeta")) {
            expand(props)
        }
    }
}

dependencies {
    // 拼音模糊匹配引擎。jarJar = 打进产物的 META-INF/jarjar, 运行时由 NeoForge 加载, 无需玩家另装。
    implementation("com.github.Towdium:PinIn:1.6.0")
    jarJar(implementation("com.github.Towdium:PinIn:[1.6.0,2.0)") {
        version { prefer("1.6.0") }
    })

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 21
}
