package ltd.mc233.server;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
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
    /** 秒破, 一次点击只破一个 —— 按住不放也不会拆第二块。 */
    public static final int FAST = 1;
    /** 秒破且不限速 —— 按住扫过去一片片拆, 拆房子用。 */
    public static final int INSTANT = 2;

    // FAST 档的"一次点击 = 一个方块"是这么实现的: 按下鼠标时上膛(armed), 允许破坏的那一格
    // 由第一次查询锁定; 一旦准星换到别的格, 这次点击的额度就用完, 直到松手重新按下。
    // 这两个字段只在客户端用(见 onBreakSpeed 的注释), 专用服务端上永远不会被碰。
    private static boolean armed;
    private static BlockPos armedPos;

    /** 每次<b>新按下</b>鼠标左键就上膛。按住不放不会重新上膛, 所以拆不了第二块。 */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getEntity().level().isClientSide) return;
        if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            armed = true;
            armedPos = null; // 具体哪一格等第一次查询挖掘速度时再锁
        }
    }

    /** 当前档位: 服务端读存档, 客户端读服务端下发的镜像。 */
    private static int modeOf(Player player) {
        return (player instanceof ServerPlayer sp) ? StorageService.storage(sp).breakMode() : ClientFlags.breakMode;
    }

    @SubscribeEvent
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        Player player = event.getEntity();

        if (player instanceof ServerPlayer sp) {
            // 服务端一律给满速, 它只负责"别驳回客户端"。
            // 冷却<b>不能</b>放在这边: 服务端验收时算的是 进度 × 已挖 tick 数 ≥ 0.7, 一旦两端的冷却
            // 窗口被网络延迟错开, 它就会判定没挖够、把方块发回来 —— 表现为破了又长回来。
            // 真正的节奏由客户端把控(下面), 反正这是个 OP 指令, 服务端宽松没关系。
            if (StorageService.storage(sp).breakMode() != OFF) event.setNewSpeed(Float.MAX_VALUE);
            return;
        }

        int mode = ClientFlags.breakMode;
        if (mode == OFF) return;
        if (mode == INSTANT) { // 不限速: 想拆一片就是要这个
            event.setNewSpeed(Float.MAX_VALUE);
            return;
        }

        // 速度压成 0 而不是"不管它": 进度一点都不涨, 方块就<b>不会出现裂纹</b>。
        // 要么整块瞬间没了, 要么什么都没发生, 中间不留半截 —— 这也是创造模式的观感。
        if (!armed) {
            event.setNewSpeed(0.0F);
            return;
        }

        BlockPos pos = event.getPosition().orElse(null);
        if (armedPos == null) armedPos = pos; // 这次点击认准这一格
        if (pos != null && !pos.equals(armedPos)) {
            armed = false; // 准星挪开了 → 这次点击的额度用完, 松手重按才能再拆一块
            event.setNewSpeed(0.0F);
            return;
        }
        event.setNewSpeed(Float.MAX_VALUE);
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
            case FAST -> "秒破 (点一下破一个, 按住不会连拆)";
            case INSTANT -> "秒破·连拆 (按住不放可拆一片)";
            default -> "关";
        };
    }
}
