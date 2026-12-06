// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import net.minecraft.network.chat.TextComponent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import ltd.mc233.net.ItemNbtGuiPackets;

final class ItemNbtGuiServer {
    private record Session(UUID token, int slot, ItemStack held, ItemStack original) {}
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();

    private ItemNbtGuiServer() {}

    static void register() {
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            server.execute(() -> SESSIONS.remove(handler.player.getUUID())));
        ServerPlayNetworking.registerGlobalReceiver(ItemNbtGuiPackets.SAVE,
            (server, player, handler, buf, sender) -> {
                UUID token = buf.readUUID();
                String text = buf.readUtf(ItemNbtGuiPackets.MAX_TEXT);
                server.execute(() -> save(player, token, text));
            });
    }

    static int open(ServerPlayer player) throws CommandSyntaxException {
        ItemStack held = ItemNbtCommand.heldItem(player);
        if (!ServerPlayNetworking.canSend(player, ItemNbtGuiPackets.OPEN)
            || !ServerPlayNetworking.canSend(player, ItemNbtGuiPackets.RESULT)) {
            player.displayClientMessage(new TextComponent("物品 NBT 界面需要客户端也安装这一版背包模组。"), false);
            return 0;
        }
        String text = held.hasTag() ? held.getTag().toString() : "{}";
        if (!ItemNbtGuiPackets.canParse(text)) {
            player.displayClientMessage(new TextComponent("这件物品的 NBT 太长或嵌套太深，请用 /itemnbt 分字段编辑。"), false);
            return 0;
        }

        UUID token = UUID.randomUUID();
        SESSIONS.put(player.getUUID(), new Session(token, player.inventory.selected, held, held.copy()));
        var buf = PacketByteBufs.create();
        buf.writeUUID(token);
        buf.writeUtf(held.getDescriptionId());
        buf.writeUtf(text, ItemNbtGuiPackets.MAX_TEXT);
        ServerPlayNetworking.send(player, ItemNbtGuiPackets.OPEN, buf);
        return 1;
    }

    private static void save(ServerPlayer player, UUID token, String text) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !session.token().equals(token)) {
            result(player, token, false, "编辑已失效，请重新打开。");
            return;
        }
        ItemStack held = player.getMainHandItem();
        if (!player.isAlive() || player.inventory.selected != session.slot()
            || held != session.held() || !ItemStack.matches(held, session.original())) {
            SESSIONS.remove(player.getUUID());
            result(player, token, false, "主手物品发生了变化，请重新打开。");
            return;
        }

        if (!ItemNbtGuiPackets.canParse(text)) {
            result(player, token, false, "NBT 太长或嵌套太深。");
            return;
        }
        try {
            CompoundTag updated = TagParser.parseTag(text);
            ItemNbtCommand.apply(player, held, updated);
        } catch (CommandSyntaxException error) {
            result(player, token, false, error.getRawMessage().getString());
            return;
        }
        SESSIONS.remove(player.getUUID());
        result(player, token, true, "");
    }

    private static void result(ServerPlayer player, UUID token, boolean success, String message) {
        if (!ServerPlayNetworking.canSend(player, ItemNbtGuiPackets.RESULT)) return;
        var buf = PacketByteBufs.create();
        buf.writeUUID(token);
        buf.writeBoolean(success);
        buf.writeUtf(message);
        ServerPlayNetworking.send(player, ItemNbtGuiPackets.RESULT, buf);
    }
}
