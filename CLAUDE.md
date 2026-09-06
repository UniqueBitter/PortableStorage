# CLAUDE.md

给在这个仓库里干活的 Claude Code 看的。

## 这是什么

**随身仓库 (PortableStorage)** —— 一个纯粹的随身物品存储 mod。按 `B` 随时随地打开一个可搜索、可分类、
**容量无上限**的仓库。

它**不是**为某个整合包定制的。三条硬规矩:

1. **不注册任何物品或方块。** 没有"终端"道具, 没有扩容券。仓库只能靠快捷键打开。
   全 mod 唯一的注册项是一个 `MenuType`(见 `PortableStorage.STORAGE_MENU`)。
2. **容量没有上限。** 能存多少种物品完全不受限制。代码里不应该出现任何"放不下 / 仓库满了"的分支 ——
   如果你在写这种判断, 说明理解错了。
3. **这一支只做仓库本体 + 几条服主后门。** `/flyspeed` `/minespeed`、`/vacuum`、合成终端、
   掉落物浮空名牌、CustomNPCs / Lootr / JEI 集成 —— 这些都在 `1.20.1-forge` 分支上,
   **刻意没有移植过来**。要加之前先问, 别顺手补上。
   后来按要求加回的是 `/god` `/fly` `/repair` `/setcount`, 见下面"作弊指令"一节;
   那边独立的 `/aura` 并成了 `/god aura`。

## 分支

| 分支 | 目标 | 状态 |
|---|---|---|
| `main` | 1.7.10 Forge (RetroFuturaGradle / GTNH) | 原始版本, 冻结不动 |
| `1.20.1-forge` | 1.20.1 MinecraftForge 47.4.0 | 功能最全的一支。整合包: DeceasedCraft |
| **`1.20.2-fabric`** | **1.20.2 Fabric** | **当前分支。只有仓库本体。用在原版 ATT2 地图 / 服务端** |
| `1.21.1-neoforge` | 1.21.1 NeoForge 21.1.242 | 半成品, 只有构建 + 数据层 |

业务代码的参考底本是 `1.20.1-forge`(界面布局、数据层、服务层都从那儿搬的)。
要查"当初为什么这么写", 去 `git show 1.20.1-forge:<路径>`。

## 构建

本机 `JAVA_HOME` 指向 JDK 8, 而 Gradle 需要 17+, 所以**每条 gradle 命令都要先改 JAVA_HOME**:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-21.0.11.10-hotspot'
.\gradlew.bat build        # 产物: build/libs/PortableStorage-fabric-<版本>.jar
.\gradlew.bat test         # 单测(PinIn 拼音匹配 / 磁铁分流算术)
.\gradlew.bat runServer    # 专用服务端, 验证加载(run/fabric-server/eula.txt 已备好)
.\gradlew.bat runClient    # 客户端
```

构建用 **Fabric Loom 1.17**, 跑在 Gradle 9.7.1 + JDK 21 上, 编译目标 Java 17。
工具链 JDK 17 由 foojay 插件自动下载。

## 目录导航

```
ltd/mc233/
  PortableStorage         ModInitializer —— MenuType 注册, 网络/指令/tick 接线
  PortableStorageClient   ClientModInitializer —— 快捷键, 界面注册, 每 tick 的按键检测
  PsConfig                config/portablestorage.json(磁铁半径 / 自动补货 / 搜索聚焦 / 服主名)
  data/                   ★ 数据层
    StackKey              物品种类的身份 = (Item, NBT)。HashMap 的键
    StorageEntry          一行 = 样板栈(数量恒 1) + long 总数 + 标签 + 搜索索引
    PlayerStorage         一个玩家的整座仓库: 物品 + 标签 + 全部个人偏好
    StorageSavedData      全服数据, 挂在主世界的 DimensionDataStorage 上
  core/
    StorageService        ★ 服务端所有仓库操作的唯一入口
    ItemIndexer           算搜索索引(名字 + 完整 tooltip, 小写去色码)
    PinInUtil             拼音模糊匹配封装
    MagnetRouter          磁铁分流的纯算术(可单测)
  menu/                   PortableStorageMenu —— 只管界面里那 36 格玩家背包
  net/                    频道 id + 消息 record + 服务端收包(PsNetwork)
  server/
    PsCommands            /psreload(所有人) + /god /fly /repair /setcount(仅 ownerName)
    MagnetHandler         磁铁
    RestockHandler        锁定格自动补货
    GodHandler            /god 那六项的实现(免伤/必杀/必掉走伤害与死亡事件, 范围击杀/饱食/清负面走 tick)
  client/                 界面、按钮、客户端收发包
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

### 数量用 long, 样板栈数量恒为 1
`StorageEntry.proto` 只表示"是什么物品", 真正的数量在 `count`(long)里。原版 `ItemStack` 的数量在
NBT 里是一个字节, 存不下大数。任何时候都别把总数塞回 ItemStack。

