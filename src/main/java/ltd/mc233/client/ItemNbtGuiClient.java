// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;

import java.util.UUID;

import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;

import net.minecraft.nbt.TagParser;

import ltd.mc233.net.ItemNbtGuiPackets;

public final class ItemNbtGuiClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(ItemNbtGuiPackets.OPEN, (client, handler, buf, sender) -> {
            UUID token = buf.readUUID();
            String item = buf.readUtf();
            String text = buf.readUtf(ItemNbtGuiPackets.MAX_TEXT);
            client.execute(() -> {
                if (client.getConnection() != handler || !ItemNbtGuiPackets.canParse(text)) return;
                try {
                    client.setScreen(new ItemNbtScreen(token, new TranslatableComponent(item), TagParser.parseTag(text)));
                } catch (CommandSyntaxException error) {
                    if (client.player != null) client.player.displayClientMessage(new TextComponent(error.getMessage()), false);
                }
            });
        });
        ClientPlayNetworking.registerGlobalReceiver(ItemNbtGuiPackets.RESULT, (client, handler, buf, sender) -> {
            UUID token = buf.readUUID();
            boolean success = buf.readBoolean();
            String message = buf.readUtf();
            client.execute(() -> {
                if (client.getConnection() == handler && client.screen instanceof ItemNbtScreen screen) {
                    screen.onResult(token, success, message);
                }
            });
        });
    }

    static boolean save(UUID token, String text) {
        if (!ClientPlayNetworking.canSend(ItemNbtGuiPackets.SAVE)) return false;
        var buf = PacketByteBufs.create();
        buf.writeUUID(token);
        buf.writeUtf(text, ItemNbtGuiPackets.MAX_TEXT);
        ClientPlayNetworking.send(ItemNbtGuiPackets.SAVE, buf);
        return true;
    }
}
