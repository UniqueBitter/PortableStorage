// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.core.StorageService;

/** 客户端 → 服务端的无参动作(开界面 / 一键收纳 / 切磁铁档 / 切自动补货)。 */
public record PsActionMsg(int op) {

    public static final int OPEN = 0;
    public static final int DEPOSIT_ALL = 1;
    public static final int CYCLE_MAGNET = 2;
    public static final int TOGGLE_RESTOCK = 3;
    public static final int VACUUM = 4;

    public static void encode(PsActionMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.op);
    }

    public static PsActionMsg decode(FriendlyByteBuf buf) {
        return new PsActionMsg(buf.readVarInt());
    }

    public static void handle(PsActionMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            switch (msg.op) {
                case OPEN -> StorageService.open(player);
                case DEPOSIT_ALL -> StorageService.quickDepositFromKey(player);
                case CYCLE_MAGNET -> StorageService.cycleMagnet(player);
                case TOGGLE_RESTOCK -> StorageService.toggleRestock(player);
                case VACUUM -> ltd.mc233.server.ContainerVacuum.runFromKey(player);
                default -> {}
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
