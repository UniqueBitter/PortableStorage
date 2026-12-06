// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.client.command.v1.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v1.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.opengl.GL11;

import ltd.mc233.PsConfig;

public final class ContainerGlowRenderer {
    private static final List<AABB> boxes = new ArrayList<>();
    private static ClientLevel cachedLevel;
    private static int refreshIn;

    private ContainerGlowRenderer() {}

    public static void register() {
        ClientCommandManager.DISPATCHER.register(ClientCommandManager.literal("chestesp")
            .executes(ctx -> configure(ctx.getSource(), !PsConfig.containerGlow(), PsConfig.containerRadius()))
            .then(ClientCommandManager.literal("on")
                .executes(ctx -> configure(ctx.getSource(), true, PsConfig.containerRadius())))
            .then(ClientCommandManager.literal("off")
                .executes(ctx -> configure(ctx.getSource(), false, PsConfig.containerRadius())))
            .then(ClientCommandManager.argument("半径", IntegerArgumentType.integer(4, 128))
                .executes(ctx -> configure(ctx.getSource(), true, IntegerArgumentType.getInteger(ctx, "半径")))));
        ClientTickEvents.END_CLIENT_TICK.register(ContainerGlowRenderer::update);
        WorldRenderEvents.LAST.register(ContainerGlowRenderer::render);
    }

    private static int configure(FabricClientCommandSource source, boolean enabled, int radius) {
        PsConfig.setContainerGlow(enabled, radius);
        refreshIn = 0;
        source.sendFeedback(new TextComponent(enabled ? "容器线框已开启，半径 " + radius + " 格" : "容器线框已关闭"));
        return 1;
    }

    private static void update(Minecraft mc) {
        if (!PsConfig.containerGlow() || mc.player == null || mc.level == null) {
            boxes.clear();
            cachedLevel = null;
            return;
        }
        if (cachedLevel == mc.level && refreshIn-- > 0) return;
        cachedLevel = mc.level;
        refreshIn = 4;
        boxes.clear();
        Set<BlockPos> paired = new HashSet<>();
        int radius = PsConfig.containerRadius();
        for (BlockEntity entity : mc.level.blockEntityList) {
            if (entity.isRemoved() || !(entity instanceof Container || entity instanceof EnderChestBlockEntity)) continue;
            BlockPos pos = entity.getBlockPos();
            if (mc.player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > radius * radius
                || paired.contains(pos)) continue;
            AABB box = new AABB(pos);
            BlockState state = entity.getBlockState();
            if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
                BlockPos other = pos.relative(ChestBlock.getConnectedDirection(state));
                if (mc.level.hasChunkAt(other)) {
                    BlockState neighbor = mc.level.getBlockState(other);
                    if (neighbor.getBlock() == state.getBlock()
                        && neighbor.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                        && other.relative(ChestBlock.getConnectedDirection(neighbor)).equals(pos)) {
                        paired.add(other);
                        box = box.minmax(new AABB(other));
                    }
                }
            }
            boxes.add(box);
        }
    }

    private static void render(WorldRenderContext context) {
        if (!PsConfig.containerGlow() || cachedLevel != context.world() || boxes.isEmpty()) return;
        drawBoxes(context, boxes, 1.0F, 0.8F, 0.15F);
    }

    static void drawBoxes(WorldRenderContext context, List<AABB> outlines, float red, float green, float blue) {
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
