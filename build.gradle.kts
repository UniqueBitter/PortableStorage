plugins {
    id("java")
    id("xyz.wagyourtail.jvmdowngrader") version "1.3.5"
    id("fabric-loom") version "1.17.20"
}

val modId: String by project
val modVersion: String by project
val modGroup: String by project

group = modGroup
version = modVersion
// 产物名带上 loader —— 1.20.1-forge 那个分支产出同名 jar, 扔进同一个 mods 目录会认不出来
base.archivesName = "PortableStorage-1.16.5-fabric"

// 使用 Java 17 编译，发布包转换为 Java 8 字节码。
java.toolchain.languageVersion = JavaLanguageVersion.of(17)

repositories {
    mavenCentral()
    // PinIn(拼音模糊匹配引擎, NEI/JEI 中文搜索同款)只在 JitPack 上发布
    maven {
        name = "JitPack"
        url = uri("https://jitpack.io")
        content { includeGroup("com.github.Towdium") }
    }
}

loom {
    runs {
        // 刻意**不**用 run/client、run/server: 那是 1.20.1-forge 分支的开发世界, 而 run/ 是
        // 各分支共用的(不进 git)。同一个目录被两个 MC 版本轮流开, 世界会被高版本单向升级,
        // 切回去就打不开了 —— 踩过一次, 所以这里给 Fabric 一套自己的。
        named("client") { runDir = "run/fabric-client" }
        named("server") {
            runDir = "run/fabric-server"
            programArgs("--nogui")
        }
    }
}

// fabric.mod.json 里的占位符由 gradle.properties 填充, 版本号只有一处真相
val resourceProps = mapOf(
    "modId" to modId,
    "modVersion" to modVersion,
    "modName" to project.property("modName"),
    "modAuthors" to project.property("modAuthors"),
    "modLicense" to project.property("modLicense"),
    "minecraftVersion" to project.property("minecraftVersion"),
    "loaderVersion" to project.property("loaderVersion"),
)

tasks.named<ProcessResources>("processResources") {
    from(rootProject.file("LICENSE")) { into("META-INF") }
    from(rootProject.file("LICENSES")) { into("META-INF/LICENSES") }
    inputs.properties(resourceProps)
    // 必须显式指定 —— 否则 expand() 会用系统默认编码读写, 中文的描述会变成乱码
    filteringCharset = "UTF-8"
    filesMatching(listOf("fabric.mod.json", "pack.mcmeta")) {
        expand(resourceProps)
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${project.property("minecraftVersion")}")
    // 用官方 Mojang 映射而不是 Yarn: 全部业务代码是从 1.20.1-forge 分支移过来的, 一水儿的
    // Mojmap 名字(ItemStack / AbstractContainerMenu / GuiGraphics ...)。换 Yarn 就得逐行改名,
    // 白白制造两个分支之间的差异, 以后 1.20.1 那边改点什么再也搬不过来。
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:${project.property("loaderVersion")}")
    modImplementation("net.fabricmc.fabric-api:fabric-api:${project.property("fabricApiVersion")}")

    // 拼音模糊匹配引擎。include = 打进产物的嵌套 jar, 运行时由 Loader 加载, 玩家无需另装。
    //
    // 必须排除它传递依赖的 fastutil: Minecraft 自己就带一份(8.2.1), 而 PinIn 拖来的是旧版,
    // 一旦进了运行时类路径就会盖掉 MC 那份, 启动即 NoSuchMethodError(Int2ObjectMap.computeIfAbsent)。
    implementation("com.github.Towdium:PinIn:1.6.0") { exclude(group = "it.unimi.dsi") }
    include("com.github.Towdium:PinIn:1.6.0") { isTransitive = false }

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    // 单测里 PinIn 也要有 fastutil。故意钉成 Minecraft 1.16.5 自带的那一版 ——
    // 这样"PinIn 能不能在 MC 的 fastutil 上跑"就变成了一条会自动验证的断言。
    testImplementation("it.unimi.dsi:fastutil:8.2.1")
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 17
}

tasks.downgradeJar { destinationDirectory.set(layout.buildDirectory.dir("intermediates/java8")) }
tasks.shadeDowngradedApi { destinationDirectory.set(layout.buildDirectory.dir("intermediates/java8")) }

tasks.remapJar {
    inputFile.set(tasks.shadeDowngradedApi.flatMap { it.archiveFile })
}
