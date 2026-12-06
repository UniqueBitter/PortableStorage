// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.NonNullList;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
import ltd.mc233.core.StorageService;
import ltd.mc233.core.Stacks;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.data.StackKey;
import ltd.mc233.data.StorageEntry;
import ltd.mc233.menu.PortableStorageMenu;

/**
 * 自动补货: 锁定格里的物品被消耗时, 自动从随身仓库取同种物品补满该格。
 * 仓库有多少补多少; 打开仓库界面期间不触发(玩家正在存取, 别打架)。
 */
public final class RestockHandler {

    private RestockHandler() {}

    /** 每个玩家上一次检查时的背包快照(只拷锁定格), 用来发现"数量变少了"。 */
    private static final Map<UUID, ItemStack[]> LAST = new HashMap<>();
    private static boolean loggedError = false;

    /** 由服务端 tick 事件每 tick 调一次, 自己遍历在线玩家。 */
    public static void tick(MinecraftServer server) {
        try {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) doTick(player);
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                PortableStorage.LOG.error("自动补货 tick 异常(已忽略, 不再重复报告)", t);
            }
        }
    }

    /** 玩家下线: 丢掉他那份快照, 否则这个 map 会随开服时间一直涨。 */
    public static void forget(UUID player) {
        LAST.remove(player);
    }

    private static void doTick(ServerPlayer player) {
        if (!PsConfig.autoRestock()) return; // 配置里的总开关

        PlayerStorage s = StorageService.storage(player);
        if (!s.restockOn()) return; // 每玩家开关
        if (player.containerMenu instanceof PortableStorageMenu) return;
        if (player.tickCount % 3 != 0) return; // 降频, 与磁铁同理

        NonNullList<ItemStack> items = player.inventory.items;
        ItemStack[] prev = LAST.get(player.getUUID());
        boolean changed = false;

        for (int i = 0; i < items.size() && i < 64; i++) {
            if (!s.isLocked(i)) continue;
            ItemStack was = (prev != null && i < prev.length && prev[i] != null) ? prev[i] : ItemStack.EMPTY;
            if (was.isEmpty()) continue;

            ItemStack cur = items.get(i);
            int curCount;
            if (cur.isEmpty()) {
                curCount = 0;
            } else if (Stacks.same(cur, was) && cur.getCount() < was.getCount()) {
                curCount = cur.getCount();
            } else {
                continue; // 没变少, 或者换成别的物品了 → 不补
            }

            ItemStack template = cur.isEmpty() ? was : cur;
            int need = template.getMaxStackSize() - curCount;
            if (need <= 0) continue;

            StorageEntry e = s.byKey(StackKey.of(was));
            if (e == null) continue; // 仓库没库存 → 该格自然消耗完
            long took = s.extract(e.id(), need);
            if (took <= 0) continue;

            if (cur.isEmpty()) items.set(i, e.stackOf((int) took));
            else cur.grow((int) took);
            changed = true;
        }

        // 记录这一轮的快照: 只拷锁定格, 其余格从不参与比较
        ItemStack[] snapshot = new ItemStack[items.size()];
        for (int i = 0; i < items.size() && i < 64; i++) {
            snapshot[i] = s.isLocked(i) ? items.get(i).copy() : ItemStack.EMPTY;
        }
        LAST.put(player.getUUID(), snapshot);

        if (changed) {
            StorageService.data(player).setDirty();
            player.inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
    }
}
