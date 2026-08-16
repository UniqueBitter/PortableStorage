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
    /** 秒破, 但连拆有冷却 —— 盯着哪块哪块瞬间没, 按住不会一路往里钻。 */
    public static final int FAST = 1;
    /** 秒破且不限速 —— 按住扫过去一片片拆, 拆房子用。 */
    public static final int INSTANT = 2;

    /**
     * FAST 档按住不放时两次破坏之间的间隔(tick)。5 = 原版创造模式的 destroyDelay, 每秒 4 个。
     * <p>
     * 创造模式的手感由两条规则合成, 这里照抄:
     * <ol>
     * <li><b>每次新按下鼠标都是瞬破</b> —— 创造的 startDestroyBlock 直接拆掉, 不看任何冷却;
     * <li><b>只有按住不放才限速</b> —— 冷却只拦 continueDestroyBlock 那条路。
     * </ol>
     * 少了第 1 条就会"有时秒有时不秒", 手感发飘; 少了第 2 条按住鼠标就一路往里钻。
     */
    private static final long FAST_COOLDOWN_TICKS = 5;

    // 冷却只在客户端算(见 onBreakSpeed 的注释), 所以这两个字段在专用服务端上永远不会被碰。
    private static BlockPos lastBrokenPos;
    private static long lastBrokenTick = Long.MIN_VALUE;

    /**
     * 每次<b>新按下</b>鼠标左键就清掉冷却, 于是这一下必定瞬破 —— 对齐创造模式:
     * 它的冷却只拦"按住"的那条路径, 拦不到点击。
     */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (!event.getEntity().level().isClientSide) return;
        if (event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START) {
            lastBrokenTick = Long.MIN_VALUE;
            lastBrokenPos = null;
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

        BlockPos pos = event.getPosition().orElse(null);
        long now = player.level().getGameTime();

        // 还盯着上一次那格(比如刚点下去还没破) → 照常给满速, 别被自己的冷却卡住
        if (pos != null && pos.equals(lastBrokenPos)) {
            event.setNewSpeed(Float.MAX_VALUE);
            return;
        }
        // 换了一格但冷却没过 → 把速度压成 0, 而不是"不管它"。
        // 压成 0 的关键在于破坏进度一点都不涨, 于是这几 tick 里方块<b>不会出现裂纹</b> ——
        // 创造模式就是这样: 要么整块没了, 要么什么都没发生, 从不显示挖到一半。
        if (now - lastBrokenTick < FAST_COOLDOWN_TICKS) {
            event.setNewSpeed(0.0F);
            return;
        }

        lastBrokenPos = pos;
        lastBrokenTick = now;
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
            case FAST -> "秒破 (每秒最多 4 个, 按住不会往里钻)";
            case INSTANT -> "秒破·不限速 (按住可连拆一片)";
            default -> "关";
        };
    }
}
