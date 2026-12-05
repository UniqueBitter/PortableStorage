// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.data;

import org.jetbrains.annotations.Nullable;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 仓库里"一种物品"的身份 = 物品本身 + 它的 NBT。
 * <p>
 * 1.20.1 的 ItemStack 还是老式的 Item + damage + NBT(damage 已并入 NBT 里的耐久组件),
 * 判断两个栈是不是同一种就看 item 相同且 tag 相等。CompoundTag 自带 equals/hashCode,
 * 所以这个 record 直接能当 HashMap 的键。
 */
public record StackKey(Item item, @Nullable CompoundTag tag) {

    public static StackKey of(ItemStack stack) {
        CompoundTag t = stack.getTag();
        // 复制一份: 键必须是不可变的, 不能让外面改动某个 ItemStack 的 tag 顺带把键改了
        return new StackKey(stack.getItem(), t == null ? null : t.copy());
    }
}
