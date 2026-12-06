// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;

/** 仓库删除请求独立注册，让新版客户端能识别服务端是否支持删除。 */
public record StorageDeleteMsg(int containerId, long id, long observedCount, long amount) {

    public static final ResourceLocation CHANNEL = new ResourceLocation(PortableStorage.MODID, "storage_delete");

    public void encode(FriendlyByteBuf buf) {
        buf.writeVarInt(containerId);
        buf.writeVarLong(id);
        buf.writeVarLong(observedCount);
        buf.writeVarLong(amount);
    }

    private static StorageDeleteMsg decode(FriendlyByteBuf buf) {
        return new StorageDeleteMsg(buf.readVarInt(), buf.readVarLong(), buf.readVarLong(), buf.readVarLong());
    }

    public static void registerReceiver() {
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL, (server, player, handler, buf, sender) -> {
            StorageDeleteMsg msg = decode(buf);
            server.execute(() -> StorageService.deleteFromStorage(player, msg.containerId(), msg.id(),
                msg.observedCount(), msg.amount()));
        });
    }
}
