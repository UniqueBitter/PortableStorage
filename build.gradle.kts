plugins {
    id("java")
    // 版本在 settings.gradle.kts 的 moddev.repositories 里定, 这里只应用
    id("net.neoforged.moddev.legacyforge")
}

val modId: String by project
val modVersion: String by project
val modGroup: String by project

group = modGroup
version = modVersion
base.archivesName = "PortableStorage"

// 1.20.1 / Forge 47 跑在 Java 17 上, 产物也必须是 17 字节码
java.toolchain.languageVersion = JavaLanguageVersion.of(17)

// legacyforge 插件自己会往"项目级"注册 NeoForged / MinecraftForge 两个仓库, 而 Gradle 一旦发现
// 项目级仓库就会忽略 settings 里的那份。所以额外仓库也必须写在这里, 跟插件的那些并存。
repositories {
    mavenCentral()
    // JEI 的 API(只编译期用, 不打进产物)
    maven {
        name = "BlameJared"
        url = uri("https://maven.blamejared.com/")
        content { includeGroup("mezz.jei") }
    }
    // PinIn(拼音模糊匹配引擎, NEI/JEI 中文搜索同款)只在 JitPack 上发布
    maven {
        name = "JitPack"
        url = uri("https://jitpack.io")
        content { includeGroup("com.github.Towdium") }
    }
}

legacyForge {
    version = "${project.property("minecraftVersion")}-${project.property("forgeVersion")}"

    runs {
        register("client") {
            client()
            gameDirectory = file("run/client")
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
}

// mods.toml / pack.mcmeta 里的占位符由 gradle.properties 填充, 版本号只有一处真相
val resourceProps = mapOf(
    "modId" to modId,
    "modVersion" to modVersion,
    "modName" to project.property("modName"),
    "modAuthors" to project.property("modAuthors"),
    "modLicense" to project.property("modLicense"),
    "forgeVersionRange" to project.property("forgeVersionRange"),
    "minecraftVersionRange" to project.property("minecraftVersionRange"),
    "loaderVersionRange" to project.property("loaderVersionRange"),
)

// Forge 1.20.1 只认 jar 清单里的 MixinConfigs 属性来发现 mixin 配置。
// mods.toml 里的 [[mixins]] 是 NeoForge / 1.20.4+ 才支持的写法, 47.x 会静默忽略 ——
// 踩过这个坑: 配置从头到尾没被加载, 日志里连一行都不会有, 只表现为 mixin 不生效。
tasks.named<Jar>("jar") {
    manifest {
        attributes("MixinConfigs" to "portablestorage.mixins.json")
    }
}

tasks.named<ProcessResources>("processResources") {
    from(rootProject.file("LICENSE")) { into("META-INF") }
    from(rootProject.file("LICENSES")) { into("META-INF/LICENSES") }
    inputs.properties(resourceProps)
    // 必须显式指定 —— 否则 expand() 会用系统默认编码读写, 中文的 modDescription 会变成乱码
    filteringCharset = "UTF-8"
    filesMatching(listOf("META-INF/mods.toml", "pack.mcmeta")) {
        expand(resourceProps)
    }
}

dependencies {
    // 拼音模糊匹配引擎。jarJar = 打进产物, 运行时由 Forge 加载, 玩家无需另装。
    //
    // 必须排除它传递依赖的 fastutil: Minecraft 自己就带一份(8.5.12), 而 PinIn 拖来的是旧版,
    // 一旦进了运行时类路径就会盖掉 MC 那份, 启动即 NoSuchMethodError(Int2ObjectMap.computeIfAbsent)。
    // 排掉之后 PinIn 直接用 MC 的 fastutil, 开发环境与正式产物的行为也一致了。
    implementation("com.github.Towdium:PinIn:1.6.0") { exclude(group = "it.unimi.dsi") }
    jarJar(implementation("com.github.Towdium:PinIn:[1.6.0,2.0)") {
        version { prefer("1.6.0") }
        exclude(group = "it.unimi.dsi")
    })

    // JEI: 只为了编译那个配方转移处理器。compileOnly = 不打进产物、不产生运行时依赖,
    // 没装 JEI 时那个类根本不会被加载(JEI 自己扫 @JeiPlugin 才加载它)。
    compileOnly("mezz.jei:jei-1.20.1-common-api:15.20.0.112")
    compileOnly("mezz.jei:jei-1.20.1-forge-api:15.20.0.112")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // 单测里 PinIn 也要有 fastutil。故意钉成 Minecraft 1.20.1 自带的那一版 ——
    // 这样"PinIn 能不能在 MC 的 fastutil 上跑"就变成了一条会自动验证的断言。
    testImplementation("it.unimi.dsi:fastutil:8.5.12")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 17
}
