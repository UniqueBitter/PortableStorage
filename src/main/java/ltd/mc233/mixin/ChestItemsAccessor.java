// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChestBlockEntity.class)
public interface ChestItemsAccessor {
    @Accessor("items")
    NonNullList<ItemStack> portablestorage$getStoredItems();
}
