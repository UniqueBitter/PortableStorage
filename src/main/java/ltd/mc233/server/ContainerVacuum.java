// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.Locale;

import ltd.mc233.core.StorageService;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.AbstractMinecartContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

final class ContainerVacuum {
    record Result(int containers, int stacks) {}

    private static final Direction[] SIDES = Direction.values();

    private ContainerVacuum() {}

    static Result collect(ServerPlayer player, int radius, String filter) {
        ServerLevel level = player.serverLevel();
        BlockPos center = player.blockPosition();
        String type = filter.trim().toLowerCase(Locale.ROOT);
        int radiusSquared = radius * radius;
        int containers = 0;
        int stacks = 0;
        for (int x = (center.getX() - radius) >> 4; x <= (center.getX() + radius) >> 4; x++) {
            for (int z = (center.getZ() - radius) >> 4; z <= (center.getZ() + radius) >> 4; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                // 这个集合同时包含已创建和等待实例化的方块实体。
                for (BlockPos pos : chunk.getBlockEntitiesPos()) {
                    if (pos.distSqr(center) > radiusSquared
                            || !matches(BuiltInRegistries.BLOCK.getKey(chunk.getBlockState(pos).getBlock()), type)) continue;
                    BlockEntity entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
                    if (!(entity instanceof Container container) || entity.isRemoved()) continue;
                    if (entity instanceof BaseContainerBlockEntity lockable && !lockable.canOpen(player)) continue;
                    if (entity instanceof RandomizableContainerBlockEntity loot) loot.unpackLootTable(player);
                    int moved = drain(player, container);
                    if (moved > 0) {
                        containers++;
                        stacks += moved;
                    }
                }
            }
        }

        for (Entity entity : level.getEntities(player, player.getBoundingBox().inflate(radius),
                e -> e instanceof AbstractMinecartContainer && e.isAlive() && e.distanceToSqr(player) <= radiusSquared)) {
            if (!matches(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()), type)) continue;
            AbstractMinecartContainer cart = (AbstractMinecartContainer) entity;
            cart.unpackChestVehicleLootTable(player);
            int moved = drain(player, cart);
            if (moved > 0) {
                containers++;
                stacks += moved;
            }
        }
        return new Result(containers, stacks);
    }

    private static boolean matches(ResourceLocation id, String filter) {
        return filter.isEmpty() || id != null && id.toString().contains(filter);
    }

    private static int drain(ServerPlayer player, Container container) {
        int moved = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty() || !canExtract(container, slot, stack)) continue;
            if (StorageService.deposit(player, stack) == null) continue;
            container.setItem(slot, ItemStack.EMPTY);
            moved++;
        }
        if (moved > 0) container.setChanged();
        return moved;
    }

    private static boolean canExtract(Container container, int slot, ItemStack stack) {
        if (!(container instanceof WorldlyContainer sided)) return true;
        for (Direction side : SIDES) {
            for (int exposed : sided.getSlotsForFace(side)) {
                if (exposed == slot && sided.canTakeItemThroughFace(slot, stack, side)) return true;
            }
        }
        return false;
    }
}
