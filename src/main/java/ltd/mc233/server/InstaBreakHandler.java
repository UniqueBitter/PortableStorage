package ltd.mc233.server;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.core.ClientFlags;
import ltd.mc233.core.StorageService;
import ltd.mc233.net.PlayerFlagsMsg;
import ltd.mc233.net.PsNetwork;

/**
 * /instabreak 秒破方块。
 * <p>
 * 破坏进度是<b>客户端和服务端各算一遍</b>的: 客户端累积到 100% 才发"我挖完了", 服务端再用自己那份
 * 进度验一遍(不到 70% 就驳回、把方块发回来)。所以这个开关必须两端都生效 ——
 * 服务端读存档里的状态, 客户端读 {@link ClientFlags}(由服务端下发同步)。
 * <p>
 * 基岩这类硬度为 -1 的方块仍然挖不动: 原版在算进度时对它们直接返回 0, 跟挖掘速度多快无关。
 */
public final class InstaBreakHandler {

    private InstaBreakHandler() {}

    /** 开关状态: 服务端读存档, 客户端读服务端下发的镜像。 */
    private static boolean isOn(Player player) {
        return (player instanceof ServerPlayer sp) ? StorageService.storage(sp).instaBreak() : ClientFlags.instaBreak;
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        if (isOn(event.getEntity())) event.setNewSpeed(Float.MAX_VALUE);
    }

    /**
     * 让秒破出来的方块照常掉落。
     * <p>
     * 挖得快和掉不掉东西是<b>两回事</b>: 原版另有一道"手里这件算不算对的工具"的判定
     * (isCorrectToolForDrops), 空手挖石头、木镐挖铁矿都过不了这道, 于是挖碎了什么也不掉。
     * 只提速不管这个, 就成了"秒破 + 白挖"。这里直接判定为可收获。
     */
    @SubscribeEvent
    public static void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        if (isOn(event.getEntity())) event.setCanHarvest(true);
    }

    // ===== 状态同步 =====
    // 客户端那份是内存里的镜像, 断线就没了; 这几个时机各补发一次, 保证重连/重生/换维度后还在。

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        sync(event.getEntity());
    }

    @SubscribeEvent
    public static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        sync(event.getEntity());
    }

    public static void sync(Player player) {
        if (!(player instanceof ServerPlayer sp)) return;
        PsNetwork.toPlayer(sp, new PlayerFlagsMsg(StorageService.storage(sp).instaBreak()));
    }
}
