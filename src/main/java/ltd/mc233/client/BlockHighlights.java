// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import net.minecraft.client.KeyMapping;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.renderer.GameRenderer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.BufferUploader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class BlockHighlights {
    private static final int LIMIT = 1024;
    private static final int MAX_COLUMNS_PER_TICK = 12;
    private static final long SCAN_BUDGET_NANOS = 2_000_000L;
    private static final int CHEST_REFRESH_TICKS = 3;
    private record Match(int x, int y, int z, int distance, int color, Block block) {}

    private static final ChestContentsFilter chestContents = new ChestContentsFilter();
    private static final Map<Block, Integer> targets = new HashMap<>();
    private static final PriorityQueue<Match> nearest =
        new PriorityQueue<>(Comparator.comparingInt(Match::distance).reversed());
    private static final Map<Integer, List<AABB>> boxes = new HashMap<>();
    private static final List<ChunkPos> columns = new ArrayList<>();
    private static ClientLevel level;
    private static BlockPos center;
    private static int column;
    private static boolean firstScan = true;
    private static boolean chestsOnly;
    private static boolean hasChestTargets;
    private static boolean filterChests;
    private static int chestCooldown;

    private BlockHighlights() {}

    public static final KeyMapping MENU = new KeyMapping("key.portablestorage.highlightmenu",
        InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_O, "key.categories.portablestorage");

    public static void draw(PoseStack pose, Vec3 camera) {
        if (!HighlightSettings.blockHighlightsEnabled() || level != Minecraft.getInstance().level || boxes.isEmpty()) return;
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            RenderSystem.setShader(GameRenderer::getRendertypeLinesShader);
            RenderSystem.lineWidth(1.5F);
            var lines = Tesselator.getInstance().getBuilder();
            lines.begin(VertexFormat.Mode.LINES, DefaultVertexFormat.POSITION_COLOR_NORMAL);
            for (var group : boxes.entrySet()) {
                int c = group.getKey();
                for (AABB box : group.getValue()) {
                    LevelRenderer.renderLineBox(pose, lines, box.move(-camera.x, -camera.y, -camera.z),
                        ((c >> 16) & 255) / 255F, ((c >> 8) & 255) / 255F, (c & 255) / 255F, 1F);
                }
            }
            BufferUploader.drawWithShader(lines.end());
        } finally {
            RenderSystem.lineWidth(1F);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    static boolean selectable(Block block) {
        return !block.defaultBlockState().isAir();
    }

    static void toggle(Block block) {
        HighlightSettings.toggleBlock(BuiltInRegistries.BLOCK.getKey(block).toString());
        invalidate();
    }

    static void invalidate() {
        level = null;
        center = null;
        firstScan = true;
        chestCooldown = 0;
        columns.clear();
        chestContents.reset();
        targets.clear();
        boxes.clear();
        nearest.clear();
    }

    public static void tick(Minecraft mc) {
        ltd.mc233.server.FlightNoClip.setClientServer(mc.getSingleplayerServer());
        if (mc.player == null || mc.level == null) {
            if (level != null) invalidate();
            return;
        }
        if (mc.screen == null && MENU.consumeClick()) {
            mc.setScreen(new BlockHighlightScreen(targetedBlock(mc)));
        }
        if (!HighlightSettings.blockHighlightsEnabled()) return;
        if (level != mc.level) {
            invalidate();
            level = mc.level;
            for (String id : HighlightSettings.highlightedBlocks()) {
                ResourceLocation key = ResourceLocation.tryParse(id);
                if (key != null) BuiltInRegistries.BLOCK.getOptional(key).filter(BlockHighlights::selectable)
                    .ifPresent(block -> targets.put(block, HighlightSettings.blockColor(id)));
            }
            chestsOnly = targets.keySet().stream().allMatch(block ->
                block == Blocks.CHEST || block == Blocks.TRAPPED_CHEST || block == Blocks.ENDER_CHEST);
            hasChestTargets = targets.keySet().stream().anyMatch(block -> block instanceof ChestBlock || block == Blocks.ENDER_CHEST);
        }
        if (targets.isEmpty()) return;
        int radius = HighlightSettings.blockRadius();
        BlockPos here = mc.player.blockPosition();
        var server = mc.getSingleplayerServer();
        filterChests = hasChestTargets && HighlightSettings.nonEmptyChestsOnly() && server != null;
        if (filterChests && chestContents.update(server, mc.level.dimension(), mc.player.getUUID(), radius)) {
            chestCooldown = 0;
            if (!chestsOnly) publishBoxes();
            center = null;
            firstScan = true;
        }
        if (chestsOnly) {
            if (chestCooldown == 0) {
                refreshChests(here, radius);
                chestCooldown = CHEST_REFRESH_TICKS;
            }
            chestCooldown--;
            return;
        }
        if (center == null || !center.closerThan(here, Math.max(16, radius))) {
            if (center != null) {
                boxes.clear();
                firstScan = true;
            }
            beginScan(here, radius);
        }

        long deadline = System.nanoTime() + SCAN_BUDGET_NANOS;
        boolean changed = false;
        for (int i = 0; i < MAX_COLUMNS_PER_TICK && column < columns.size(); i++) {
            ChunkPos pos = columns.get(column++);
            changed |= scanColumn(pos.x, pos.z, radius);
            if (System.nanoTime() >= deadline) break;
        }
        if (column == columns.size()) {
            publishBoxes();
            firstScan = false;
            center = null;
        } else if (firstScan && changed) {
            publishBoxes();
        }
    }

    private static void refreshChests(BlockPos here, int radius) {
        nearest.clear();
        int radiusSquared = radius * radius;
        for (int cx = (here.getX() - radius) >> 4; cx <= (here.getX() + radius) >> 4; cx++) {
            for (int cz = (here.getZ() - radius) >> 4; cz <= (here.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk != null) addChests(chunk, here, radiusSquared);
            }
        }
        publishBoxes();
    }

    private static void addChests(LevelChunk chunk, BlockPos here, int radiusSquared) {
        for (BlockEntity entity : chunk.getBlockEntities().values()) {
            if (entity.isRemoved()
                    || !(entity instanceof ChestBlockEntity || entity instanceof EnderChestBlockEntity)) continue;
            BlockPos pos = entity.getBlockPos();
            if (!level.hasChunkAt(pos)) continue;
            int dx = pos.getX() - here.getX();
            int dy = pos.getY() - here.getY();
            int dz = pos.getZ() - here.getZ();
            int distance = dx * dx + dy * dy + dz * dz;
            if (distance > radiusSquared) continue;
            BlockState state = entity.getBlockState();
            Integer color = targets.get(state.getBlock());
            if (color != null && chestVisible(pos, state)) {
                addMatch(pos.getX(), pos.getY(), pos.getZ(), distance, color, state.getBlock());
            }
        }
    }

    private static void beginScan(BlockPos here, int radius) {
        center = here.immutable();
        column = 0;
        nearest.clear();
        columns.clear();
        int minX = (center.getX() - radius) >> 4;
        int maxX = (center.getX() + radius) >> 4;
        int minZ = (center.getZ() - radius) >> 4;
        int maxZ = (center.getZ() + radius) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                ChunkPos pos = new ChunkPos(x, z);
                if (distanceToColumnSquared(pos) <= radius * radius) columns.add(pos);
            }
        }
        columns.sort(Comparator.comparingInt(BlockHighlights::distanceToColumnSquared));
    }

    private static int distanceToColumnSquared(ChunkPos pos) {
        int x = pos.x << 4;
        int z = pos.z << 4;
        int dx = Math.max(0, Math.max(x - center.getX(), center.getX() - (x + 15)));
        int dz = Math.max(0, Math.max(z - center.getZ(), center.getZ() - (z + 15)));
        return dx * dx + dz * dz;
    }

    private static Block targetedBlock(Minecraft mc) {
        if (mc.gameMode == null) return null;
        HitResult hit = mc.player.pick(mc.gameMode.getPickRange(), 1F, true);
        if (hit.getType() != HitResult.Type.BLOCK) return null;
        Block block = mc.level.getBlockState(((BlockHitResult) hit).getBlockPos()).getBlock();
        return selectable(block) ? block : null;
    }

    private static void publishBoxes() {
        boxes.clear();
        Set<BlockPos> outlinedChests = new HashSet<>();
        for (Match match : nearest) {
            BlockPos pos = new BlockPos(match.x(), match.y(), match.z());
            boolean chest = match.block() instanceof ChestBlock;
            if (filterChests && (chest || match.block() == Blocks.ENDER_CHEST)) {
                if (!level.hasChunkAt(pos)) continue;
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() != match.block() || !chestVisible(pos, state)) continue;
            }
            AABB box = new AABB(pos);
            if (chest) {
                if (!outlinedChests.add(pos) || !level.hasChunkAt(pos)) continue;
                BlockState state = level.getBlockState(pos);
                BlockPos other = pairedChest(pos, state);
                if (other != null) {
                    outlinedChests.add(other);
                    box = box.minmax(new AABB(other));
                }
            }
            boxes.computeIfAbsent(match.color(), color -> new ArrayList<>()).add(box);
        }
    }

    private static boolean chestVisible(BlockPos pos, BlockState state) {
        if (!filterChests) return true;
        Block block = state.getBlock();
        if (!(block instanceof ChestBlock) && block != Blocks.ENDER_CHEST) return true;
        if (chestContents.contains(pos)) return true;
        BlockPos other = pairedChest(pos, state);
        return other != null && chestContents.contains(other);
    }

    private static BlockPos pairedChest(BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
        if (!level.hasChunkAt(other)) return null;
        BlockState neighbor = level.getBlockState(other);
        if (neighbor.getBlock() == state.getBlock() && neighbor.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && other.relative(ChestBlock.getConnectedDirection(neighbor)).equals(pos)) return other;
        return null;
    }

    private static boolean scanColumn(int chunkX, int chunkZ, int radius) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) return false;
        boolean changed = false;
        LevelChunkSection[] sections = chunk.getSections();
        int first = Math.max(0, level.getSectionIndex(center.getY() - radius));
        int last = Math.min(sections.length - 1, level.getSectionIndex(center.getY() + radius));
        for (int sy = first; sy <= last; sy++) {
            LevelChunkSection section = sections[sy];
            if (section.hasOnlyAir() || !section.maybeHas(state -> targets.containsKey(state.getBlock()))) continue;
            for (int y = 0; y < 16; y++) {
                int dy = (level.getSectionYFromSectionIndex(sy) << 4) + y - center.getY();
                for (int z = 0; z < 16; z++) {
                    int dz = (chunkZ << 4) + z - center.getZ();
                    int yz = dy * dy + dz * dz;
                    if (yz > radius * radius) continue;
                    for (int x = 0; x < 16; x++) {
                        int dx = (chunkX << 4) + x - center.getX();
                        int distance = yz + dx * dx;
                        if (distance > radius * radius || (nearest.size() == LIMIT && distance >= nearest.peek().distance())) continue;
                        BlockState state = section.getBlockState(x, y, z);
                        Block block = state.getBlock();
                        Integer color = targets.get(block);
                        if (color == null) continue;
                        int worldX = (chunkX << 4) + x;
                        int worldY = (level.getSectionYFromSectionIndex(sy) << 4) + y;
                        int worldZ = (chunkZ << 4) + z;
                        boolean chest = block instanceof ChestBlock;
                        if (filterChests && (chest || block == Blocks.ENDER_CHEST)
                                && !chestVisible(new BlockPos(worldX, worldY, worldZ), state)) continue;
                        changed |= addMatch(worldX, worldY, worldZ, distance, color, block);
                    }
                }
            }
        }
        return changed;
    }

    private static boolean addMatch(int x, int y, int z, int distance, int color, Block block) {
        if (nearest.size() == LIMIT) {
            if (distance >= nearest.peek().distance()) return false;
            nearest.remove();
        }
        nearest.add(new Match(x, y, z, distance, color, block));
        return true;
    }

}
