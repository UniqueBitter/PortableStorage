// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;

/** 客户端 → 服务端: 中键切换某个背包格的锁定状态。 */
public record LockSlotMsg(int slot) {

    public static void encode(LockSlotMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.slot);
    }

    public static LockSlotMsg decode(FriendlyByteBuf buf) {
        return new LockSlotMsg(buf.readVarInt());
    }
}
