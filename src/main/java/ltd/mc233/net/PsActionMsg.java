// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;

/** 客户端 → 服务端的无参动作(开界面 / 一键收纳 / 切磁铁档 / 切自动补货)。 */
public record PsActionMsg(int op) {

    public static final int OPEN = 0;
    public static final int DEPOSIT_ALL = 1;
    public static final int CYCLE_MAGNET = 2;
    public static final int TOGGLE_RESTOCK = 3;

    public static void encode(PsActionMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.op);
    }

    public static PsActionMsg decode(FriendlyByteBuf buf) {
        return new PsActionMsg(buf.readVarInt());
    }
}
