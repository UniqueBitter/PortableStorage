# CLAUDE.md

给在这个仓库里干活的 Claude Code 看的。

## 这是什么

**随身仓库 (PortableStorage)** —— 一个纯粹的随身物品存储 mod。按 `B` 随时随地打开一个可搜索、可分类、
**容量无上限**的仓库。

它**不是**为某个整合包定制的。两条硬规矩:

1. **不注册任何物品或方块。** 没有"终端"道具, 没有扩容券。仓库只能靠快捷键打开。
   全 mod 唯一的注册项是一个 `MenuType`(见 `PortableStorage.STORAGE_MENU`)。
2. **容量没有上限。** 能存多少种物品完全不受限制。代码里不应该出现任何"放不下 / 仓库满了"的分支 ——
   如果你在写这种判断, 说明理解错了。

## 分支

| 分支 | 目标 | 状态 |
|---|---|---|
| `main` | 1.7.10 Forge (RetroFuturaGradle / GTNH) | 原始版本, 冻结不动 |
| `1.20.1-forge` | **1.20.1 MinecraftForge 47.4.0** | 当前主力。整合包: DeceasedCraft |
| `1.21.1-neoforge` | 1.21.1 NeoForge 21.1.242 | 半成品, 只有构建 + 数据层。整合包: 最后的冬天 |

`main` 上的 1.7.10 实现是这两个移植版的参考底本(SQLite 持久化、CustomNPCs 集成、界面布局都在那边)。
要查"当初为什么这么写", 去 `git show main:<路径>`。

## 构建

本机 `JAVA_HOME` 指向 JDK 8, 而 Gradle 9 需要 17+, 所以**每条 gradle 命令都要先改 JAVA_HOME**:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
.\gradlew.bat build        # 产物: build/libs/PortableStorage-<版本>.jar
.\gradlew.bat test         # 单测(PinIn 拼音匹配 / 磁铁分流算术)
.\gradlew.bat runServer    # 专用服务端, 验证加载(run/server/eula.txt 已备好)
.\gradlew.bat runClient    # 客户端
```

构建用 **ModDevGradle 的 `legacyforge` 变体**(不是 ForgeGradle), 所以能跑在 Gradle 9 + JDK 21 上,
编译目标仍是 Java 17。工具链 JDK 17 由 foojay 插件自动下载。

## 目录导航

```
ltd/mc233/
  PortableStorage      @Mod 入口, MenuType 注册, 事件总线接线
  PsConfig             ForgeConfigSpec (COMMON: 磁铁半径/自动补货; CLIENT: 搜索聚焦/浮空名牌)
  data/                ★ 数据层
    StackKey           物品种类的身份 = (Item, NBT)。HashMap 的键
    StorageEntry       一行 = 样板栈(数量恒 1) + long 总数 + 标签 + 搜索索引
    PlayerStorage      一个玩家的整座仓库: 物品 + 标签 + 全部个人偏好
    StorageSavedData   全服数据, 挂在主世界的 DimensionDataStorage 上
  core/
    StorageService     ★ 服务端所有仓库操作的唯一入口
    ItemIndexer        算搜索索引(名字 + 完整 tooltip, 小写去色码)
    PinInUtil          拼音模糊匹配封装
    MagnetRouter       磁铁分流的纯算术(可单测)
  menu/                PortableStorageMenu —— 界面里那 36 格背包, 合成模式下再加 3×3 + 结果格
  net/                 SimpleChannel + 各消息 record
  server/
    PsCommands         全部指令(权限等级都是 0, 由 LEVEL 一个常量控制)
    ContainerVacuum    /vacuum —— 把附近容器扫进仓库
    MagnetHandler      磁铁
    RestockHandler     锁定格自动补货
    MineSpeedHandler   /minespeed 挖掘倍速
    AuraHandler        /aura 杀怪光环
    GodHandler         /god
  client/              界面、按钮、浮空名牌、CNPC 交易 tooltip
  compat/              CustomNPCs 与 Lootr 集成(全反射) + PsJeiPlugin(JEI 配方转移, compileOnly)
  mixin/               MixinNoppesUtilPlayer —— 唯一的 mixin
