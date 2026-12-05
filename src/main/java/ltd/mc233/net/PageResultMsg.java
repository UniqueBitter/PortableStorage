// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/**
 * 服务端 → 客户端: 一页仓库内容 + 界面需要知道的全部状态。
 * <p>
 * 仓库可能存了成千上万种物品, 所以永远只发当前可见的一小段(窗口), 而不是整座仓库。
 *
 * @param total     当前搜索/标签下匹配到的总条目数(客户端据此算滚动条)
 * @param lockMask  背包锁定格位掩码
 * @param curTab    服务端记住的当前标签
 * @param protos    每行的样板栈(数量恒为 1), 真正的数量在 counts 里
 */
public record PageResultMsg(int total, int offset, int sort, long lockMask, boolean restock, boolean stackMatch,
    int curTab, int[] tabIds, String[] tabNames, long[] ids, ItemStack[] protos, long[] counts) {

    public static void encode(PageResultMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.total);
        buf.writeVarInt(msg.offset);
        buf.writeVarInt(msg.sort);
        buf.writeLong(msg.lockMask);
        buf.writeBoolean(msg.restock);
        buf.writeBoolean(msg.stackMatch);
        buf.writeVarInt(msg.curTab + 2); // curTab 可能是 -1, 挪成非负再写

        buf.writeVarInt(msg.tabIds.length);
        for (int i = 0; i < msg.tabIds.length; i++) {
            buf.writeVarInt(msg.tabIds[i]);
            buf.writeUtf(msg.tabNames[i] == null ? "" : msg.tabNames[i], 64);
        }

        buf.writeVarInt(msg.ids.length);
        for (int i = 0; i < msg.ids.length; i++) {
            buf.writeVarLong(msg.ids[i]);
            buf.writeVarLong(msg.counts[i]);
            Bufs.writeProto(buf, msg.protos[i]);
        }
    }

    public static PageResultMsg decode(FriendlyByteBuf buf) {
        int total = buf.readVarInt();
        int offset = buf.readVarInt();
        int sort = buf.readVarInt();
        long lockMask = buf.readLong();
        boolean restock = buf.readBoolean();
        boolean stackMatch = buf.readBoolean();
        int curTab = buf.readVarInt() - 2;

        int tabCount = buf.readVarInt();
        int[] tabIds = new int[tabCount];
        String[] tabNames = new String[tabCount];
        for (int i = 0; i < tabCount; i++) {
            tabIds[i] = buf.readVarInt();
            tabNames[i] = buf.readUtf(64);
        }

        int rows = buf.readVarInt();
        long[] ids = new long[rows];
        long[] counts = new long[rows];
        ItemStack[] protos = new ItemStack[rows];
        for (int i = 0; i < rows; i++) {
            ids[i] = buf.readVarLong();
            counts[i] = buf.readVarLong();
            protos[i] = Bufs.readProto(buf);
        }
        return new PageResultMsg(
            total,
            offset,
            sort,
            lockMask,
            restock,
            stackMatch,
            curTab,
            tabIds,
            tabNames,
            ids,
            protos,
            counts);
    }

    public static void handle(PageResultMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get()
            .enqueueWork(
                () -> DistExecutor
                    .unsafeRunWhenOn(Dist.CLIENT, () -> () -> ltd.mc233.client.ClientPageState.accept(msg)));
        ctx.get().setPacketHandled(true);
    }
}
