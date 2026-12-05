// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.Optional;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import ltd.mc233.PortableStorage;

/** 本 mod 的网络通道与全部消息的注册。 */
public final class PsNetwork {

    private PsNetwork() {}

    private static final String PROTOCOL = "1";

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(PortableStorage.MODID, "main"),
        () -> PROTOCOL,
        PROTOCOL::equals,
        PROTOCOL::equals);

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(PsNetwork::register);
    }

    private static void register() {
        int id = 0;
        CHANNEL.registerMessage(
            id++,
            PsActionMsg.class,
            PsActionMsg::encode,
            PsActionMsg::decode,
            PsActionMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            QueryPageMsg.class,
            QueryPageMsg::encode,
            QueryPageMsg::decode,
            QueryPageMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            StorageActionMsg.class,
            StorageActionMsg::encode,
            StorageActionMsg::decode,
            StorageActionMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            TabActionMsg.class,
            TabActionMsg::encode,
            TabActionMsg::decode,
            TabActionMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            LockSlotMsg.class,
            LockSlotMsg::encode,
            LockSlotMsg::decode,
            LockSlotMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            PickFromStorageMsg.class,
            PickFromStorageMsg::encode,
            PickFromStorageMsg::decode,
            PickFromStorageMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        // JEI 的 "+" 一键填料(装了 JEI 才会发)
        CHANNEL.registerMessage(
            id++,
            FillCraftMsg.class,
            FillCraftMsg::encode,
            FillCraftMsg::decode,
            FillCraftMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            PageResultMsg.class,
            PageResultMsg::encode,
            PageResultMsg::decode,
            PageResultMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
            id++,
            MagnetModeMsg.class,
            MagnetModeMsg::encode,
            MagnetModeMsg::decode,
            MagnetModeMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        // CustomNPCs 交易界面的货币计数问答(装了 CNPC 才会用到, 没装也只是永远不发)
        CHANNEL.registerMessage(
            id++,
            TradeCountsMsg.Request.class,
            TradeCountsMsg.Request::encode,
            TradeCountsMsg.Request::decode,
            TradeCountsMsg.Request::handle,
            Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(
            id++,
            PlayerFlagsMsg.class,
            PlayerFlagsMsg::encode,
            PlayerFlagsMsg::decode,
            PlayerFlagsMsg::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(
            id++,
            TradeCountsMsg.Reply.class,
            TradeCountsMsg.Reply::encode,
            TradeCountsMsg.Reply::decode,
            TradeCountsMsg.Reply::handle,
            Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    public static void toPlayer(ServerPlayer player, Object msg) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }

    public static void toServer(Object msg) {
        CHANNEL.sendToServer(msg);
    }
}
