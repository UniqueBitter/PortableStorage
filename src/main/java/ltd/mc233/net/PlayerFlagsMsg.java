// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.core.ClientFlags;

/**
 * 服务端 → 客户端: 同步那些"两端都得知道才生效"的开关。
 * 目前只有挖掘加速倍数 —— 破坏进度是两端各算一遍的, 倍数不一致就会打架。
 * 登录 / 重生 / 换维度 以及每次用指令切换时都会重发一遍。
 */
public record PlayerFlagsMsg(int mineSpeed) {

    public static void encode(PlayerFlagsMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.mineSpeed);
    }

    public static PlayerFlagsMsg decode(FriendlyByteBuf buf) {
        return new PlayerFlagsMsg(buf.readVarInt());
    }

    public static void handle(PlayerFlagsMsg msg, Supplier<NetworkEvent.Context> ctx) {
        // ClientFlags 是个普通的常量持有类, 不牵扯客户端专属类, 所以不用 DistExecutor 兜
        ctx.get().enqueueWork(() -> ClientFlags.mineSpeed = msg.mineSpeed);
        ctx.get().setPacketHandled(true);
    }
}
