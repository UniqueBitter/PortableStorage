// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import net.fabricmc.loader.api.FabricLoader;

/**
 * 配置: config/portablestorage.json。
 * <p>
 * Forge 那边是 COMMON/CLIENT 两份 toml, Fabric 没有对应设施, 这里就一个 json 管到底 ——
 * 项数少到不值得为分端再造一套。服务端不读 autoFocusSearch, 客户端不读磁铁半径(以服务端的为准),
 * 各读各的那几项, 用不着的那项留在文件里也没有害处。
 * <p>
 * 这里没有"容量"相关项 —— 随身仓库是无限容量的, 能存多少种物品不设上限。
 */
public final class PsConfig {

    private PsConfig() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("portablestorage.json");

    /** 磁铁吸取半径(格), 1-128。 */
    private static int luckBonus = 15;
    private static int magnetRadius = 32;
    /** 自动补货总开关: 锁定格里的物品被消耗时自动从随身仓库补满(每个玩家还能在界面里单独关)。 */
    private static boolean autoRestock = true;
    /** 打开随身仓库界面时自动聚焦搜索框(界面里点放大镜按钮也能切换)。 */
    private static boolean autoFocusSearch = true;
    private static boolean glowEnabled = true;
    private static int glowRadius = 32;
    private static boolean containerGlow;
    private static int containerRadius = 32;
    /**
     * 读配置。文件不存在就按默认值现写一份出来。
     * <p>
     * 读不出来一律吞掉用默认值 —— 一个手抖写坏的 json 不该让整个 mod 起不来。
     */
    public static void load() {
        try {
            if (Files.exists(FILE)) {
                String json = Files.readString(FILE, StandardCharsets.UTF_8);
                JsonObject o = GSON.fromJson(json, JsonObject.class);
                if (o != null) {
                    if (o.has("luckBonus")) luckBonus = clamp(o.get("luckBonus").getAsInt(), 0, 1024);
                    if (o.has("magnetRadius")) magnetRadius = clamp(o.get("magnetRadius").getAsInt(), 1, 128);
                    if (o.has("autoRestock")) autoRestock = o.get("autoRestock").getAsBoolean();
                    if (o.has("containerGlow")) containerGlow = o.get("containerGlow").getAsBoolean();
                    if (o.has("containerRadius")) containerRadius = clamp(o.get("containerRadius").getAsInt(), 4, 128);
                    if (o.has("glowEnabled")) glowEnabled = o.get("glowEnabled").getAsBoolean();
                    if (o.has("glowRadius")) glowRadius = clamp(o.get("glowRadius").getAsInt(), 4, 128);
                    if (o.has("autoFocusSearch")) autoFocusSearch = o.get("autoFocusSearch").getAsBoolean();
                }
            }
        } catch (Exception e) {
            PortableStorage.LOG.warn("读取配置失败, 用默认值: {}", FILE, e);
        }
        save();
    }

    public static void save() {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("luckBonus", luckBonus);
            o.addProperty("magnetRadius", magnetRadius);
            o.addProperty("autoRestock", autoRestock);
            o.addProperty("containerGlow", containerGlow);
            o.addProperty("containerRadius", containerRadius);
            o.addProperty("glowEnabled", glowEnabled);
            o.addProperty("glowRadius", glowRadius);
            o.addProperty("autoFocusSearch", autoFocusSearch);
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o), StandardCharsets.UTF_8);
        } catch (IOException e) {
            PortableStorage.LOG.warn("写入配置失败: {}", FILE, e);
        }
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    // ===== 便捷读取 =====

    public static int luckBonus() { return luckBonus; }

    public static int magnetRadius() {
        return magnetRadius;
    }

    public static boolean autoRestock() {
        return autoRestock;
    }

    public static boolean autoFocusSearch() {
        return autoFocusSearch;
    }

    /** 界面里切换后立刻写回文件, 重启仍记住。 */
    public static void setAutoFocusSearch(boolean v) {
        autoFocusSearch = v;
        save();
    }

    public static boolean glowEnabled() {
        return glowEnabled;
    }

    public static int glowRadius() {
        return glowRadius;
    }

    public static boolean containerGlow() { return containerGlow; }

    public static int containerRadius() { return containerRadius; }

    public static void setContainerGlow(boolean enabled, int radius) {
        containerGlow = enabled;
        containerRadius = clamp(radius, 4, 128);
        save();
    }

    public static void setGlow(boolean enabled, int radius) {
        glowEnabled = enabled;
        glowRadius = clamp(radius, 4, 128);
        save();
    }
}
