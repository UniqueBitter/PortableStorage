package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;

/**
 * 服务端 → 客户端: /god 六项的当前状态, 给左下角那个提示用。
 * <p>
 * 用位掩码而不是六个 boolean: 以后再加模式不用动协议。位序就是
 * {@code PlayerStorage.GOD_*} 那几个常量。
 *
 * @param mask       bit i = 第 i 项开着
 * @param auraRadius 范围击杀的半径, 提示里要显示
 */
public record GodStateMsg(int mask, int auraRadius) {

    public static void encode(GodStateMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.mask);
        buf.writeVarInt(msg.auraRadius);
    }

    public static GodStateMsg decode(FriendlyByteBuf buf) {
        return new GodStateMsg(buf.readVarInt(), buf.readVarInt());
    }

    public boolean on(int mode) {
        return (mask & (1 << mode)) != 0;
    }
}
