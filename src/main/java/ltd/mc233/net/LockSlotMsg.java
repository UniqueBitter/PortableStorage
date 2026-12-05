// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.core.StorageService;

/** 客户端 → 服务端: 中键切换某个背包格的锁定状态。 */
public record LockSlotMsg(int slot) {

    public static void encode(LockSlotMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.slot);
    }

    public static LockSlotMsg decode(FriendlyByteBuf buf) {
        return new LockSlotMsg(buf.readVarInt());
    }

    public static void handle(LockSlotMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            StorageService.toggleLock(player, msg.slot);
        });
        ctx.get().setPacketHandled(true);
    }
}
