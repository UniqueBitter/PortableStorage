// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.menu;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.StorageSavedData;
import ltd.mc233.net.QueryPagePayload;
import ltd.mc233.net.StoragePagePayload;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.List;

/**
 * 界面打开时服务端这半边的逻辑对象。它只管界面里玩家背包那 36 格
 * (上面 27 格主背包 + 下面 9 格快捷栏)。
 * <p>
 * 仓库那一大片物品格不归它管 —— 那些不是真正的 Slot, 而是客户端按服务端发来的分页数据自己画的,
 * 点击走自定义网络包(见 StorageActionPayload)。这样仓库能装无限种物品, 不受 Container 槽位数限制。
 */
public class PortableStorageMenu extends AbstractContainerMenu {

    /** 背包在界面里的起始高度(与原版大箱子对齐: 主背包 y=139, 快捷栏 y=197)。 */
    private static final int INV_TOP = 139;

    private QueryPagePayload query = new QueryPagePayload("", 0, 54, -1, -2);
    private StoragePagePayload page;

    public StoragePagePayload page() {
        return page;
    }

    public void acceptPage(StoragePagePayload page) {
        this.page = page;
    }

    public void sendPage(ServerPlayer player, QueryPagePayload query) {
        var data = StorageSavedData.get(player);
        var storage = data.of(player);
        if (query.sort() >= 0 && query.sort() <= 7) storage.setSortMode(query.sort());
        if (query.tab() >= -1 && (query.tab() <= 0 || storage.tabExists(query.tab()))) storage.setCurrentTab(query.tab());
        if (query.sort() >= 0 || query.tab() >= -1) data.setDirty();
        var entries = storage.query(query.keyword(), storage.currentTab(), storage.sortMode());
        int limit = Math.clamp(query.limit(), 1, 54);
        int offset = Math.clamp(query.offset(), 0, Math.max(0, entries.size() - limit));
        this.query = new QueryPagePayload(query.keyword(), offset, limit, -1, -2);
        List<StoragePagePayload.Row> rows = entries.subList(offset, Math.min(entries.size(), offset + limit))
            .stream().map(e -> new StoragePagePayload.Row(e.id(), e.proto(), e.count())).toList();
        PacketDistributor.sendToPlayer(player, new StoragePagePayload(containerId, entries.size(), offset, rows));
    }

    public PortableStorageMenu(int containerId, Inventory inv) {
        super(PortableStorage.STORAGE_MENU.get(), containerId);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, INV_TOP + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, INV_TOP + 58));
        }
    }

    /** 随身仓库不像箱子有距离限制, 走多远都能开着。 */
    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    /** 关界面时同步锁定格: 补满 + 把背包里多余的同种物品存进仓库。 */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (player instanceof ServerPlayer sp) StorageService.syncLockedSlots(sp);
    }

    /** Shift+左键背包里的物品 = 整格存进仓库(仓库无上限, 一定放得下)。 */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        if (!(player instanceof ServerPlayer sp)) return ItemStack.EMPTY;

        StorageService.depositToCurrentTab(sp, slot.getItem());
        slot.set(ItemStack.EMPTY);
        slot.setChanged();
        broadcastChanges();
        sendPage(sp, query); // 数量变了, 刷新仓库那半边
        return ItemStack.EMPTY;
    }
}
