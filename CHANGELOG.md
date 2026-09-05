# 更新日志

本文件从此版本开始记录。版本号 `1.0.N` 的 N 是构建计数(每次构建 +1),下面按日期归档改动。

格式:**新增** = 新功能 ・ **优化** = 改进/性能 ・ **修复** = Bug ・ **构建** = 工程/打包 ・ **移除** = 删掉的东西。

---

## 2026-09-05 — 2.0.0(移植到 1.20.2 Fabric)

新开分支 `1.20.2-fabric`,把仓库本体移植到 **Minecraft 1.20.2 / Fabric**。
起点是 `1.20.1-forge` 的 `df21ffc`。

### 移除
这一支**只做随身仓库本身**,下面这些一概不移植,也不打算加:

- 全部便捷指令:`/fly` `/flyspeed` `/god` `/aura` `/minespeed` `/repair` `/setcount`,
  以及对应的 `GodHandler` / `AuraHandler` / `MineSpeedHandler` 和两端同步用的 `ClientFlags`、`PlayerFlagsMsg`。
- **`/vacuum`(一键收取附近容器)** 及其别名 `/sweep`、默认不绑定的那个快捷键、`ContainerVacuum`。
- 合成终端(`/psgrid`)与 JEI 一键填料 —— 界面只有普通终端这一种形态,
  `PortableStorageMenu` 回到"只管 36 格背包"。
- CustomNPCs 集成(连带唯一那个 mixin)、Lootr 集成 —— 前者是 DeceasedCraft 专属,
  后者只为 `/vacuum` 存在。
- `/glow` 掉落物浮空名牌。

剩下的仍是全套:拼音搜索、标签分类、排序、锁定格、自动补货、磁铁、中键取方块、
一键收纳(F)、无限容量。

### 构建
- 换成 **Fabric Loom 1.17**,Gradle 升到 **9.7.1**(Loom 1.17 要求 ≥9.5)。
- 映射用**官方 Mojang 映射**而不是 Yarn:代码整体是从 Forge 分支搬过来的,一水儿 Mojmap 名字。
- Gradle wrapper 改走**腾讯镜像**。`services.gradle.org` 会 307 跳到 GitHub Releases,
  而 GitHub 下载在国内常常 SSL 握手就断,wrapper 根本拉不下发行版。
- PinIn 改用 Loom 的 `include` 内嵌(原来是 Forge 的 jarJar),照旧排除 fastutil。
- 配置从两份 `ForgeConfigSpec` toml 换成一个手写的 `config/portablestorage.json`。
- 开发用的 run 目录改成 `run/fabric-client` / `run/fabric-server`,不跟 Forge 分支抢同一个世界
  —— 共用会被高版本单向升级,切回去就打不开了。

### 移植中改掉的地方
- **网络层**:Forge 的 `SimpleChannel` + 消息 id 换成 Fabric 一消息一频道。消息类只留
  `encode`/`decode`(两端通用),收包后干什么写在 `PsNetwork`(服务端)和 `PsClientNetwork`(客户端)。
  两者刻意分家 —— 后者要碰 `ClientPlayNetworking`,专用服务端上那些类不存在。
- **tick**:Fabric 没有"每玩家 tick"事件,磁铁和自动补货改成在 `END_SERVER_TICK` 里自己遍历在线玩家。
- **玩家下线清理**:补货的背包快照、界面的搜索词/翻页位置这两份按 UUID 的运行时状态,
  下线时一并丢掉。Forge 那边一直没清,公服上会是纯增长。
- 1.20.2 的 API 差异:`SavedData.Factory`、`renderBackground` 多了鼠标位置、
  `mouseScrolled` 分横竖两个量、`EditBox#tick` 没了。
- 几处原来吃 Forge 扩展的调用换回原版:`Slot#getSlotIndex` → `getContainerSlot`、
  `KeyMapping#isActiveAndMatches` → `matches`、`BlockState#getCloneItemStack(HitResult,…)` →
  `Block#getCloneItemStack`(少了双台阶点上/下半的区分,不值得为它自造一套)。

---

## 2026-08-18

### 新增
- **合成终端**(`/psgrid`,别名 `/pscraft`):界面多一个 **3×3 + 结果格**,摆在面板右侧,
  仓库那 6 行一行不少。模式随存档记住,**下次打开界面生效**。
  - **合成后自动补料**:做完一次,空掉的格子自动从仓库再抓一份 —— 按住 Shift 点结果格能一直做下去。
  - **JEI 一键填料**:在 JEI 点配方的 `+` 就从仓库把料摆好;`Shift+点` 尽量多填几份(最多 64)。
    仓库没有的料从背包里抠。JEI 是 `compileOnly`,不打进产物,没装也不影响。
  - 关界面时 3×3 里剩的料**收回仓库**,不像原版工作台那样掉一地。

