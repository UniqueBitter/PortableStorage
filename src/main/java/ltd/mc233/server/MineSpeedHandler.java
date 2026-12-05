// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.core.ClientFlags;
import ltd.mc233.core.StorageService;
import ltd.mc233.net.PlayerFlagsMsg;
import ltd.mc233.net.PsNetwork;

/**
 * /minespeed 挖掘加速: 把挖掘速度乘上一个倍数, 并且空手也能挖出掉落物。
 * <p>
 * <b>为什么是倍速而不是"瞬破"</b> —— 试过瞬破, 在原版机制下做不干净:
 * 客户端和服务端都会在收到同一个 START_DESTROY_BLOCK 包时判"进度≥1 就当场拆掉",
 * 而按住鼠标扫到新方块时客户端照样会发这个包, 于是一次点击拆一串, 拦不住;
 * 反过来只压服务端的进度, 客户端瞬间挖穿走的是"不发 STOP 包"的路径, 服务端一直在等 STOP,
 * 结果方块永远拆不掉、回弹。两边要求互相打架, 只能取其一。
 * <p>
 * 倍速就没有这些毛病: 单 tick 进度始终不到 1, 从头到尾走原版那条普通路径, 两端算法完全一致。
 * 硬方块和软方块的手感差异也保留着 —— 只是整体快了。
 */
public final class MineSpeedHandler {

    private MineSpeedHandler() {}

    public static final int DEFAULT_MULTIPLIER = 5;

    /** 原版算破坏进度时的除数(可收获的方块取 30)。我们强制判定为可收获, 所以恒取 30。 */
    private static final float HARVEST_DIVISOR = 30.0F;
    /**
     * 单 tick 破坏进度的上限。<b>必须小于 1</b>: 一旦到 1, 原版就会走 startDestroyBlock 里
     * "当场拆掉"的分支, 那条路径不设冷却, 按住鼠标扫过去会一路连拆。
     * 0.95 等于"最快 2 tick 一块", 再叠倍数也不会失控。
     */
    private static final float MAX_PROGRESS_PER_TICK = 0.95F;

    /** 当前倍数; 0 = 关。服务端读存档, 客户端读服务端下发的镜像。 */
    private static int multiplierOf(Player player) {
        if (player instanceof ServerPlayer sp) {
            var storage = StorageService.storage(sp);
            return storage.mineSpeedOn() ? storage.mineSpeed() : 0;
        }
        return ClientFlags.mineSpeed;
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        int multiplier = multiplierOf(event.getEntity());
        if (multiplier <= 0) return;

        float boosted = event.getOriginalSpeed() * multiplier;

        // 封顶到"单 tick 进度不超过 0.95"。原版: 进度 = 速度 / 硬度 / 除数, 反推出速度上限。
        BlockPos pos = event.getPosition().orElse(null);
        if (pos != null) {
            float hardness = event.getState().getDestroySpeed(event.getEntity().level(), pos);
            // 硬度 <=0 的方块(草/基岩)不用管: 前者本来就一碰就碎, 后者多快都挖不动
            if (hardness > 0) {
                boosted = Math.min(boosted, hardness * HARVEST_DIVISOR * MAX_PROGRESS_PER_TICK);
            }
        }
        event.setNewSpeed(boosted);
    }

    /**
     * 让挖出来的方块照常掉落。
     * <p>
     * 挖得快和掉不掉东西是<b>两回事</b>: 原版另有一道"手里这件算不算对的工具"的判定
     * (isCorrectToolForDrops), 空手挖石头、木镐挖铁矿都过不了这道, 于是挖碎了什么也不掉。
     * 只提速不管这个, 就成了"挖得飞快 + 白挖"。这里直接判定为可收获。
     */
    @SubscribeEvent
    public static void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        if (multiplierOf(event.getEntity()) > 0) event.setCanHarvest(true);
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
        PsNetwork.toPlayer(sp, new PlayerFlagsMsg(multiplierOf(sp)));
    }

    public static String label(boolean on, int multiplier) {
        return on ? multiplier + " 倍" : "关";
    }
}
