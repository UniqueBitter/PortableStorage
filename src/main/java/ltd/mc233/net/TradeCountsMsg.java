// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.compat.CnpcCompat;
import ltd.mc233.compat.CnpcTradeCache;
import ltd.mc233.compat.StorageItemSource;

/**
 * CustomNPCs 交易界面的货币计数问答。
 * <p>
 * 仓库数据只在服务端, 而交易界面在客户端判断"够不够"并画那行字。所以打开交易界面时,
 * 客户端把这家商人用到的全部货币发过来问一次, 服务端回"背包+仓库各共有多少", 客户端缓存起来用。
 */
public final class TradeCountsMsg {

    private TradeCountsMsg() {}

    /** 一家商人最多 18 组交易 × 2 种货币, 留点余量封顶, 免得被构造的包撑爆。 */
    private static final int MAX_ENTRIES = 64;

    // ===== 客户端 → 服务端 =====

    public record Request(List<ItemStack> currencies, boolean ignoreDamage, boolean ignoreNBT) {

        public static void encode(Request msg, FriendlyByteBuf buf) {
            int n = Math.min(msg.currencies.size(), MAX_ENTRIES);
            buf.writeVarInt(n);
            for (int i = 0; i < n; i++) Bufs.writeProto(buf, msg.currencies.get(i));
            buf.writeBoolean(msg.ignoreDamage);
            buf.writeBoolean(msg.ignoreNBT);
        }

        public static Request decode(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), MAX_ENTRIES);
            List<ItemStack> list = new ArrayList<>(n);
            for (int i = 0; i < n; i++) list.add(Bufs.readProto(buf));
            return new Request(list, buf.readBoolean(), buf.readBoolean());
        }

        public static void handle(Request msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get().enqueueWork(() -> {
                ServerPlayer player = ctx.get().getSender();
                if (player == null || !CnpcCompat.loaded()) return;
                long[] totals = new long[msg.currencies.size()];
                for (int i = 0; i < totals.length; i++) {
                    totals[i] = StorageItemSource
                        .countAvailable(player, msg.currencies.get(i), msg.ignoreDamage, msg.ignoreNBT);
                }
                PsNetwork.toPlayer(player, new Reply(msg.currencies, totals));
            });
            ctx.get().setPacketHandled(true);
        }
    }

    // ===== 服务端 → 客户端 =====

    /** 把问的那批货币原样回带, 这样两次请求撞车也不会把数字对错行。 */
    public record Reply(List<ItemStack> currencies, long[] totals) {

        public static void encode(Reply msg, FriendlyByteBuf buf) {
            int n = Math.min(msg.currencies.size(), msg.totals.length);
            buf.writeVarInt(n);
            for (int i = 0; i < n; i++) {
                Bufs.writeProto(buf, msg.currencies.get(i));
                buf.writeVarLong(msg.totals[i]);
            }
        }

        public static Reply decode(FriendlyByteBuf buf) {
            int n = Math.min(buf.readVarInt(), MAX_ENTRIES);
            List<ItemStack> list = new ArrayList<>(n);
            long[] totals = new long[n];
            for (int i = 0; i < n; i++) {
                list.add(Bufs.readProto(buf));
                totals[i] = buf.readVarLong();
            }
            return new Reply(list, totals);
        }

        public static void handle(Reply msg, Supplier<NetworkEvent.Context> ctx) {
            ctx.get()
                .enqueueWork(
                    () -> DistExecutor
                        .unsafeRunWhenOn(Dist.CLIENT, () -> () -> CnpcTradeCache.accept(msg.currencies, msg.totals)));
            ctx.get().setPacketHandled(true);
        }
    }
}
