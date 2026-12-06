// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
import ltd.mc233.net.PickFromStorageMsg;
import ltd.mc233.net.PsActionMsg;
import ltd.mc233.net.PsNetwork;

/** 客户端的运行期事件: 快捷键、/glow 指令、掉落物浮空名牌。 */
@Mod.EventBusSubscriber(modid = PortableStorage.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class PsClientEvents {

    private PsClientEvents() {}

    /**
     * 键盘只有客户端有, 所以按键检测只能在这; 检测到就发个包让服务端去干活。
     * 用 CLIENT_TICK 而不是 InputEvent.Key: 这样长按/连点的判定跟原版一致。
     */
    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        BlockHighlights.tick(mc);
        if (mc.player == null || mc.screen != null) return;

        while (PsClient.OPEN.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.OPEN));
        while (PsClient.MAGNET.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.CYCLE_MAGNET));
        while (PsClient.DEPOSIT_ALL.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.DEPOSIT_ALL));
        while (PsClient.VACUUM.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.VACUUM));

        // 中键取方块。这里用 isDown() 自己判上升沿, 而不是 consumeClick() ——
        // consumeClick 会把这一下吃掉, 原版就收不到、"背包里有就换到快捷栏"那套逻辑会失效。
        boolean pickDown = mc.options.keyPickItem.isDown();
        if (pickDown && !pickWasDown) tryPickFromStorage(mc);
        pickWasDown = pickDown;
    }

    private static boolean pickWasDown;

    /**
     * 中键指着一个方块时: 背包里没有, 就从随身仓库掏一组出来。
     * <p>
     * 背包里<b>有</b>的情况不插手 —— 那是原版自己的活(把它换到快捷栏), 我们再掺一脚只会打架。
     * 创造模式也不插手, 原版本来就直接给。
     */
    private static void tryPickFromStorage(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (mc.player.isCreative()) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || mc.hitResult.getType() != HitResult.Type.BLOCK) return;

        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;

        // 用原版那套"这个方块对应哪件物品"的规则, 台阶/作物/含水方块之类的特例才不会取错
        ItemStack wanted = state.getCloneItemStack(hit, mc.level, pos, mc.player);
        if (wanted.isEmpty()) return;
        if (mc.player.getInventory().findSlotMatchingItem(wanted) != -1) return; // 背包里有 → 交给原版

        PsNetwork.toServer(new PickFromStorageMsg(wanted));
    }

    /**
     * /glow 是纯客户端显示效果, 所以注册成客户端指令 —— 单人和联机都能用,
     * 也不需要服务端装本 mod。
     */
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
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        try {
            BlockHighlights.draw(event.getPoseStack(), event.getCamera().getPosition());
            ItemGlowRenderer.render(event);
        } catch (Throwable t) {
            ItemGlowRenderer.reportOnce(t);
        }
    }
}
