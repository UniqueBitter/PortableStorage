// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;

public interface ChestItemsAccessor {
    NonNullList<ItemStack> portablestorage$getStoredItems();
}
