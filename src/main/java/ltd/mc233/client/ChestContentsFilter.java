// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import ltd.mc233.mixin.ChestItemsAccessor;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

final class ChestContentsFilter {
    private static final int REFRESH_TICKS = 5;
    private Set<BlockPos> nonEmpty = Set.of();
    private CompletableFuture<Set<BlockPos>> pending;
    private int cooldown;

    boolean contains(BlockPos pos) {
        return nonEmpty.contains(pos);
    }

    void reset() {
        if (pending != null) pending.cancel(false);
        pending = null;
        nonEmpty = Set.of();
        cooldown = 0;
    }

    boolean update(IntegratedServer server, ResourceKey<Level> dimension, UUID playerId, int radius) {
        boolean changed = false;
        if (pending != null && pending.isDone()) {
            if (!pending.isCompletedExceptionally()) {
                Set<BlockPos> result = pending.join();
                changed = !nonEmpty.equals(result);
                nonEmpty = result;
            }
            pending = null;
        }
        if (pending == null && cooldown <= 0) {
            pending = server.submit(() -> collectChests(server, dimension, playerId, radius + 2));
            cooldown = REFRESH_TICKS;
        }
        if (cooldown > 0) cooldown--;
        return changed;
    }

    private static Set<BlockPos> collectChests(IntegratedServer server, ResourceKey<Level> dimension, UUID playerId,
            int radius) {
        ServerLevel level = server.getLevel(dimension);
        ServerPlayer player = server.getPlayerList().getPlayer(playerId);
        if (level == null || player == null || player.serverLevel() != level) return Set.of();

        Set<BlockPos> found = new HashSet<>();
        BlockPos center = player.blockPosition();
        boolean enderHasItems = !player.getEnderChestInventory().isEmpty();
        int minX = (center.getX() - radius) >> 4;
        int maxX = (center.getX() + radius) >> 4;
        int minZ = (center.getZ() - radius) >> 4;
        int maxZ = (center.getZ() + radius) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockPos pos : chunk.getBlockEntitiesPos()) {
                    var block = chunk.getBlockState(pos).getBlock();
                    if (!(block instanceof net.minecraft.world.level.block.ChestBlock)
                            && block != net.minecraft.world.level.block.Blocks.ENDER_CHEST) continue;
                    BlockEntity entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
                    if (entity == null) continue;
                    if (!entity.isRemoved() && pos.distSqr(center) <= radius * radius && hasItems(entity, enderHasItems)) {
                        found.add(pos.immutable());
                    }
                }
            }
        }
        return found;
    }

    private static boolean hasItems(BlockEntity entity, boolean enderHasItems) {
        if (entity instanceof EnderChestBlockEntity) return enderHasItems;
        if (!(entity instanceof ChestBlockEntity)) return false;
        // 箱子的 isEmpty() 会生成战利品。这里只读取已经放进格子的物品。
        for (var stack : ((ChestItemsAccessor) entity).portablestorage$getStoredItems()) {
            if (!stack.isEmpty()) return true;
        }
        return false;
    }
}
