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
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.api.distmarker.Dist;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;

/**
 * 掉落物高亮: 在范围内的掉落物上方画一个穿墙可见的浮空名牌(名字 + 数量)。
 * 纯客户端, 默认开, /glow 可开关或改半径。
 */
@EventBusSubscriber(modid = PortableStorage.MODID, value = Dist.CLIENT)
public final class ItemGlowRenderer {

    private ItemGlowRenderer() {}

    @SubscribeEvent
    public static void storageButton(net.neoforged.neoforge.client.event.ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?> screen
                && screen.getMenu() instanceof ltd.mc233.menu.PortableStorageMenu) {
            event.addListener(net.minecraft.client.gui.components.Button.builder(Component.literal("透视"),
                b -> Minecraft.getInstance().setScreen(new BlockHighlightScreen(null)))
                .bounds(screen.getGuiLeft() + screen.getXSize() + 2, screen.getGuiTop() + 39, 24, 16).build());
        }
    }

    @SubscribeEvent
    public static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        BlockHighlights.tick(Minecraft.getInstance());
    }

    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        for (String name : new String[] { "glow", "itemglow", "portablestorage:loot" }) {
            event.getDispatcher().register(Commands.literal(name).executes(ctx -> {
                    PsConfig.setGlow(!PsConfig.glowEnabled(), PsConfig.glowRadius());
                    ctx.getSource().sendSuccess(() -> status(), false);
                    return 1;
                })
                    .then(Commands.argument("半径", IntegerArgumentType.integer(4, 128)).executes(ctx -> {
                        PsConfig.setGlow(true, IntegerArgumentType.getInteger(ctx, "半径"));
                        ctx.getSource().sendSuccess(() -> status(), false);
                        return 1;
                    })));
        }
    }

    private static Component status() {
        return PsConfig.glowEnabled()
            ? Component.literal("掉落物名字: 开 (半径 " + PsConfig.glowRadius() + " 格)").withStyle(ChatFormatting.GREEN)
            : Component.literal("掉落物名字: 关").withStyle(ChatFormatting.YELLOW);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        BlockHighlights.draw(event.getPoseStack(), event.getCamera().getPosition());
        if (!PsConfig.glowEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Camera camera = event.getCamera();
        Vec3 cam = camera.getPosition();
        float pt = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double radius = PsConfig.glowRadius();
        double radiusSq = radius * radius;

        PoseStack pose = event.getPoseStack();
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
