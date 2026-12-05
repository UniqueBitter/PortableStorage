// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.data;

import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 仓库里"一种物品"的身份。
 * <p>
 * 1.21 之后物品不再有 meta/NBT, 区分两个 ItemStack 是不是同一种只看 物品本身 + 数据组件差异(DataComponentPatch)。
 * 两者都自带正确的 equals/hashCode, 所以直接拿来当 HashMap 的键即可 —— 相当于老版本的 (item, meta, nbtHash) 三元组。
 */
public record StackKey(Item item, DataComponentPatch patch) {

    public static StackKey of(ItemStack stack) {
        return new StackKey(stack.getItem(), stack.getComponentsPatch());
    }
}
