// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.core.StorageService;

/**
 * 客户端 → 服务端: 对仓库某一行(或整个背包)的操作。
 * 带上当前搜索词与页偏移, 服务端处理完顺手把同一页刷新回来。
 */
public record StorageActionMsg(int action, long id, String keyword, int offset) {

    public static final int TAKE_STACK = 0; // 取一组到光标
    public static final int TAKE_ONE = 1; // 取一个到光标
    public static final int TAKE_TO_INV = 2; // 取一组直接进背包
    public static final int DEPOSIT_CURSOR = 3; // 光标上的整组存入
    public static final int QUICK_DEPOSIT_ALL = 4; // 全部收纳(锁定格除外)
    public static final int QUICK_STACK = 5; // 只补充仓库已有种类
    public static final int TOGGLE_STACK_MODE = 6; // 切换收纳模式(不执行收纳)

    public static void encode(StorageActionMsg msg, FriendlyByteBuf buf) {
        buf.writeVarInt(msg.action);
        buf.writeVarLong(msg.id);
        buf.writeUtf(msg.keyword, 256);
        buf.writeVarInt(msg.offset);
    }

    public static StorageActionMsg decode(FriendlyByteBuf buf) {
        return new StorageActionMsg(buf.readVarInt(), buf.readVarLong(), buf.readUtf(256), buf.readVarInt());
    }

    public static void handle(StorageActionMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            StorageService.handleAction(player, msg.action, msg.id, msg.keyword, msg.offset);
        });
        ctx.get().setPacketHandled(true);
    }
}