### 个人偏好全在 SavedData 里
锁定格、收纳模式、当前标签、排序、磁铁档位 —— 统统在 `PlayerStorage`, 不用玩家实体的 persistent NBT。
好处是死亡、换维度、重连都不会丢。改完记得 `StorageSavedData.setDirty()`。

### 网络上发物品栈要用 `Bufs.writeProto`
**不要用** `FriendlyByteBuf#writeItem`: 它只对可损耗 / 主动覆盖 NBT 的物品发送 NBT, 于是"被改过名的石头"
到客户端就丢了自定义名, 界面显示会和仓库里实际存的对不上。`Bufs` 把 NBT 原样发过去。

### 作弊指令按玩家名放行, 不看权限等级
`/god` `/fly` `/repair` `/setcount`(别名 `/count`) 的 `requires` 是 `PsCommands.isOwner` —— 比对
`config/portablestorage.json` 里的 `ownerName`(默认 `Unique_Bitter`, 大小写不敏感)。
**别改成 `hasPermission(N)`**: 那样全服的 op 都能用, 而这几条是给服主一个人留的。

Brigadier 拿这个谓词生成发给每个客户端的指令树, 所以对别人来说这三条连补全都不出现。
控制台也用不了 —— 它没有玩家实体, 而这三条全作用在自己身上。

### /god 的"攻击必杀"是压血, 不是改伤害
Fabric 的 `ServerLivingEntityEvents.ALLOW_DAMAGE` 只能允许/取消, **改不了伤害数值**
(Forge 那边是钩 `LivingDamageEvent` 直接设 amount)。所以这里改成: 在放行这一下之前
把目标的血压到 0.001、护盾清零, 让原版的伤害与死亡流程原样跑完 ——
击杀归属、掉落、经验、抢夺附魔、任务统计因此全都正常。

不在事件里"取消 + 另补一记致命伤"是因为那会在 `hurt()` 的调用栈里重入 `hurt()`, 还得自己防递归。

### /god 的"必掉"是两半, 挂在两个不同的时机上
1. **装备必掉**在 `ALLOW_DEATH` 里做 —— 那个事件只在"这一下确实致命"时触发, 且仍排在
   `die()` → `dropAllDeathLoot` 之前。**别挪回 `ALLOW_DAMAGE`**: 那样没打死的怪也会被永久改掉几率。

   两条口径不能放宽:
   - **只提本来就 > 0 的槽位。** 几率写死为 0 的(RPG 地图给 NPC 穿的成套装备、任务道具, 常见
     `ArmorDropChances:[0f,0f,0f,0f]`)一律不碰 —— 拉满就等于把地图作者压根没打算给的东西
     变成可刷的。读几率用的是 `Mob#getEquipmentDropChance`, 靠 access widener 开出来的。
   - **提到 1.0, 不是 2.0。** 原版那里"几率 > 1"是另一条分支, 掉出来的装备不磨损。
     那已经超出"必掉", 是额外白送。
2. **补齐战利品表**在 `AFTER_DEATH` 里做。Fabric 把这个事件注入在 `die()` 里
   `broadcastEntityEvent` 那一句, 排在 `dropAllDeathLoot` **之后**, 所以这时候原版该掉的已经落地,
   这里补的是额外的。

**只对挂了 `DeathLootTable` 的生物做**(靠 `mob.getLootTable().equals(mob.getDefaultLootTable())`
判断, 后者是 access widener 开出来的)。用原版默认表的一律跳过 —— 那种表里全是腐肉/铁锭/胡萝卜/
土豆, 凑齐了掉出来既没意义又刷屏。这条是在 RPG 地图(ATT2)上踩出来的: 地图的怪几乎都是换皮的
原版生物, 真正的掉落走自己那套 `att2:...` 表。

补齐的办法是**反复滚同一张表取并集**(每种一份, 数量取滚到过的最大那次), 不是"一次把所有分支
取出来" —— 战利品表的条件是随机判定的, 没有公开入口能列举全部可能产物(那得去拆 `LootPool`
的私有结构, 还要自己处理 alternatives / 函数 / 标签, 不值得)。连着 32 次没滚出新种类就收手,
最多 128 次。**后果是极稀有档不是 100%**, 只是"几乎必出"。

**别改成"把 N 次的结果全给"**: 杀一只怪掉几十组东西就不是"必掉"而是刷物品了。
(ATT2 那种按 `bonus_rolls × luck` 放大抽取次数的表尤其明显 —— 硬币能堆成山。)

整条的口径是**它能掉的必掉**, 不是"它有的都掉"。表里没有的东西不会凭空造出来。

并集的键直接用了数据层的 `StackKey`(物品 + NBT), 所以附魔不同的两把剑算两种。

## Fabric 特有的几处

### 网络层按"一消息一频道"组织, 且两端分家
Fabric 没有 Forge 那种"一条通道 + 消息 id"的设施, 所以每种消息各占一个 `ResourceLocation`。
消息 record 自己只留 `encode` / `decode`(两端通用), **收到之后干什么写在注册处**:
服务端在 `net/PsNetwork`, 客户端在 `client/PsClientNetwork`。

