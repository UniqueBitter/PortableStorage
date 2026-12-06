// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Map;

import ltd.mc233.PortableStorageClient;
import ltd.mc233.PsConfig;
import net.fabricmc.fabric.api.client.command.v1.ClientCommandManager;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

public final class BlockHighlights {
    private static final int LIMIT = 1024;
    private static final int COLUMNS_PER_TICK = 2;
    private record Match(int x, int y, int z, int distance, int color) {}

    private static final Map<Block, Integer> targets = new HashMap<>();
    private static final PriorityQueue<Match> nearest =
        new PriorityQueue<>(Comparator.comparingInt(Match::distance).reversed());
    private static final Map<Integer, List<AABB>> boxes = new HashMap<>();
    private static ClientLevel level;
    private static BlockPos center;
    private static int column;
    private static boolean openMenu;

    private BlockHighlights() {}

    public static void register() {
        ClientCommandManager.DISPATCHER.register(ClientCommandManager.literal("blockesp")
            .executes(ctx -> {
                openMenu = true;
                return 1;
            })
            .then(ClientCommandManager.literal("pick").executes(ctx -> pick(Minecraft.getInstance()))));
        ClientTickEvents.END_CLIENT_TICK.register(BlockHighlights::tick);
        WorldRenderEvents.LAST.register(context -> {
            if (level == context.world()) {
                for (var entry : boxes.entrySet()) {
                    int rgb = entry.getKey();
                    ContainerGlowRenderer.drawBoxes(context, entry.getValue(), ((rgb >> 16) & 255) / 255F,
                        ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F);
                }
            }
        });
    }

    static boolean selectable(Block block) {
        return !block.defaultBlockState().isAir();
    }

    static boolean toggle(Block block) {
        boolean added = PsConfig.toggleBlock(Registry.BLOCK.getKey(block).toString());
        invalidate();
        return added;
    }

    static void invalidate() {
        level = null;
        center = null;
        targets.clear();
        boxes.clear();
        nearest.clear();
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            if (level != null) invalidate();
            openMenu = false;
            return;
        }
        if (openMenu || (mc.screen == null && PortableStorageClient.HIGHLIGHT_MENU.consumeClick())) {
            openMenu = false;
            mc.setScreen(new BlockHighlightScreen());
        }
        if (level != mc.level) {
            invalidate();
            level = mc.level;
            for (String id : PsConfig.highlightedBlocks()) {
                ResourceLocation key = ResourceLocation.tryParse(id);
                if (key != null) Registry.BLOCK.getOptional(key).filter(BlockHighlights::selectable)
                    .ifPresent(block -> targets.put(block, PsConfig.blockColor(id)));
            }
        }
        if (targets.isEmpty()) return;
        int radius = PsConfig.blockRadius();
        BlockPos here = mc.player.blockPosition();
        if (center == null || !center.closerThan(here, Math.max(16, radius))) {
            if (center != null) boxes.clear();
            center = here.immutable();
            column = 0;
            nearest.clear();
        }
        int minX = (center.getX() - radius) >> 4;
        int minZ = (center.getZ() - radius) >> 4;
        int width = ((center.getX() + radius) >> 4) - minX + 1;
        int count = width * (((center.getZ() + radius) >> 4) - minZ + 1);
        for (int i = 0; i < COLUMNS_PER_TICK && column < count; i++, column++) {
            scanColumn(minX + column % width, minZ + column / width, radius);
        }
        if (column == count) {
            boxes.clear();
            for (Match match : nearest) boxes.computeIfAbsent(match.color(), k -> new ArrayList<>())
                .add(new AABB(new BlockPos(match.x(), match.y(), match.z())));
            center = null;
        }
    }

    private static int pick(Minecraft mc) {
        if (mc.gameMode == null || mc.player == null || mc.level == null) return 0;
        HitResult hit = mc.player.pick(mc.gameMode.getPickRange(), 1F, true);
        if (hit.getType() != HitResult.Type.BLOCK) {
            mc.player.displayClientMessage(new TextComponent("请对准附近的方块"), true);
            return 0;
        }
        Block block = mc.level.getBlockState(((BlockHitResult) hit).getBlockPos()).getBlock();
        if (!selectable(block)) return 0;
        boolean added = toggle(block);
        mc.player.displayClientMessage(new TextComponent((added ? "已选中 " : "已取消 ") + block.getName().getString()), true);
        return 1;
    }

    private static void scanColumn(int chunkX, int chunkZ, int radius) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) return;
        LevelChunkSection[] sections = chunk.getSections();
        int first = Math.max(0, (center.getY() - radius) >> 4);
        int last = Math.min(sections.length - 1, (center.getY() + radius) >> 4);
        for (int sy = first; sy <= last; sy++) {
            LevelChunkSection section = sections[sy];
            if (LevelChunkSection.isEmpty(section) || !section.maybeHas(state -> targets.containsKey(state.getBlock()))) continue;
            for (int y = 0; y < 16; y++) {
                int dy = (sy << 4) + y - center.getY();
                for (int z = 0; z < 16; z++) {
                    int dz = (chunkZ << 4) + z - center.getZ();
                    int yz = dy * dy + dz * dz;
                    if (yz > radius * radius) continue;
                    for (int x = 0; x < 16; x++) {
                        int dx = (chunkX << 4) + x - center.getX();
                        int distance = yz + dx * dx;
                        if (distance > radius * radius || (nearest.size() == LIMIT && distance >= nearest.peek().distance())) continue;
                        Integer color = targets.get(section.getBlockState(x, y, z).getBlock());
                        if (color == null) continue;
                        if (nearest.size() == LIMIT) nearest.remove();
                        nearest.add(new Match((chunkX << 4) + x, (sy << 4) + y, (chunkZ << 4) + z, distance, color));
                    }
                }
            }
        }
    }
}