```

## 必须知道的几件事

### 仓库格不是真正的 Slot
界面上半部分那 9×6 是**画出来的**, 不是 `Slot`。服务端按分页把 `PageResultMsg` 发过来, 客户端照着画;
点击走 `StorageActionMsg`。这是"无限种类"能成立的原因 —— `AbstractContainerMenu` 装不下上万个槽位。
下半部分 36 格才是真背包。

### 界面整体是自绘的, 不贴图
面板、槽位、滚动条全部用 `GuiGraphics#fill` 按原版灰阶画出来(参考 AE 终端的做法), 没有背景贴图。
好处是宽度随便定、滚动条能放进面板里, 不受某张 176px 定宽箱子贴图的摆布。
`drawPanel` / `drawSlot` 就是那套原版风格的画法; `drawSlot` 的入参是**物品那 16×16 的左上角**
(和 `Slot.x/y` 含义一致), 边框往外扩 1px, 所以直接拿 `Slot.x/y` 调用就能对齐。

### 合成终端是同一个 MenuType 的第二种形态
`/psgrid` 切的是 `PlayerStorage.craftMode`, 开界面时通过 `IForgeMenuType` 的附加数据(一个 boolean)
传给客户端, **不注册第二个 MenuType** —— 那条"唯一注册项"的规矩不破。

两端槽位数必须一致, 所以模式**只能在下次开界面时生效**, 界面开着期间改不了。

合成格的 `slotIndex` 是 0..8, 和快捷栏撞号。凡是按 `slotIndex` 做事的地方(锁定掩码、锁标记绘制)
都得先用 `s.container == 玩家背包` 挡一道, 否则锁快捷栏第 3 格会连带把合成区第 3 格也点亮。

结果格 Shift 连做**刻意只往背包里塞, 塞不下就停**。补料来自无上限的仓库, 一旦允许溢出回仓库,
这个循环就只剩"料耗尽"一个出口, 几万次合成会把服务端卡死。以背包为闸, 一次最多做满 36 格。

### 数量用 long, 样板栈数量恒为 1
`StorageEntry.proto` 只表示"是什么物品", 真正的数量在 `count`(long)里。原版 `ItemStack` 的数量在
NBT 里是一个字节, 存不下大数。任何时候都别把总数塞回 ItemStack。

### 个人偏好全在 SavedData 里
锁定格、收纳模式、当前标签、排序、磁铁档位、`/god` 状态 —— 统统在 `PlayerStorage`, 不用玩家实体的
persistent NBT。好处是死亡、换维度、重连都不会丢。改完记得 `StorageSavedData.setDirty()`。

### 网络上发物品栈要用 `Bufs.writeProto`
**不要用** `FriendlyByteBuf#writeItem`: 它只对可损耗 / 主动覆盖 NBT 的物品发送 NBT, 于是"被改过名的石头"
到客户端就丢了自定义名, 界面显示会和仓库里实际存的对不上。`Bufs` 把 NBT 原样发过去。

### `/setcount` 上限是 127
1.20.1 的物品栈在网络上把数量写成一个**字节**, 再大客户端就显示错了。这不是随便定的数字。

## 踩过的坑(改构建脚本前先看这段)

- **`gradle.properties` 里不能写中文。** Gradle 按 ISO-8859-1 读它, 中文在进模板前就已经是乱码了。
  mod 描述直接写在 `mods.toml` 里。
- **仓库(repositories)必须写在 `build.gradle.kts` 里, 不能写在 settings。** `legacyforge` 插件自己会往
  项目级注册仓库, 而 Gradle 一旦发现项目级仓库就会忽略 settings 那层, Forge 工件立刻解析不到。
- **PinIn 必须排除 `it.unimi.dsi`(fastutil)。** Minecraft 自带 fastutil 8.5.12, PinIn 拖来的是旧版,
  进了类路径就盖掉 MC 那份, 启动即 `NoSuchMethodError: Int2ObjectMap.computeIfAbsent`。
  `PinInUtilTest` 就是这条决定的护栏 —— 它跑在钉死的 8.5.12 上。
- **`processResources` 要显式 `filteringCharset = "UTF-8"`**, 否则 `expand()` 用系统编码, 中文变乱码。
- **mixin 配置必须声明在 jar 清单的 `MixinConfigs` 属性里**(见 `build.gradle.kts` 的 `jar.manifest`)。
  `mods.toml` 的 `[[mixins]]` 是 NeoForge / 1.20.4+ 的写法, Forge 47.x **静默忽略** ——
  不报错、不记日志, 只表现为 mixin 不生效。CNPC 集成因此白坏了好几轮。
