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
 * /instabreak 快速挖掘, 分两档。
 * <p>
 * 破坏进度是<b>客户端和服务端各算一遍</b>的: 客户端累积到 100% 才发"我挖完了", 服务端再用自己那份
 * 进度验一遍(不到 70% 就驳回、把方块发回来)。所以档位必须两端都生效 ——
 * 服务端读存档里的状态, 客户端读 {@link ClientFlags}(由服务端下发同步)。
 * <p>
 * 基岩这类硬度为 -1 的方块任何档位都挖不动: 原版在算进度时对它们直接返回 0, 跟挖掘速度多快无关。
 */
public final class InstaBreakHandler {

    private InstaBreakHandler() {}

    public static final int OFF = 0;
    /** 快速: 受控, 约创造模式速度。 */
    public static final int FAST = 1;
    /** 瞬破: 一 tick 一个, 按住扫过去连拆一片。 */
    public static final int INSTANT = 2;

    /** 原版算破坏进度时的除数(能收获的方块是 30)。我们强制判定为可收获, 所以恒取 30。 */
    private static final float HARVEST_DIVISOR = 30.0F;
    /**
     * 快速档每 tick 涨多少破坏进度。<b>必须小于 1</b>, 这正是两档的分界 ——
     * 原版有两条路径: 进度一 tick 就 ≥1 会走 startDestroyBlock 那条, 它<b>不设冷却</b>,
     * 按住鼠标扫过去每 tick 拆一个(20 个/秒); 不到 1 才走 continueDestroyBlock,
     * 破坏完会设 5 tick 冷却。取 0.9 = 2 tick 挖穿 + 5 tick 冷却 ≈ 0.35 秒一个, 和创造模式差不多。
     */
    private static final float FAST_PROGRESS_PER_TICK = 0.9F;

    /** 当前档位: 服务端读存档, 客户端读服务端下发的镜像。 */
    private static int modeOf(Player player) {
        return (player instanceof ServerPlayer sp) ? StorageService.storage(sp).breakMode() : ClientFlags.breakMode;
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        int mode = modeOf(event.getEntity());
        if (mode == OFF) return;

        if (mode == INSTANT) {
            event.setNewSpeed(Float.MAX_VALUE);
            return;
        }

        BlockPos pos = event.getPosition().orElse(null);
        if (pos == null) return;
        float hardness = event.getState().getDestroySpeed(event.getEntity().level(), pos);
        // 0 = 本来就一碰就碎(草之类), -1 = 打死也挖不动(基岩), 两种都不用我们插手
        if (hardness <= 0) return;
        // 原版: 进度 = 挖掘速度 / 硬度 / 除数。反推出想要的速度。
        event.setNewSpeed(hardness * HARVEST_DIVISOR * FAST_PROGRESS_PER_TICK);
    }

    /**
     * 让快速挖出来的方块照常掉落。
     * <p>
     * 挖得快和掉不掉东西是<b>两回事</b>: 原版另有一道"手里这件算不算对的工具"的判定
     * (isCorrectToolForDrops), 空手挖石头、木镐挖铁矿都过不了这道, 于是挖碎了什么也不掉。
     * 只提速不管这个, 就成了"秒破 + 白挖"。这里直接判定为可收获。
     */
    @SubscribeEvent
    public static void onHarvestCheck(PlayerEvent.HarvestCheck event) {
        if (modeOf(event.getEntity()) != OFF) event.setCanHarvest(true);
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
        PsNetwork.toPlayer(sp, new PlayerFlagsMsg(StorageService.storage(sp).breakMode()));
    }

    public static String label(int mode) {
        return switch (mode) {
            case FAST -> "快速 (受控, 约创造模式速度)";
            case INSTANT -> "瞬破 (无冷却, 按住可连拆一片)";
            default -> "关";
        };
    }
}
