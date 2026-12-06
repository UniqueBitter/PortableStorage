// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import net.minecraft.world.item.ItemStack;

public final class Stacks {
    private Stacks() {}

    public static boolean same(ItemStack first, ItemStack second) {
        return first.getItem() == second.getItem() && ItemStack.tagMatches(first, second);
    }

    public static ItemStack count(ItemStack original, int count) {
        ItemStack copy = original.copy();
        copy.setCount(count);
        return copy;
    }
}
