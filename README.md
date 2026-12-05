# 随身仓库 · Minecraft 1.6.4 Forge

当前版本 2.2.9，适配《冒险者传说》。包含个人仓库、格子锁定和补货、磁铁、合成终端、辅助指令和 CustomNPCs 交易适配。

`/glow [半径]` 切换掉落物名牌或设置 4–128 格半径，也可用 `/itemglow` 和 `/loot`。

## 构建

使用 Python 3 和 JDK 17。在本地准备按 1.6.4 的 joined.srg 映射重命名到 SRG 名称的 Minecraft 与 Forge 合并编译依赖 `mapped.jar`，以及启动器的 `libraries` 目录。依赖版本为 LWJGL 2.9.0、ASM 4.1、LaunchWrapper 1.8、Guava 14.0。

```shell
python build_port.py --mapped-jar mapped.jar --libraries "你的 .minecraft/libraries"
```

脚本从 `port/` 编译 Java 7 字节码，把资源和 FML CorePlugin 清单打包到 `PortableWarehouse-1.6.4-2.2.9.jar`。将成品放入对应实例的 `mods` 目录，联机时客户端和服务端使用相同版本。

## 许可证

本项目自有源码采用 [Mozilla Public License 2.0](LICENSE)。第三方代码、构建工具和数据遵循各自的许可，随模组分发的第三方声明见 [LICENSES](LICENSES/README.md)。
