// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;

/**
 * 客户端 → 服务端: 中键取方块时背包里没有, 请求从随身仓库里掏一组到快捷栏。
 * <p>
 * 背包里<b>有</b>的情况不会发这个包 —— 那种原版自己就会处理(把它换到快捷栏), 不用我们插手。
 */
public record PickFromStorageMsg(ItemStack wanted) {

    public static void encode(PickFromStorageMsg msg, FriendlyByteBuf buf) {
        Bufs.writeProto(buf, msg.wanted);
    }

    public static PickFromStorageMsg decode(FriendlyByteBuf buf) {
        return new PickFromStorageMsg(Bufs.readProto(buf));
    }
}