- **别在游戏运行时替换 jar。** Forge 用到才加载类, 换掉 jar 后所有尚未加载的类永久
  `ClassNotFoundException`, 表现为"某个功能突然失灵"(磁铁中过两次)。
  `PortableStorage.preloadHotPathClasses` 是为此加的护栏, 但新加的类仍然躲不过 ——
  **用户报运行期怪 bug 时, 先比对 jar 修改时间和游戏启动时间**, 别一头扎进代码里。

### 扫方块实体不能只看 `chunk.getBlockEntities()`
1.20.1 的区块**按需实例化**方块实体: 从磁盘读进来时它们只是待创建列表里的 NBT, 得有人问过
`getBlockEntity(pos)` 才真正建出来。箱子不是每 tick 跑的方块实体, 服务端很可能一直没建它 ——
那个 map 里就没有它。`ContainerVacuum` 因此改成扫方块状态(`section.maybeHas(BlockState::hasBlockEntity)`
先排掉整段, 再对命中的格子调 `level.getBlockEntity`)。

## CustomNPCs 集成

只在 1.20.1 分支上存在, 因为只有 DeceasedCraft 那个包装了 CNPC
(`CustomNPCs-1.20.1-GBPort-Unofficial`)。1.21.1 那个包没有 CNPC, 别去移植。

做的事: **商人交易把随身仓库也算进去**, 并在交易界面显示"这件货币背包+仓库共有多少"。

设计上的两个刻意选择:

1. **编译期完全不依赖 CNPC**, 全走反射(`CnpcCompat`)+ `@Pseudo` 字符串目标 mixin。
   目标是个非官方移植版, 结构可能随作者更新而变; 拿不到就整套静默关闭, 绝不影响仓库本身。
2. **匹配一律借 CNPC 自己的 `NoppesUtilPlayer.compareItems`**, 不自己实现"算不算同一件东西"的规则,
   保证与 CNPC 零分歧(忽略耐久 / 忽略 NBT 都听它的)。

扣减的正确性靠 HEAD/RETURN 两个注入点配合: HEAD 先算出"背包出得起多少、还差多少", RETURN 时只从仓库
补扣差额 —— 否则背包已付的那部分会被重复扣一遍。**只在服务端扣**(交易点击两端各跑一次)。

客户端没有仓库数据, 但 CNPC 的界面在客户端调 `compareItems` 决定显示"足够"还是红色的"缺少物品"。
所以打开交易界面时向服务端问一次全部货币的合计数, 存进 `CnpcTradeCache`, 客户端的判定和覆盖显示都读它。

## Lootr 集成

`/vacuum` 对结构战利品箱要特殊处理。Lootr 的箱子**每个玩家一份、亲手打开那刻才生成**,
没开过的箱子按普通容器读就是空的。`LootrCompat` 借它的 `ILootBlockEntity.unpackLootTable`
现场生成那一份。**生成完必须把玩家记进 `getOpeners()` 并 `setOpened(true)`** ——
不记的话玩家再手动开一次还能拿第二份, 等于刷物品。

## JEI 集成

只做一件事: 合成终端里点 JEI 配方的 `+`, 从随身仓库把料摆进 3×3。

JEI 那套自带的转移只会在**已有的 Slot 之间**搬东西, 而料在仓库里 —— 那儿根本没有 Slot,
所以只能自己写 `IRecipeTransferHandler`。客户端**只发一个配方 id**, 配料匹配全在服务端做:
客户端压根不知道仓库里有什么(它只拿到当前那一页), 让它挑料就得先把上万种物品同步过去。

因此客户端也判断不了"料够不够", JEI 那个 `+` 只能一直是可点的; 真凑不齐时由服务端回一句话,
否则表现为"点了没反应"。

JEI 是 `compileOnly` 依赖。`PsJeiPlugin` 只被 JEI 自己的 `@JeiPlugin` 扫描找到,
mod 里没有任何地方引用它 —— 所以没装 JEI 时这个类根本不会被加载, 也就不需要反射。

## 写代码的约定

- 注释用中文, 解释**为什么**这么写, 不解释代码在做什么。跟现有注释的密度和语气保持一致。
- 事件处理器里包 try/catch + `loggedError` 只报一次 —— tick 里抛异常会把服务器刷屏刷死。
- 涉及 CNPC 的一切都要能在没装 CNPC 时静默降级。
