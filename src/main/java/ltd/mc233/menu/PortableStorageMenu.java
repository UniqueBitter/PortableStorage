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

/**
 * 界面打开时服务端这半边的逻辑对象。它只管界面里玩家背包那 36 格
 * (上面 27 格主背包 + 下面 9 格快捷栏)。
 * <p>
 * 仓库那一大片物品格不归它管 —— 那些不是真正的 Slot, 而是客户端按服务端发来的分页数据自己画的,
 * 点击走自定义网络包(见 StorageActionMsg)。这样仓库才能装无限种物品, 不受 Container 槽位数限制。
 */
public class PortableStorageMenu extends AbstractContainerMenu {

    /** 背包在界面里的起始高度(与原版大箱子对齐: 主背包 y=139, 快捷栏 y=197)。 */
    public static final int INV_TOP = 139;

    public PortableStorageMenu(int containerId, Inventory inv) {
        super(PortableStorage.STORAGE_MENU, containerId);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, INV_TOP + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, INV_TOP + 58));
        }
    }

    /** 菜单先排列背包 9–35，再排列快捷栏 0–8。 */
    public static int inventoryIndex(Slot slot) {
        return (slot.index + 9) % 36;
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
        StorageService.refresh(sp); // 数量变了, 刷新仓库那半边
        return ItemStack.EMPTY;
    }
}
