// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import org.apache.commons.lang3.tuple.Pair;

import net.minecraftforge.common.ForgeConfigSpec;

/**
 * 配置。分两份:
 * - COMMON(config/portablestorage-common.toml): 影响服务端行为的开关。
 * - CLIENT(config/portablestorage-client.toml): 纯客户端偏好, 界面里能即时切换并写回文件。
 * <p>
 * 这里没有"容量"相关项 —— 随身仓库是无限容量的, 能存多少种物品不设上限。
 */
public final class PsConfig {

    private PsConfig() {}

    public static final Common COMMON;
    public static final ForgeConfigSpec COMMON_SPEC;
    public static final Client CLIENT;
    public static final ForgeConfigSpec CLIENT_SPEC;

    static {
        Pair<Common, ForgeConfigSpec> common = new ForgeConfigSpec.Builder().configure(Common::new);
        COMMON = common.getLeft();
        COMMON_SPEC = common.getRight();
        Pair<Client, ForgeConfigSpec> client = new ForgeConfigSpec.Builder().configure(Client::new);
        CLIENT = client.getLeft();
        CLIENT_SPEC = client.getRight();
    }

    public static final class Common {

        public final ForgeConfigSpec.IntValue magnetRadius;
        public final ForgeConfigSpec.BooleanValue autoRestock;

        private Common(ForgeConfigSpec.Builder b) {
            b.push("magnet");
            magnetRadius = b.comment("磁铁吸取半径(格), 1-128").defineInRange("magnetRadius", 32, 1, 128);
            b.pop();

            b.push("general");
            autoRestock = b.comment("自动补货总开关: 锁定格里的物品被消耗时自动从随身仓库补满(每个玩家还能在界面里单独关)")
                .define("autoRestock", true);
            b.pop();
        }
    }

    public static final class Client {

        public final ForgeConfigSpec.BooleanValue autoFocusSearch;
        public final ForgeConfigSpec.BooleanValue glowEnabled;
        public final ForgeConfigSpec.IntValue glowRadius;

        private Client(ForgeConfigSpec.Builder b) {
            b.push("client");
            autoFocusSearch = b.comment("打开随身仓库界面时自动聚焦搜索框, 可立即打字(界面里点放大镜按钮也能切换)")
                .define("autoFocusSearch", true);
            b.pop();

            b.push("glow");
            glowEnabled = b.comment("附近掉落物上方显示浮空名牌(/glow 可切换)").define("enabled", true);
            glowRadius = b.comment("浮空名牌生效半径(格), 4-128").defineInRange("radius", 32, 4, 128);
            b.pop();
        }
    }

    // ===== 便捷读取 =====

    public static int magnetRadius() {
        return COMMON.magnetRadius.get();
    }

    public static boolean autoRestock() {
        return COMMON.autoRestock.get();
    }

    public static boolean autoFocusSearch() {
        return CLIENT.autoFocusSearch.get();
    }

    /** 界面里切换后立刻写回 toml, 重启仍记住。 */
    public static void setAutoFocusSearch(boolean v) {
        CLIENT.autoFocusSearch.set(v);
        CLIENT.autoFocusSearch.save();
    }

    public static boolean glowEnabled() {
        return CLIENT.glowEnabled.get();
    }

    public static int glowRadius() {
        return CLIENT.glowRadius.get();
    }

    public static void setGlow(boolean enabled, int radius) {
        CLIENT.glowEnabled.set(enabled);
        CLIENT.glowRadius.set(Math.max(4, Math.min(128, radius)));
        CLIENT.glowEnabled.save();
    }
}
