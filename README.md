# 随身仓库 · Minecraft 1.21.1 NeoForge

本分支使用 Java 21 和 NeoForge 21.1.242。仓库界面仍在移植，玩家辅助指令可独立使用。

## 玩家辅助指令

单人和联机玩家均可使用，无需 OP。

| 指令 | 说明 |
|---|---|
| `/glow [半径]` | 显示掉落物名牌，可用 4–128 格。别名 `/itemglow`、`/portablestorage:loot` |
| `/fly`、`/flyspeed <0.1–50>` | 切换飞行、设置速度倍数 |
| `/god [模式] [on\|off]` | 支持 damage、kill、luck、aura、food、clean。无参切换全部 |
| `/aura [半径]` | 与 `/god aura` 共用开关，可用 on、off 或 1–128 格 |
| `/minespeed [倍数]` | 可用 on、off 或 1–10000 倍，别名 /insta、/instabreak |
| `/repair [all\|eternal]` | 修复手持、修复全部、切换永久耐久 |
| `/setcount <数量>` | 修改手持物品数量（1–99），别名 /count |

本版的 `/god luck` 为玩家增加 1 点原版幸运属性。旧存档里的神模式开关会迁移到免伤、必杀、饱食和清除负面效果四项。

## 构建

在项目目录运行 `gradlew.bat jar`，产物在 `build/libs/`。

## 许可证

本项目自有源码采用 [Mozilla Public License 2.0](LICENSE)。第三方代码、构建工具和数据遵循各自的许可，随模组分发的第三方声明见 [LICENSES](LICENSES/README.md)。
