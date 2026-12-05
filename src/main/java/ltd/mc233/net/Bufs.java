// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** 读写辅助。 */
public final class Bufs {

    private Bufs() {}

    /**
     * 写一个"样板栈"(数量恒为 1, 只用于界面显示)。
     * <p>
     * 特意不用 {@code FriendlyByteBuf#writeItem}: 那个方法只对可损耗/自愿覆盖 NBT 的物品发送 NBT,
     * 于是"被改过名的石头"这类物品到了客户端就丢了自定义名与词条, 界面显示会和仓库里真正存的对不上。
     * 这里把 NBT 原样发过去。
     */
    public static void writeProto(FriendlyByteBuf buf, ItemStack stack) {
        buf.writeVarInt(Item.getId(stack.getItem()));
        buf.writeNbt(stack.getTag());
    }

    public static ItemStack readProto(FriendlyByteBuf buf) {
        ItemStack stack = new ItemStack(Item.byId(buf.readVarInt()), 1);
        CompoundTag tag = buf.readNbt();
        if (tag != null) stack.setTag(tag);
        return stack;
    }
}
