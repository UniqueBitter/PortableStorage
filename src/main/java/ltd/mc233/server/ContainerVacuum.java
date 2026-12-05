// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.ForgeRegistries;

import ltd.mc233.compat.LootrCompat;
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

        // ===== 方块容器 =====
        for (int cx = centerX - chunkRadius; cx <= centerX + chunkRadius; cx++) {
            for (int cz = centerZ - chunkRadius; cz <= centerZ + chunkRadius; cz++) {
                // false = 没加载就别为了这条指令去生成区块
                ChunkAccess chunk = level.getChunk(cx, cz, ChunkStatus.FULL, false);
                if (!(chunk instanceof LevelChunk loaded)) continue;
                int[] r = drainChunk(player, level, loaded, center, radiusSq, needle);
                containers += r[0];
                stacks += r[1];
            }
        }

        // ===== 实体容器(箱子矿车 / 漏斗矿车 / 运输船 等) =====
        for (Entity entity : level
            .getEntities(
                (Entity) null,
                player.getBoundingBox().inflate(blockRadius),
                e -> isSweepableEntity(e) && e.distanceToSqr(player) <= radiusSq)) {
            if (needle != null && !entityIdOf(entity).contains(needle)) continue;
            int took = drainContainer(player, (Container) entity);
            if (took > 0) {
                containers++;
                stacks += took;
            }
        }

        if (stacks > 0) StorageService.data(player).setDirty();
        return new Result(containers, stacks);
    }

    /**
     * 扫一个区块里的容器方块, 返回 [掏空的容器数, 收到的组数]。
     * <p>
     * <b>不能</b>直接遍历 {@code chunk.getBlockEntities()} —— 1.20.1 的区块是"按需实例化"方块实体的:
     * 从磁盘读进来时它们只是挂在待创建列表里的一坨 NBT, 得有人问过 {@code getBlockEntity(pos)} 才真正建出来。
     * 而箱子不是每 tick 都跑的方块实体, 服务端很可能一直没建它 —— 于是那个 map 里压根没有它,
     * 表现就是"没碰过的箱子扫不到"(战利品箱尤其明显, 它天生就没人碰过)。
     * <p>
     * 所以改成扫方块状态: 先用调色板快速排掉整段没有方块实体的区段, 再对确实带方块实体的格子
     * 调 {@code level.getBlockEntity(pos)} —— 这一步会把待创建的实例化出来。
     */
    private static int[] drainChunk(ServerPlayer player, ServerLevel level, LevelChunk chunk, BlockPos center,
        double radiusSq, String needle) {
        int containers = 0;
        int stacks = 0;
        int minX = chunk.getPos().getMinBlockX();
        int minZ = chunk.getPos().getMinBlockZ();
        LevelChunkSection[] sections = chunk.getSections();

        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection section = sections[i];
            if (section.hasOnlyAir()) continue;
            // 调色板级的快速判断: 整段一个带方块实体的方块都没有就跳过, 省掉 4096 次逐格查询
            if (!section.maybeHas(BlockState::hasBlockEntity)) continue;
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));

            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        if (!section.getBlockState(x, y, z).hasBlockEntity()) continue;
                        BlockPos pos = new BlockPos(minX + x, baseY + y, minZ + z);
                        if (pos.distSqr(center) > radiusSq) continue;

                        BlockEntity be = level.getBlockEntity(pos); // 会把"待创建"的实例化出来
                        if (be == null || be.isRemoved()) continue;
                        if (needle != null && !blockIdOf(be).contains(needle)) continue;

                        int took = drain(player, be);
                        if (took > 0) {
                            containers++;
                            stacks += took;
                        }
                    }
                }
            }
        }
        return new int[] { containers, stacks };
    }

    /**
     * 哪些实体算"容器"。
     * <p>
     * 刻意<b>只</b>认实现了 {@link Container} 的实体(箱子矿车、漏斗矿车、运输船), 而不是像方块那样
     * 去查物品处理能力 —— Forge 给所有生物都挂了一份指向<b>装备栏</b>的物品处理能力,
     * 照着查会把僵尸身上的盔甲、甚至别的玩家的装备一并扒下来。
     */
    private static boolean isSweepableEntity(Entity entity) {
        return entity.isAlive() && entity instanceof Container && !(entity instanceof LivingEntity);
    }

    private static String blockIdOf(BlockEntity be) {
        return String.valueOf(ForgeRegistries.BLOCKS.getKey(be.getBlockState().getBlock())).toLowerCase();
    }

    private static String entityIdOf(Entity entity) {
        return String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(entity.getType())).toLowerCase();
    }

    /** 掏空一个方块实体, 返回收走的组数。 */
    private static int drain(ServerPlayer player, BlockEntity be) {
        // Lootr 的战利品箱要先"开箱"才有东西: 它每个玩家一份、亲手打开才生成,
        // 没开过的箱子按普通容器读就是空的。交给 LootrCompat 现场生成这名玩家那一份。
        if (LootrCompat.isLootChest(be)) {
            List<ItemStack> loot = LootrCompat.takeLoot(player, be);
            for (ItemStack stack : loot) StorageService.deposit(player, stack);
            if (!loot.isEmpty()) return loot.size();
            // 空表 = 他已经开过这个箱子, 剩下的东西在 Lootr 自己的存档里, 落到下面按普通容器处理
        }

        // 优先走 Forge 的物品处理能力: 模组容器基本都实现它, 而且它自带"这一格允不允许取出"的规则
        // (比如熔炉的燃料格、机器的输入格会拒绝), 照着来才不会把正在跑的机器掏停。
        List<IItemHandler> handlers = handlersOf(be);
        if (!handlers.isEmpty()) {
            int moved = 0;
            for (IItemHandler handler : handlers) moved += drainHandler(player, handler);
            return moved;
        }
        // 没实现能力的老式容器退回直接读写
        if (be instanceof Container container) return drainContainer(player, container);
        return 0;
    }

    /**
     * 取出这个方块实体暴露的所有物品处理器。
     * <p>
     * 不能只查"无指定面"那一份 —— 大量模组机器<b>只对特定面</b>暴露接口, 不指定面时返回空,
     * 只查一次会把它们整个漏掉。所以六个面挨个问一遍; 很多方块六面返回的是同一个对象,
     * 按引用去重即可, 免得同一个箱子被掏两遍(第二遍虽然是空的, 但白跑)。
     */
    private static List<IItemHandler> handlersOf(BlockEntity be) {
        List<IItemHandler> out = new ArrayList<>();
        addHandler(out, be.getCapability(ForgeCapabilities.ITEM_HANDLER).resolve().orElse(null));
        for (Direction side : Direction.values()) {
            addHandler(out, be.getCapability(ForgeCapabilities.ITEM_HANDLER, side).resolve().orElse(null));
        }
        return out;
    }

    private static void addHandler(List<IItemHandler> out, IItemHandler handler) {
        if (handler == null) return;
        for (IItemHandler seen : out) {
            if (seen == handler) return; // 按引用去重
        }
        out.add(handler);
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

    /** 快捷键入口: 按默认参数(加载范围内全部容器)收一遍, 顺手刷新界面并给条反馈。 */
    public static void runFromKey(ServerPlayer player) {
        Result r = run(player, 0, null);
        StorageService.refresh(player);
        if (r.stacks() > 0) {
            player.sendSystemMessage(
                Component.literal("已从 " + r.containers() + " 个容器收走 " + r.stacks() + " 组物品")
                    .withStyle(ChatFormatting.GREEN));
        }
    }

    /** 给指令做补全用的几个常见容器关键字。 */
    public static List<String> commonFilters() {
        return List.of("chest", "barrel", "shulker", "hopper", "furnace", "dispenser", "dropper", "crate");
    }
}
