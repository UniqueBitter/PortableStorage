// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;

/** 客户端 → 服务端: 标签的增删改排 / 把光标上的物品归到某标签。 */
public record TabActionMsg(int op, int tabId, String name) {

    public static final int CREATE = 0;
    public static final int DELETE = 1;
    public static final int RENAME = 2;
    public static final int ASSIGN_CURSOR = 3; // 把光标上的物品存入并归到该标签
    public static final int REORDER = 4; // name 里放的是新序号

    public static void encode(TabActionMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.op);
        buf.writeVarInt(msg.tabId + 2); // tabId 可能是 -1(全部), 挪成非负再写
        buf.writeUtf(msg.name == null ? "" : msg.name, 64);
    }

    public static TabActionMsg decode(FriendlyByteBuf buf) {
        return new TabActionMsg(buf.readVarInt(), buf.readVarInt() - 2, buf.readUtf(64));
    }
}
