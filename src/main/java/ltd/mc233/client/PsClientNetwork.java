// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import net.minecraft.network.FriendlyByteBuf;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import ltd.mc233.net.LockSlotMsg;
import ltd.mc233.net.MagnetModeMsg;
import ltd.mc233.net.PageResultMsg;
import ltd.mc233.net.PickFromStorageMsg;
import ltd.mc233.net.PsActionMsg;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.net.QueryPageMsg;
import ltd.mc233.net.StorageActionMsg;
import ltd.mc233.net.TabActionMsg;

/**
 * 网络层的客户端一半。
 * <p>
 * 和 {@link PsNetwork} 分开是<b>刻意的</b>: 这里碰 {@code ClientPlayNetworking} 与 {@code Minecraft},
 * 专用服务端上这些类不存在, 混在一个类里迟早会在服务端炸出 NoClassDefFoundError。
 */
public final class PsClientNetwork {

    private PsClientNetwork() {}

    /** 注册 S2C 收包。处理器同样在 netty 线程上跑, 所以当场解包、回主线程再动界面。 */
    public static void registerReceivers() {
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
            (handler, client) -> ltd.mc233.server.MiningSpeed.clientMultiplier = 0);
        ClientPlayNetworking.registerGlobalReceiver(PsNetwork.MINE_SPEED, (client, handler, buf, sender) -> {
            int multiplier = buf.readVarInt();
            client.execute(() -> ltd.mc233.server.MiningSpeed.clientMultiplier = multiplier);
        });
        ClientPlayNetworking.registerGlobalReceiver(PsNetwork.PAGE_RESULT, (client, handler, buf, sender) -> {
            PageResultMsg msg = PageResultMsg.decode(buf);
            client.execute(() -> ClientPageState.accept(msg));
        });
        ClientPlayNetworking.registerGlobalReceiver(PsNetwork.MAGNET_MODE, (client, handler, buf, sender) -> {
            MagnetModeMsg msg = MagnetModeMsg.decode(buf);
            client.execute(() -> ClientPageState.onMagnetMode(msg.mode()));
        });
    }

    // ===== 发包 =====

    public static void toServer(PsActionMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        PsActionMsg.encode(msg, buf);
        ClientPlayNetworking.send(PsNetwork.PS_ACTION, buf);
    }

    public static void toServer(QueryPageMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        QueryPageMsg.encode(msg, buf);
        ClientPlayNetworking.send(PsNetwork.QUERY_PAGE, buf);
    }

    public static void toServer(StorageActionMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        StorageActionMsg.encode(msg, buf);
        ClientPlayNetworking.send(PsNetwork.STORAGE_ACTION, buf);
    }

    public static void toServer(TabActionMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        TabActionMsg.encode(msg, buf);
        ClientPlayNetworking.send(PsNetwork.TAB_ACTION, buf);
    }

    public static void toServer(LockSlotMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        LockSlotMsg.encode(msg, buf);
        ClientPlayNetworking.send(PsNetwork.LOCK_SLOT, buf);
    }

    public static void toServer(PickFromStorageMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        PickFromStorageMsg.encode(msg, buf);
        ClientPlayNetworking.send(PsNetwork.PICK_FROM_STORAGE, buf);
    }
}
