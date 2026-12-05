// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;

/** 服务端 → 客户端: 磁铁档位变了, 在动作栏上给个提示。 */
public record MagnetModeMsg(int mode) {

    public static void encode(MagnetModeMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.mode);
    }

    public static MagnetModeMsg decode(FriendlyByteBuf buf) {
        return new MagnetModeMsg(buf.readVarInt());
    }
}
