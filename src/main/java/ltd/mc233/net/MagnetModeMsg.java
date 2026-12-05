// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** 服务端 → 客户端: 磁铁档位变了, 在动作栏上给个提示。 */
public record MagnetModeMsg(int mode) {

    public static void encode(MagnetModeMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.mode);
    }

    public static MagnetModeMsg decode(FriendlyByteBuf buf) {
        return new MagnetModeMsg(buf.readVarInt());
    }

    public static void handle(MagnetModeMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get()
            .enqueueWork(
                () -> DistExecutor
                    .unsafeRunWhenOn(Dist.CLIENT, () -> () -> ltd.mc233.client.ClientPageState.onMagnetMode(msg.mode)));
        ctx.get().setPacketHandled(true);
    }
}
