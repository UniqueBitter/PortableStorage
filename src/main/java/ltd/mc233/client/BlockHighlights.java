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
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import ltd.mc233.PortableStorageClient;
import ltd.mc233.PsConfig;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;

public final class BlockHighlights {
    private static final int LIMIT = 1024;
    private static final int COLUMNS_PER_TICK = 2;
    private record Match(int x, int y, int z, int distance, int color, boolean chest) {}

    private static final Map<Block, Integer> targets = new HashMap<>();
    private static final PriorityQueue<Match> nearest =
        new PriorityQueue<>(Comparator.comparingInt(Match::distance).reversed());
    private static final Map<Integer, List<AABB>> boxes = new HashMap<>();
    private static ClientLevel level;
    private static BlockPos center;
    private static int column;

    private BlockHighlights() {}

    public static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(BlockHighlights::tick);
        WorldRenderEvents.LAST.register(context -> {
            if (PsConfig.blockHighlightsEnabled() && level == context.world()) {
                for (var entry : boxes.entrySet()) {
                    int rgb = entry.getKey();
                    drawBoxes(context, entry.getValue(), ((rgb >> 16) & 255) / 255F,
                        ((rgb >> 8) & 255) / 255F, (rgb & 255) / 255F);
                }
            }
        });
    }

    static boolean selectable(Block block) {
        return !block.defaultBlockState().isAir();
    }

    static void toggle(Block block) {
        PsConfig.toggleBlock(Registry.BLOCK.getKey(block).toString());
        invalidate();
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
            return;
        }
        if (mc.screen == null && PortableStorageClient.HIGHLIGHT_MENU.consumeClick()) {
            mc.setScreen(new BlockHighlightScreen(targetedBlock(mc)));
        }
        if (!PsConfig.blockHighlightsEnabled()) return;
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
            publishBoxes();
            center = null;
        }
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
            AABB box = new AABB(pos);
            if (match.chest()) {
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

    private static BlockPos pairedChest(BlockPos pos, BlockState state) {
        if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
        BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
        if (!level.hasChunkAt(other)) return null;
        BlockState neighbor = level.getBlockState(other);
        if (neighbor.getBlock() == state.getBlock() && neighbor.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && other.relative(ChestBlock.getConnectedDirection(neighbor)).equals(pos)) return other;
        return null;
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
                        Block block = section.getBlockState(x, y, z).getBlock();
                        Integer color = targets.get(block);
                        if (color == null) continue;
                        if (nearest.size() == LIMIT) nearest.remove();
                        nearest.add(new Match((chunkX << 4) + x, (sy << 4) + y, (chunkZ << 4) + z, distance, color, block instanceof ChestBlock));
                    }
                }
            }
        }
    }

    private static void drawBoxes(WorldRenderContext context, List<AABB> outlines, float red, float green, float blue) {
        Vec3 camera = context.camera().getPosition();
        // LAST 已应用相机旋转；顶点只需减去相机坐标。
        PoseStack local = new PoseStack();
        Tesselator tess = Tesselator.getInstance();
        BufferBuilder lines = tess.getBuilder();
        RenderSystem.disableTexture();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            lines.begin(GL11.GL_LINES, DefaultVertexFormat.POSITION_COLOR);
            for (AABB box : outlines) {
                LevelRenderer.renderLineBox(local, lines,
                    box.minX - camera.x, box.minY - camera.y, box.minZ - camera.z,
                    box.maxX - camera.x, box.maxY - camera.y, box.maxZ - camera.z,
                    red, green, blue, 1.0F);
            }
            tess.end();
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableTexture();
        }
    }
}
