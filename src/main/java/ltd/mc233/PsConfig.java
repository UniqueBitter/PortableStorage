// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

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
    private static final Set<String> highlightedBlocks = new LinkedHashSet<>();
    public static final int DEFAULT_BLOCK_COLOR = 0x26f2ff;
    private static final String CHEST_ID = "minecraft:chest";
    private static final Map<String, Integer> blockColors = new LinkedHashMap<>();
    public static final int MIN_BLOCK_RADIUS = 8;
    public static final int MAX_BLOCK_RADIUS = 128;
    private static int blockRadius = 32;
    private static boolean blockHighlightsEnabled = true;
    private static boolean nightVisionOverride;
    private static boolean nonEmptyChestsOnly;
    static {
        blockColors.put(CHEST_ID, DEFAULT_BLOCK_COLOR);
        highlightedBlocks.add(CHEST_ID);
    }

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
                    loadBlockHighlights(o);
                    if (o.has("nonEmptyChestsOnly")) nonEmptyChestsOnly = o.get("nonEmptyChestsOnly").getAsBoolean();
                    if (o.has("nightVisionOverride")) nightVisionOverride = o.get("nightVisionOverride").getAsBoolean();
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

    private static void loadBlockHighlights(JsonObject o) {
        if (o.has("blockRadius")) {
            blockRadius = clamp(o.get("blockRadius").getAsInt(), MIN_BLOCK_RADIUS, MAX_BLOCK_RADIUS);
        }
        if (o.has("blockHighlightsEnabled")) blockHighlightsEnabled = o.get("blockHighlightsEnabled").getAsBoolean();
        else if (o.has("blockGlow")) blockHighlightsEnabled = o.get("blockGlow").getAsBoolean();
        if (o.has("blockColors") && o.get("blockColors").isJsonObject()) {
            blockColors.clear();
            for (var e : o.getAsJsonObject("blockColors").entrySet()) {
                if (e.getValue().isJsonPrimitive() && e.getValue().getAsJsonPrimitive().isNumber())
                    blockColors.put(e.getKey(), e.getValue().getAsInt() & 0xffffff);
            }
        }
        if (o.has("highlightedBlocks") && o.get("highlightedBlocks").isJsonArray()) {
            highlightedBlocks.clear();
            for (JsonElement id : o.getAsJsonArray("highlightedBlocks")) {
                if (id.isJsonPrimitive() && id.getAsJsonPrimitive().isString()) highlightedBlocks.add(id.getAsString());
            }
        }
        for (String id : highlightedBlocks) blockColors.putIfAbsent(id, DEFAULT_BLOCK_COLOR);
        if (o.has("containerGlow")) {
            // 清理旧列表中未启用、未调色的预置矿石。玩家启用或调色过的条目继续保留。
            for (String ore : new String[] {"coal_ore", "iron_ore", "gold_ore", "diamond_ore", "emerald_ore",
                    "lapis_ore", "redstone_ore", "nether_quartz_ore", "nether_gold_ore", "ancient_debris"}) {
                String id = "minecraft:" + ore;
                if (!highlightedBlocks.contains(id)) blockColors.remove(id, DEFAULT_BLOCK_COLOR);
            }
            if (!o.has("blockColors") || !tracksBlock(CHEST_ID)) {
                blockColors.putIfAbsent(CHEST_ID, DEFAULT_BLOCK_COLOR);
                if (o.get("containerGlow").getAsBoolean()) highlightedBlocks.add(CHEST_ID);
            }
            if (!o.has("blockRadius") && o.has("containerRadius")) {
                blockRadius = clamp(o.get("containerRadius").getAsInt(), MIN_BLOCK_RADIUS, MAX_BLOCK_RADIUS);
            }
        }
    }

    public static void save() {
        try {
            JsonObject o = new JsonObject();
            o.addProperty("luckBonus", luckBonus);
            o.addProperty("magnetRadius", magnetRadius);
            o.addProperty("autoRestock", autoRestock);
            o.addProperty("blockRadius", blockRadius);
            o.addProperty("blockHighlightsEnabled", blockHighlightsEnabled);
            o.addProperty("nightVisionOverride", nightVisionOverride);
            o.addProperty("nonEmptyChestsOnly", nonEmptyChestsOnly);
            JsonObject colors = new JsonObject();
            blockColors.forEach((id, rgb) -> colors.addProperty(id, rgb));
            o.add("blockColors", colors);
            JsonArray targets = new JsonArray();
            highlightedBlocks.forEach(id -> targets.add(new JsonPrimitive(id)));
            o.add("highlightedBlocks", targets);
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

    public static Set<String> highlightedBlocks() {
        return Collections.unmodifiableSet(highlightedBlocks);
    }

    public static void toggleBlock(String id) {
        blockColors.putIfAbsent(id, DEFAULT_BLOCK_COLOR);
        if (!highlightedBlocks.add(id)) highlightedBlocks.remove(id);
        save();
    }

    public static boolean tracksBlock(String id) { return blockColors.containsKey(id); }
    public static int blockColor(String id) { return blockColors.getOrDefault(id, DEFAULT_BLOCK_COLOR); }
    public static int blockRadius() { return blockRadius; }

    public static void setBlockRadius(int radius) {
        blockRadius = clamp(radius, MIN_BLOCK_RADIUS, MAX_BLOCK_RADIUS);
        save();
    }

    public static void saveBlockColor(String id, int rgb) {
        if (!tracksBlock(id)) highlightedBlocks.add(id);
        blockColors.put(id, rgb & 0xffffff);
        save();
    }

    public static void forgetBlock(String id) {
        blockColors.remove(id);
        highlightedBlocks.remove(id);
        save();
    }

    public static boolean blockHighlightsEnabled() { return blockHighlightsEnabled; }

    public static void setBlockHighlightsEnabled(boolean enabled) {
        blockHighlightsEnabled = enabled;
        save();
    }

    public static boolean nonEmptyChestsOnly() { return nonEmptyChestsOnly; }

    public static void setNonEmptyChestsOnly(boolean enabled) {
        nonEmptyChestsOnly = enabled;
        save();
    }

    public static boolean nightVisionOverride() { return nightVisionOverride; }

    public static void setNightVisionOverride(boolean enabled) {
        nightVisionOverride = enabled;
        save();
    }

    public static void setGlow(boolean enabled, int radius) {
        glowEnabled = enabled;
        glowRadius = clamp(radius, 4, 128);
        save();
    }
}
