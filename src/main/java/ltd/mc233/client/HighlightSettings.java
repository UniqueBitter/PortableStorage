// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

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

public final class HighlightSettings {
    private HighlightSettings() {}
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath()
        .resolve("config/portablestorage-highlights.json");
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
        load();
    }


    private static void load() {
        if (!Files.exists(FILE)) return;
        try {
            JsonObject o = GSON.fromJson(Files.readString(FILE), JsonObject.class);
            loadBlockHighlights(o);
            nightVisionOverride = o.has("nightVisionOverride") && o.get("nightVisionOverride").getAsBoolean();
            nonEmptyChestsOnly = o.has("nonEmptyChestsOnly") && o.get("nonEmptyChestsOnly").getAsBoolean();
        } catch (IOException | RuntimeException e) {
            ltd.mc233.PortableStorage.LOG.warn("读取透视设置失败", e);
        }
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
    }
    private static void save() {
        try {
            JsonObject o = new JsonObject();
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
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(o));
        } catch (IOException e) {
            ltd.mc233.PortableStorage.LOG.warn("保存透视设置失败", e);
        }
    }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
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

}
