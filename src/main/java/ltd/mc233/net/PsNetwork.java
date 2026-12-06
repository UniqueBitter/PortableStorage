// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;

/**
 * 网络层的服务端一半: 频道 id、收包注册、发给某个玩家。
 * <p>
 * Fabric 没有 Forge 那种"一条通道 + 消息 id"的设施, 一个消息就是一个频道 id, 所以这里
 * 每种消息各占一个 ResourceLocation。消息类自己只管 encode/decode(两端通用), 收到之后干什么
 * 全写在这儿 —— 那部分是分端的。
 * <p>
 * 客户端那一半在 {@link ltd.mc233.client.PsClientNetwork}, <b>刻意不合并到这个类里</b>:
 * 它要碰 {@code ClientPlayNetworking} 和 {@code Minecraft}, 专用服务端上那些类根本不存在。
 */
public final class PsNetwork {

    private PsNetwork() {}

    // ===== 客户端 → 服务端 =====
    public static final ResourceLocation PS_ACTION = id("ps_action");
    public static final ResourceLocation QUERY_PAGE = id("query_page");
    public static final ResourceLocation STORAGE_ACTION = id("storage_action");
    public static final ResourceLocation TAB_ACTION = id("tab_action");
    public static final ResourceLocation LOCK_SLOT = id("lock_slot");
    public static final ResourceLocation PICK_FROM_STORAGE = id("pick_from_storage");

    // ===== 服务端 → 客户端 =====
    public static final ResourceLocation PAGE_RESULT = id("page_result");
    public static final ResourceLocation MAGNET_MODE = id("magnet_mode");

    public static final ResourceLocation MINE_SPEED = id("mine_speed");

    public static void syncMining(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, MINE_SPEED)) return;
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeVarInt(ltd.mc233.server.MiningSpeed.multiplier(player));
        ServerPlayNetworking.send(player, MINE_SPEED, buf);
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(PortableStorage.MODID, path);
    }

    /**
     * 注册所有 C2S 收包。
     * <p>
     * 处理器跑在 netty 线程上, 所以两件事必须分开: buf 只在这一刻有效, 得<b>当场</b>解完;
     * 真正动游戏状态的部分丢进 {@code server.execute} 回主线程干。
     */
    public static void registerServer() {
        net.fabricmc.fabric.api.networking.v1.S2CPlayChannelEvents.REGISTER.register((handler, sender, server, channels) -> {
            if (!channels.contains(MINE_SPEED)) return;
            server.execute(() -> {
                // 1.16.5 在连接构造期间就会通知已注册频道。首次同步由 JOIN 处理。
                ServerPlayer player = handler.player;
                if (server.getPlayerList().getPlayer(player.getUUID()) == player) syncMining(player);
            });
        });
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
            (handler, sender, server) -> syncMining(handler.player));
        ServerPlayNetworking.registerGlobalReceiver(PS_ACTION, (server, player, handler, buf, sender) -> {
            PsActionMsg msg = PsActionMsg.decode(buf);
            server.execute(() -> {
                switch (msg.op()) {
                    case PsActionMsg.OPEN -> StorageService.open(player);
                    case PsActionMsg.DEPOSIT_ALL -> StorageService.quickDepositFromKey(player);
                    case PsActionMsg.CYCLE_MAGNET -> StorageService.cycleMagnet(player);
                    case PsActionMsg.TOGGLE_RESTOCK -> StorageService.toggleRestock(player);
                    default -> {}
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(QUERY_PAGE, (server, player, handler, buf, sender) -> {
            QueryPageMsg msg = QueryPageMsg.decode(buf);
            server.execute(
                () -> StorageService.sendPage(player, msg.keyword(), msg.offset(), msg.limit(), msg.sort(), msg.tab()));
        });

        ServerPlayNetworking.registerGlobalReceiver(STORAGE_ACTION, (server, player, handler, buf, sender) -> {
            StorageActionMsg msg = StorageActionMsg.decode(buf);
            server.execute(
                () -> StorageService.handleAction(player, msg.action(), msg.id(), msg.keyword(), msg.offset()));
        });

        ServerPlayNetworking.registerGlobalReceiver(TAB_ACTION, (server, player, handler, buf, sender) -> {
            TabActionMsg msg = TabActionMsg.decode(buf);
            server.execute(() -> StorageService.handleTabAction(player, msg.op(), msg.tabId(), msg.name()));
        });

        ServerPlayNetworking.registerGlobalReceiver(LOCK_SLOT, (server, player, handler, buf, sender) -> {
            LockSlotMsg msg = LockSlotMsg.decode(buf);
            server.execute(() -> StorageService.toggleLock(player, msg.slot()));
        });

        ServerPlayNetworking.registerGlobalReceiver(PICK_FROM_STORAGE, (server, player, handler, buf, sender) -> {
            PickFromStorageMsg msg = PickFromStorageMsg.decode(buf);
            server.execute(() -> StorageService.pickFromStorage(player, msg.wanted()));
        });
    }

    // ===== 发包 =====

    public static void toPlayer(ServerPlayer player, PageResultMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        PageResultMsg.encode(msg, buf);
        ServerPlayNetworking.send(player, PAGE_RESULT, buf);
    }

    public static void toPlayer(ServerPlayer player, MagnetModeMsg msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        MagnetModeMsg.encode(msg, buf);
        ServerPlayNetworking.send(player, MAGNET_MODE, buf);
    }

}