### 构建
- 加了 BlameJared maven + `compileOnly` 的 JEI API(`jei-1.20.1-{common,forge}-api:15.20.0.112`)。
  只为编译那个配方转移处理器,产物里不含任何 JEI 类。

---

## 2026-08-16 — 2.0.0(移植到 1.20.1 Forge)

本分支 `1.20.1-forge` 把整个 mod 从 1.7.10 重写到 **Minecraft 1.20.1 / MinecraftForge 47.4.0**。
1.7.10 版本冻结在 `main` 分支。

### 移除
- **删掉全部注册物品**:「仓库终端」和「栏位拓展器」都不再存在。仓库只能靠快捷键(默认 `B`)打开。
  现在全 mod 唯一的注册项是一个 `MenuType`。
- **删掉整套容量系统**:容量、扩容券、`/storage cap`、`maxCapacity`/`defaultCapacity`/`unlimitedStorage` 配置项
  统统移除。仓库**永远无上限**,代码里不再有任何「放不下」的分支。
- **删掉整合包定制内容**:`/storage lock`(剧情用的开仓库权限锁)、木质皮肤的整合包绑定说明。
  这就是个通用的物品存储 mod,不为任何整合包定制。
- **删掉 CNPC 任务集成与击杀任务补丁**:本次只保留交易相关的集成(见下)。

### 新增
- **CustomNPCs 交易集成**(1.20.1 独有):商人交易把随身仓库里的货币也算上——背包优先扣、不够的从仓库补,
  绝不重复扣;交易界面悬停某组交易时,左上角显示所需货币「背包 + 仓库共有多少」。
  编译期**零依赖** CNPC,全走反射 + `@Pseudo` mixin,没装 CNPC 时静默不启用。
- **`/glow` 改为客户端指令**:浮空名牌是纯客户端效果,现在联机也能用,且不要求服务端装本 mod。
- **单元测试**:拼音匹配与磁铁分流算术。其中拼音测试钉死在 Minecraft 自带的 fastutil 8.5.12 上,
  用来守住「PinIn 必须排除自带 fastutil」这条构建决定。

### 优化
- **持久化改用 SavedData**:从 shade 进 jar 的 SQLite 换成原生 `SavedData`
  (`<存档>/data/portablestorage.dat`),不再需要原生库和 JDBC 驱动。
- **个人偏好随存档走**:锁定格、收纳模式、当前标签、排序、磁铁档位、无敌状态全部存进 SavedData,
  **死亡、换维度、重连都不会丢**(以前放在玩家实体的 persistent NBT 上)。
- **单种物品数量用 long 存**:不再受原版 `ItemStack` 数量只有一个字节的限制。

### 新增(指令)
- **`/vacuum [范围] [容器类型]`**(别名 `/sweep`):把附近容器里的物品一股脑收进仓库。覆盖模组容器、
  箱子矿车/运输船,以及 **Lootr 的战利品箱**(它每个玩家一份、亲手打开才生成,得单独处理)。
  另有一个**默认不绑定**的快捷键。
- **`/minespeed [倍数]`**(别名 `/instabreak`、`/insta`):挖掘倍速,空手也能挖出掉落物。
- **`/aura [半径]`**:杀怪光环,敌对生物(含 CustomNPCs 的敌对 NPC)一进范围就死。
- **中键取方块**:背包里没有就直接从随身仓库掏一组到快捷栏。
- 所有指令权限降到**等级 0** —— 不需要 OP、也不需要存档开作弊。

### 构建
- 构建系统换成 **ModDevGradle 的 `legacyforge` 变体**,跑在 Gradle 9 + JDK 21 上,编译目标 Java 17;
  JDK 17 由 foojay 工具链插件自动下载。
- mixin 配置声明在 **jar 清单的 `MixinConfigs` 属性**里。`mods.toml` 的 `[[mixins]]` 是 NeoForge /
  1.20.4+ 的写法,Forge 47.x 静默忽略 —— CNPC 集成一开始就是栽在这上面。
- PinIn 通过 **JarJar 内嵌**进产物,玩家无需另装;并排除其传递依赖的旧版 fastutil
  (否则会盖掉 Minecraft 自带的 8.5.12,启动即 `NoSuchMethodError`)。
- 去掉了「构建后自动装进某个整合包 mods 目录」的任务。

---

## 2026-07-05