这两个类**刻意不合并**: `PsClientNetwork` 要碰 `ClientPlayNetworking` 和 `Minecraft`,
专用服务端上那些类根本不存在, 混在一起迟早在服务端炸 `NoClassDefFoundError`。

### 收包处理器跑在 netty 线程上
`buf` 只在处理器这一刻有效, 所以必须**当场解完**, 再把真正动游戏状态的部分丢进
`server.execute` / `client.execute` 回主线程。顺序反了就是随机崩。

### 没有"每玩家 tick"事件
Fabric 只有 `ServerTickEvents.END_SERVER_TICK`。磁铁、自动补货、`/god` 因此各自遍历
`server.getPlayerList().getPlayers()`。前两个还降频到每 3 tick 才真干活, 遍历的开销可忽略。

### 玩家下线要清运行时状态
`RestockHandler.LAST`(背包快照)和 `StorageService.LAST_KEYWORD/LAST_OFFSET`(搜索词/翻页位置)
都按 UUID 记, 不随存档走。`PortableStorage.onInitialize` 里挂了 `DISCONNECT` 一并清掉 ——
公服上人来人往, 不清就是纯增长。新加这类 map 时记得也挂上。

### 用官方 Mojang 映射, 不用 Yarn
`loom.officialMojangMappings()`。业务代码是从 Forge 分支整体搬过来的, 一水儿 Mojmap 名字
(`ItemStack` / `AbstractContainerMenu` / `GuiGraphics` …)。换 Yarn 就得逐行改名, 白白制造分支间差异,
以后 1.20.1 那边改点什么再也搬不过来。

## 踩过的坑(改构建脚本前先看这段)

- **`gradle.properties` 里不能写中文。** Gradle 按 ISO-8859-1 读它, 中文在进模板前就已经是乱码了。
  mod 描述直接写在 `fabric.mod.json` 里。
- **Gradle wrapper 走腾讯镜像, 别改回 `services.gradle.org`。** 后者 307 跳到 GitHub Releases,
  而 GitHub 下载在国内常常 SSL 握手就断(`SSL peer shut down incorrectly`), wrapper 根本拉不下发行版。
- **Loom 1.17 要求 Gradle ≥ 9.5。** 低了会报 `No matching variant ... org.gradle.plugin.api-version`,
  看着像仓库问题, 其实是版本不够。
- **PinIn 必须排除 `it.unimi.dsi`(fastutil)。** Minecraft 自带 fastutil 8.5.12, PinIn 拖来的是旧版,
  进了类路径就会盖掉 MC 那份, 启动即 `NoSuchMethodError: Int2ObjectMap.computeIfAbsent`。
  `PinInUtilTest` 就是这条决定的护栏 —— 它跑在钉死的 8.5.12 上。
- **`processResources` 要显式 `filteringCharset = "UTF-8"`**, 否则 `expand()` 用系统编码, 中文变乱码。
- **run 目录是 `run/fabric-client` / `run/fabric-server`, 不是 `run/client` / `run/server`。**
  `run/` 不进 git、各分支共用, 同一个开发世界被 1.20.1 和 1.20.2 轮流开, 会被高版本单向升级,
  切回 Forge 分支就打不开了。踩过一次。
- **别在游戏运行时替换 jar。** 类是用到才加载的, 换掉 jar 后所有尚未加载的类永久
  `ClassNotFoundException`, 表现为"某个功能突然失灵"(磁铁在 Forge 分支上中过两次)。
  `PortableStorage.preloadHotPathClasses` 是为此加的护栏, 但新加的类仍然躲不过 ——
  **用户报运行期怪 bug 时, 先比对 jar 修改时间和游戏启动时间**, 别一头扎进代码里。

## 1.20.2 与 1.20.1 的 API 差异(移植时踩到的)

- `DimensionDataStorage#computeIfAbsent` 收 `SavedData.Factory`, 不再是"读函数 + 构造函数"两个参数。
- `Screen#renderBackground` 多了 `mouseX, mouseY, partialTick`。
- `mouseScrolled` 拆成横竖两个滚动量(`scrollX, scrollY`)。
- `EditBox#tick()` 没了 —— 光标闪烁挪进了渲染。

另有几处原先吃的是 Forge 扩展, 在原版上要换写法:
`Slot#getSlotIndex` → `getContainerSlot`; `KeyMapping#isActiveAndMatches` → `matches(key, scan)`;
`BlockState#getCloneItemStack(HitResult, …)` → `Block#getCloneItemStack(level, pos, state)`
(少了双台阶点上/下半的区分, 不值得为它自造一套判定)。

## 写代码的约定

- 注释用中文, 解释**为什么**这么写, 不解释代码在做什么。跟现有注释的密度和语气保持一致。
- tick 里的处理器包 try/catch + `loggedError` 只报一次 —— tick 里抛异常会把服务器刷屏刷死。
