// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.data.StackKey;
import ltd.mc233.data.StorageEntry;
import ltd.mc233.data.StorageSavedData;

public final class StorageService {
    private StorageService() {}

    private static StorageSavedData data(ServerPlayer player) {
        return StorageSavedData.get(player);
    }

    private static PlayerStorage storage(ServerPlayer player) {
        return data(player).of(player);
    }

    public static StorageEntry deposit(ServerPlayer player, ItemStack stack) {
        if (stack.isEmpty()) return null;
        ItemIndexer.Index idx = ItemIndexer.index(stack, player);
        StorageEntry e = storage(player).deposit(stack, idx.name(), idx.lore());
        data(player).setDirty();
        return e;
    }

    /** 界面里存入: 正在看某个自定义标签时, 存进去的东西自动归到该标签。 */
    public static StorageEntry depositToCurrentTab(ServerPlayer player, ItemStack stack) {
        StorageEntry e = deposit(player, stack);
        if (e == null) return null;
        int tab = storage(player).currentTab();
        if (tab >= 1) e.setTab(tab);
        return e;
    }

    public static void syncLockedSlots(ServerPlayer player) {
        PlayerStorage s = storage(player);
        if (s.lockedSlots() == 0) return;
        NonNullList<ItemStack> items = player.getInventory().items;

        Set<StackKey> lockedKinds = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            if (!s.isLocked(i)) continue;
            ItemStack st = items.get(i);
            if (!st.isEmpty()) lockedKinds.add(StackKey.of(st));
        }
        if (lockedKinds.isEmpty()) return;

        boolean changed = false;

        // 1) 非锁定格里的同种物品 → 存进仓库
        for (int i = 0; i < items.size(); i++) {
            if (s.isLocked(i) || i == player.getInventory().selected) continue;
            ItemStack st = items.get(i);
            if (st.isEmpty()) continue;
            if (!lockedKinds.contains(StackKey.of(st))) continue;
            deposit(player, st);
            items.set(i, ItemStack.EMPTY);
            changed = true;
        }

        // 2) 每个锁定格补满(仓库有多少补多少)
        for (int i = 0; i < items.size(); i++) {
            if (!s.isLocked(i)) continue;
            ItemStack st = items.get(i);
            if (st.isEmpty()) continue;
            int need = st.getMaxStackSize() - st.getCount();
            if (need <= 0) continue;
            StorageEntry e = s.byKey(StackKey.of(st));
            if (e == null) continue; // 仓库没这种 → 无从补
            long took = s.extract(e.id(), need);
            if (took > 0) {
                st.grow((int) took);
                changed = true;
            }
        }

        if (changed) {
            data(player).setDirty();
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            player.containerMenu.broadcastChanges();
        }
    }

}
