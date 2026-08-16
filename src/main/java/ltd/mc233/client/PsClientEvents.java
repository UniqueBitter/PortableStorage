package ltd.mc233.client;

import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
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
        if (mc.player == null || mc.screen != null) return;

        while (PsClient.OPEN.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.OPEN));
        while (PsClient.MAGNET.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.CYCLE_MAGNET));
        while (PsClient.DEPOSIT_ALL.consumeClick()) PsNetwork.toServer(new PsActionMsg(PsActionMsg.DEPOSIT_ALL));
    }

    /**
     * /glow 是纯客户端显示效果, 所以注册成客户端指令 —— 单人和联机都能用,
     * 也不需要服务端装本 mod。
     */
    @SubscribeEvent
    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher()
            .register(
                Commands.literal("glow").executes(ctx -> {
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

    private static Component status() {
        return PsConfig.glowEnabled()
            ? Component.literal("掉落物名字: 开 (半径 " + PsConfig.glowRadius() + " 格)").withStyle(ChatFormatting.GREEN)
            : Component.literal("掉落物名字: 关").withStyle(ChatFormatting.YELLOW);
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        try {
            ItemGlowRenderer.render(event);
        } catch (Throwable t) {
            ItemGlowRenderer.reportOnce(t);
        }
    }
}
