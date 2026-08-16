package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.core.ClientFlags;

/**
 * 服务端 → 客户端: 同步那些"两端都得知道才生效"的开关。
 * 目前只有挖掘档位。登录 / 重生 / 换维度 以及每次用指令切换时都会重发一遍。
 */
public record PlayerFlagsMsg(int breakMode) {

    public static void encode(PlayerFlagsMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.breakMode);
    }

    public static PlayerFlagsMsg decode(FriendlyByteBuf buf) {
        return new PlayerFlagsMsg(buf.readVarInt());
    }

    public static void handle(PlayerFlagsMsg msg, Supplier<NetworkEvent.Context> ctx) {
        // ClientFlags 是个普通的常量持有类, 不牵扯客户端专属类, 所以不用 DistExecutor 兜
        ctx.get().enqueueWork(() -> ClientFlags.breakMode = msg.breakMode);
        ctx.get().setPacketHandled(true);
    }
}
