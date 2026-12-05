// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.core.StorageService;

/**
 * 客户端 → 服务端: 要一页仓库内容。
 *
 * @param sort -1 = 用服务端记住的排序; 0..7 = 显式指定并记住
 * @param tab  -2 = 用服务端记住的标签; -1 = 全部; 0 = 未分类; &gt;=1 = 自定义标签
 */
public record QueryPageMsg(String keyword, int offset, int limit, int sort, int tab) {

    public static void encode(QueryPageMsg msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.keyword, 256);
        buf.writeVarInt(msg.offset);
        buf.writeVarInt(msg.limit);
        buf.writeVarInt(msg.sort + 2); // sort 可能是 -1, 用 VarInt 得先挪成非负
        buf.writeVarInt(msg.tab + 2); // tab 可能是 -2/-1, 同理
    }

    public static QueryPageMsg decode(FriendlyByteBuf buf) {
        return new QueryPageMsg(
            buf.readUtf(256),
            buf.readVarInt(),
            buf.readVarInt(),
            buf.readVarInt() - 2,
            buf.readVarInt() - 2);
    }

    public static void handle(QueryPageMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            StorageService.sendPage(player, msg.keyword, msg.offset, msg.limit, msg.sort, msg.tab);
        });
        ctx.get().setPacketHandled(true);
    }
}
