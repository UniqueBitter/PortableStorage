// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import ltd.mc233.PsConfig;

/**
 * 掉落物高亮: 在范围内的掉落物上方画一个穿墙可见的浮空名牌(名字 + 数量)。
 * 纯客户端, 默认开, /glow 可开关或改半径。
 */
public final class ItemGlowRenderer {

    private ItemGlowRenderer() {}

    public static void register() {
        WorldRenderEvents.LAST.register(ItemGlowRenderer::render);
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            for (String name : new String[] { "glow", "itemglow", "portablestorage:loot" }) {
                dispatcher.register(ClientCommandManager.literal(name).executes(ctx -> {
                        PsConfig.setGlow(!PsConfig.glowEnabled(), PsConfig.glowRadius());
                        ctx.getSource().sendFeedback(status());
                        return 1;
                    })
                        .then(ClientCommandManager.argument("半径", IntegerArgumentType.integer(4, 128)).executes(ctx -> {
                            PsConfig.setGlow(true, IntegerArgumentType.getInteger(ctx, "半径"));
                            ctx.getSource().sendFeedback(status());
                            return 1;
                        })));
            }
        });
    }

    private static Component status() {
        return PsConfig.glowEnabled()
            ? Component.literal("掉落物名字: 开 (半径 " + PsConfig.glowRadius() + " 格)").withStyle(ChatFormatting.GREEN)
            : Component.literal("掉落物名字: 关").withStyle(ChatFormatting.YELLOW);
    }

    public static void render(WorldRenderContext event) {
        if (!PsConfig.glowEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Camera camera = event.camera();
        Vec3 cam = camera.getPosition();
        float pt = event.tickDelta();
        double radius = PsConfig.glowRadius();
        double radiusSq = radius * radius;

        PoseStack pose = event.matrixStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        Font font = mc.font;
        // 名牌底色的不透明度跟随原版"文字背景"设置
        int bgColor = (int) (mc.options.getBackgroundOpacity(0.25F) * 255.0F) << 24;

        boolean drewAny = false;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof ItemEntity item) || !item.isAlive()) continue;
            ItemStack stack = item.getItem();
            if (stack.isEmpty()) continue;

            double x = Mth.lerp(pt, item.xOld, item.getX());
            double y = Mth.lerp(pt, item.yOld, item.getY());
            double z = Mth.lerp(pt, item.zOld, item.getZ());
            double dx = x - cam.x;
            double dy = y - cam.y;
            double dz = z - cam.z;
            if (dx * dx + dy * dy + dz * dz > radiusSq) continue;

            String text = stack.getHoverName().getString();
            if (stack.getCount() > 1) text = text + " §7x" + stack.getCount();

            pose.pushPose();
            pose.translate(dx, dy + 0.6, dz);
            pose.mulPose(camera.rotation()); // billboard: 永远正对镜头
            pose.scale(-0.025F, -0.025F, 0.025F);
            Matrix4f matrix = pose.last().pose();
            font.drawInBatch(
                text,
                -font.width(text) / 2.0F,
                0,
                0xFFFFFFFF,
                false,
                matrix,
                buffers,
                Font.DisplayMode.SEE_THROUGH, // 穿墙可见
                bgColor,
                LightTexture.FULL_BRIGHT);
            pose.popPose();
            drewAny = true;
        }
        if (drewAny) buffers.endBatch();
    }
}