### 新增
- **默认起始容量指令化**:新玩家的仓库起始容量改由指令 `/storage cap default <数量>` 设置(不带参数则查询当前值),存进**本存档的仓库数据库**(随存档走),不再用配置文件。

### 优化
- **收纳模式记忆**:收纳按钮的模式(「全部收纳」/「匹配已有物品」)存进玩家存档,**随存档记住**,不再每次重开界面/重启游戏都被重置回默认。
- **F 键跟随收纳模式**:按 `F` 一键收纳时,按当前收纳模式走——「匹配已有物品」就只补充仓库已有种类,「全部收纳」才全收(以前 `F` 固定全收)。
- **物品高亮简化**:去掉描边/着色器,只保留物品上方的**浮空名字 + 数量标签**;默认开启,`/glow` 开关、`/glow <半径>` 调生效范围。

### 修复
- **NPC 击杀任务认间接击杀**:附魔(如「更多附魔」MOD 的附魔)、召唤物、低概率补刀等**非玩家直接伤害**造成的击杀,只要击杀记录里玩家参与过就算任务完成(以前这类击杀完不成 NPC 击杀任务)。

---

## 2026-07-04

### 新增
- **F 键一键全部收纳**:不用开界面,任何地方按 `F` 把背包物品全部收纳(锁定格不收、已归类各回原标签、新种类进未分类)。可在按键设置改键。
- **标签换序**:中键点自定义标签 → 输入数字设置新序号。
- **Shift+左键批量取出**:在仓库里按住 Shift+左键划过,连续取出到背包(取出的格先空着,松手后按当前排序重排)。
- **CustomNPCs 软依赖**:接入 CNPC API(`compileOnly` 瘦身 jar),用 `CnpcCompat.LOADED` 保护,没装 CNPC 的地图也能正常加载。
- **NPC 任务/交易认随身仓库**:装了 CustomNPCs 时,NPC 的物品任务与商人交易会把**随身仓库里的物品/货币也算上**——背包优先扣、不够的从仓库补(不重复扣)。需整合包同时装 CustomNPCs 与 UniMixins;通过 **late-mixin** 钩入 CNPC(`compareItems`/`consumeItem`/`isCompleted`/`handleComplete`),没装 CNPC 自动不生效。
- **`/god` 饱食度**:无敌模式(`/god`)开启时,每 tick 自动补满饥饿条与饱和度。

### 优化
- **全部收纳不再"穿透"分类**:批量存入时,已归到某标签的物品**保留原标签**,只有新/未分类的才进未分类(不再一股脑塞进当前正看的标签)。
- **「匹配已有物品」模式**(原「泰拉模式」重命名):只补充仓库已有种类的物品;实现改为**一次查库 + 批量写入**,大背包更跟手。
- **UI 主题(main 分支)**:仓库背景换成整合包的 generic_54 木质箱子皮肤,按钮/标签/滚动条改木色,文字纯白。
- 容量行文案:无限模式显示「还可存 无限」,容量制显示「还可存 X 种」。
- **默认改为 RPG 容量制**:`storage.unlimitedStorage` 默认由 `true` 改为 `false`(逐步解锁的容量门槛);想当通用大背包在配置里设 `true`。老存档不锁死(首次按现有种类数起步)。

### 修复
- **标签页内排序失效**:自定义标签之前被强制按插入顺序排、忽略排序设置;现在所有视图都听你选的排序(想要插入顺序就选「时间」)。
- **分类被穿透**:见上「全部收纳」优化(重启后一键收纳把币等已归类物品冲成当前标签的问题)。
- 容量显示「还可存 0 种」:无限模式哨兵值未特判导致,现修正为「无限」。
- 标签文字发灰:`GuiContainer` 渲染物品后残留 `GL_LIGHTING` 把白字压暗,画标签前先关闭光照。
- 物品 tooltip 被右侧标签列遮住:移到最上层绘制。
- **`/storage` 指令 Tab 补全**:之前只补第一个词、后续参数(子命令 / 玩家名 / on|off)不补;现按参数位置补全。

### 构建
- **版本号自增**:改用 `version.txt` 计数,产物固定为 `1.0.N` 且每次构建 +1(不再是 git 哈希串)。
- **自动装包**:`build`/`assemble` 完成后自动删除整合包 `mods/` 里旧的 PortableStorage jar 并装入新构建(游戏开着锁住时安全跳过)。
- **general-backpack 分支**:同步 main 的全部功能,保留原灰色 UI(不带木质背景/按钮配色)。

---

<!-- 新条目加在这里, 最新的放最上面:
## YYYY-MM-DD
### 新增 / 优化 / 修复 / 构建
- …
-->
