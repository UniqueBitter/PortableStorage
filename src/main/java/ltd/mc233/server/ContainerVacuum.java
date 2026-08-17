package ltd.mc233.server;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import ltd.mc233.core.StorageService;

/**
 * /vacuum: 把附近容器里的物品一股脑收进随身仓库。
 * <p>
 * 按<b>区块</b>扫而不是按方块扫 —— 半径 128 格就是 33×33 个区块, 挨个方块试探是几百万次;
 * 而每个区块自己就存着一份"我有哪些方块实体"的表, 直接拿来遍历, 数量级差着十万倍。
 */
public final class ContainerVacuum {

    private ContainerVacuum() {}

    /** 收取结果: 掏空了几个容器、拿到几组物品。 */
    public record Result(int containers, int stacks) {}

    /**
     * @param radius 半径(格); &lt;=0 表示"服务端加载范围内的全部"
     * @param filter 容器类型过滤: 拿方块 id 做不区分大小写的子串匹配(如 chest 能同时命中
     *               minecraft:chest、minecraft:trapped_chest 和各种模组箱子); null/空 = 不过滤
     */
    public static Result run(ServerPlayer player, int radius, String filter) {
        ServerLevel level = player.serverLevel();
        int blockRadius = radius > 0 ? Math.min(radius, 256)
            : player.server.getPlayerList().getSimulationDistance() * 16;

        BlockPos center = player.blockPosition();
        int chunkRadius = (blockRadius >> 4) + 1;
        int centerX = center.getX() >> 4;
        int centerZ = center.getZ() >> 4;
        double radiusSq = (double) blockRadius * blockRadius;
        String needle = (filter == null || filter.isBlank()) ? null : filter.toLowerCase();

        int containers = 0;
        int stacks = 0;

        for (int cx = centerX - chunkRadius; cx <= centerX + chunkRadius; cx++) {
            for (int cz = centerZ - chunkRadius; cz <= centerZ + chunkRadius; cz++) {
                // false = 没加载就别为了这条指令去生成区块
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (!(chunk instanceof LevelChunk loaded)) continue;

                // 复制一份再遍历: 掏空容器可能触发方块实体变化, 边遍历边改会炸
                for (BlockEntity be : new ArrayList<>(loaded.getBlockEntities().values())) {
                    if (be.isRemoved()) continue;
                    if (be.getBlockPos().distSqr(center) > radiusSq) continue;
                    if (needle != null && !blockIdOf(be).contains(needle)) continue;

                    int took = drain(player, be);
                    if (took > 0) {
                        containers++;
                        stacks += took;
                    }
                }
            }
        }

        if (stacks > 0) StorageService.data(player).setDirty();
        return new Result(containers, stacks);
    }

    private static String blockIdOf(BlockEntity be) {
        return String.valueOf(ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock())).toLowerCase();
    }

    /** 掏空一个方块实体, 返回收走的组数。 */
    private static int drain(ServerPlayer player, BlockEntity be) {
        // 优先走 Forge 的物品处理能力: 模组容器基本都实现它, 而且它自带"这一格允不允许取出"的规则
        // (比如熔炉的燃料格从某些面是取不走的), 照着来才不会破坏方块本身的逻辑。
        IItemHandler handler = be.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null);
        if (handler != null) return drainHandler(player, handler);
        // 没实现能力的老式容器(原版部分方块实体)退回直接读写
        if (be instanceof Container container) return drainContainer(player, container);
        return 0;
    }

    private static int drainHandler(ServerPlayer player, IItemHandler handler) {
        int moved = 0;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) continue;
            ItemStack taken = handler.extractItem(slot, stack.getCount(), false);
            if (taken.isEmpty()) continue; // 这一格不让取, 尊重它
            StorageService.deposit(player, taken);
            moved++;
        }
        return moved;
    }

    private static int drainContainer(ServerPlayer player, Container container) {
        int moved = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) continue;
            StorageService.deposit(player, stack);
            container.setItem(slot, ItemStack.EMPTY);
            moved++;
        }
        if (moved > 0) container.setChanged();
        return moved;
    }

    /** 给指令做补全用的几个常见容器关键字。 */
    public static List<String> commonFilters() {
        return List.of("chest", "barrel", "shulker", "hopper", "furnace", "dispenser", "dropper", "crate");
    }
}
