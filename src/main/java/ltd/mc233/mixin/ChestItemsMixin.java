// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.client.ChestItemsAccessor;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(ChestBlockEntity.class)
abstract class ChestItemsMixin implements ChestItemsAccessor {
    @Shadow(aliases = "f_59073_", remap = false) private NonNullList<ItemStack> items;
    public NonNullList<ItemStack> portablestorage$getStoredItems() { return items; }
}
