// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import net.minecraft.network.chat.TextComponent;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import ltd.mc233.PortableStorage;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.data.StackKey;
import ltd.mc233.data.StorageEntry;
import ltd.mc233.data.StorageSavedData;
import ltd.mc233.menu.PortableStorageMenu;
import ltd.mc233.net.MagnetModeMsg;
import ltd.mc233.net.PageResultMsg;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.net.StorageActionMsg;

/**
 * 服务端这一侧所有仓库操作的入口。界面、快捷键、指令、磁铁、自动补货都从这里走。
 * <p>
 * 仓库没有容量上限, 所以"存入"永远成功 —— 代码里不存在"放不下"这条分支。
 */
public final class StorageService {

    private StorageService() {}

    /** 一次发给客户端的最大条目数(界面只画 6 行 × 9 列, 多发一些留作滚动缓冲)。 */
    public static final int WINDOW = 108;

    /** 记住每个玩家最近一次的搜索词/页偏移, 供 refresh() 原地刷新。纯运行时状态, 不入存档。 */
    private static final Map<UUID, String> LAST_KEYWORD = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> LAST_OFFSET = new ConcurrentHashMap<>();

    /** 玩家下线: 丢掉这两条运行时记录。长期开服的公服上人来人往, 不清就是纯增长。 */
    public static void forget(UUID player) {
        LAST_KEYWORD.remove(player);
        LAST_OFFSET.remove(player);
    }

    public static StorageSavedData data(ServerPlayer player) {
        return StorageSavedData.get(player);
    }

    public static PlayerStorage storage(ServerPlayer player) {
        return data(player).of(player);
    }

    // ===== 开界面 =====

    public static void open(ServerPlayer player) {
        syncLockedSlots(player); // 先补满锁定格, 再开界面, 免得玩家看到过期的背包
        player.openMenu(
            new SimpleMenuProvider((id, inv, p) -> new PortableStorageMenu(id, inv), PortableStorage.title()));
        // 具体哪一页由客户端界面初始化时来要(带上它自己的搜索词/滚动位置)
    }

    // ===== 发页 =====

    /** 用玩家上次的搜索词与页偏移原地刷新(界面没开时对方收到也无妨)。 */
    public static void refresh(ServerPlayer player) {
        UUID id = player.getUUID();
        sendPage(player, LAST_KEYWORD.getOrDefault(id, ""), LAST_OFFSET.getOrDefault(id, 0), WINDOW, -1, -2);
    }

    /**
     * @param sortArg -1 = 用玩家记住的排序; 0..7 = 显式设置并记住
     * @param tabArg  -2 = 用玩家记住的标签; -1 = 全部; 0 = 未分类; &gt;=1 = 自定义标签
     */
    public static void sendPage(ServerPlayer player, String keyword, int offset, int limit, int sortArg, int tabArg) {
        PlayerStorage s = storage(player);
        String kw = keyword == null ? "" : keyword;
        int lim = Math.max(1, Math.min(limit <= 0 ? WINDOW : limit, WINDOW));
        int off = Math.max(0, offset);

        int tab = (tabArg == -2) ? s.currentTab() : tabArg;
        s.setCurrentTab(tab);

        int sort;
        if (sortArg < 0) {
            sort = s.sortMode();
        } else {
            sort = sortArg > 7 ? 0 : sortArg;
            s.setSortMode(sort);
        }
        data(player).setDirty(); // 当前标签/排序都是随存档记的偏好

        LAST_KEYWORD.put(player.getUUID(), kw);
        LAST_OFFSET.put(player.getUUID(), off);

        List<StorageEntry> matched = s.query(kw, tab, sort);
        int total = matched.size();
        int from = Math.min(off, total);
        int to = Math.min(total, from + lim);
        int n = Math.max(0, to - from);

        long[] ids = new long[n];
        long[] counts = new long[n];
        ItemStack[] protos = new ItemStack[n];
        for (int i = 0; i < n; i++) {
            StorageEntry e = matched.get(from + i);
            ids[i] = e.id();
            counts[i] = e.count();
            protos[i] = e.proto();
        }

        List<PlayerStorage.Tab> tabs = s.tabs();
        int[] tabIds = new int[tabs.size()];
        String[] tabNames = new String[tabs.size()];
        for (int i = 0; i < tabs.size(); i++) {
            tabIds[i] = tabs.get(i).id();
            tabNames[i] = tabs.get(i).name();
        }

        PsNetwork.toPlayer(
            player,
            new PageResultMsg(
                total,
                off,
                sort,
                s.lockedSlots(),
                s.restockOn(),
                s.stackMatch(),
                tab,
                tabIds,
                tabNames,
                ids,
                protos,
                counts));
    }

    // ===== 存入 =====

    /** 存入一整组物品。已有同种就合并(保留原标签), 新种类新开一行。永远成功。 */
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

    // ===== 取出 =====

    private static void setCarried(ServerPlayer player, ItemStack stack) {
        player.inventory.setCarried(stack);
        // 光标上的物品不走普通的槽位同步, 得单独发一包(slot=-1 就是光标)
        player.connection
            .send(new ClientboundContainerSetSlotPacket(-1, -1, stack));
    }

    /** AE 风格: 光标空则放新的一组; 光标已持同种则在堆叠上限内追加; 异种则不动。 */
    private static void takeToCursor(ServerPlayer player, long id, int requested) {
        PlayerStorage s = storage(player);
        StorageEntry e = s.byId(id);
        if (e == null) return;
        int maxStack = e.proto().getMaxStackSize();
        ItemStack cursor = player.inventory.getCarried();

        int want;
        if (cursor.isEmpty()) {
            want = requested < 0 ? maxStack : Math.min(requested, maxStack);
        } else {
            if (!Stacks.same(cursor, e.proto())) return;
            int room = maxStack - cursor.getCount();
            if (room <= 0) return;
            want = requested < 0 ? room : Math.min(requested, room);
        }
        if (want <= 0) return;

        long took = s.extract(id, want);
        if (took <= 0) return;
        data(player).setDirty();

        if (cursor.isEmpty()) {
            setCarried(player, e.stackOf((int) took));
        } else {
            cursor.grow((int) took);
            setCarried(player, cursor);
        }
    }

    /** Shift+左键: 取一组直接进背包; 背包塞不下的部分原样退回仓库, 绝不丢。 */
    private static void takeToInventory(ServerPlayer player, long id) {
        PlayerStorage s = storage(player);
        StorageEntry e = s.byId(id);
        if (e == null) return;
        long took = s.extract(id, e.proto().getMaxStackSize());
        if (took <= 0) return;
        data(player).setDirty();

        ItemStack give = e.stackOf((int) took);
        player.inventory.add(give);
        if (!give.isEmpty()) deposit(player, give); // 没塞下的退回去
        player.containerMenu.broadcastChanges();
    }

    /**
     * 中键取方块: 从仓库掏一组 wanted 到快捷栏并选中它。
     * <p>
     * 只在背包里确实没有时才会走到这里(客户端已经判过, 有的话原版自己会换到快捷栏)。
     */
    public static void pickFromStorage(ServerPlayer player, ItemStack wanted) {
        if (wanted.isEmpty()) return;
        PlayerStorage s = storage(player);
        StorageEntry e = s.byKey(StackKey.of(wanted));
        if (e == null) return; // 仓库里也没有 → 什么都不做, 跟原版"翻不到就没反应"一致

        long took = s.extract(e.id(), e.proto().getMaxStackSize());
        if (took <= 0) return;
        data(player).setDirty();

        ItemStack give = e.stackOf((int) took);
        Inventory inv = player.inventory;

        int slot = firstEmptyHotbarSlot(inv);
        if (slot < 0) {
            // 快捷栏满了: 占用当前选中格, 被挤掉的先塞背包, 背包也满就退回仓库(绝不丢)
            slot = inv.selected;
            ItemStack displaced = inv.getItem(slot);
            inv.setItem(slot, ItemStack.EMPTY);
            if (!displaced.isEmpty()) {
                inv.add(displaced);
                if (!displaced.isEmpty()) deposit(player, displaced);
            }
        }
        inv.setItem(slot, give);
        inv.selected = slot;

        // 选中格是服务端改的, 得主动告诉客户端, 否则它手上还举着原来那件
        player.connection.send(new ClientboundSetCarriedItemPacket(slot));
        inv.setChanged();
        player.inventoryMenu.broadcastChanges();
    }

    private static int firstEmptyHotbarSlot(Inventory inv) {
        for (int i = 0; i < 9; i++) {
            if (inv.getItem(i).isEmpty()) return i;
        }
        return -1;
    }

    // ===== 收纳 =====

    /** 全部收纳: 背包里所有未锁定的格子都存进仓库。返回收走的格数。 */
    public static int quickDepositAll(ServerPlayer player) {
        PlayerStorage s = storage(player);
        NonNullList<ItemStack> items = player.inventory.items;
        int moved = 0;
        for (int i = 0; i < items.size(); i++) {
            if (s.isLocked(i)) continue;
            ItemStack st = items.get(i);
            if (st.isEmpty()) continue;
            // 用 deposit 而非 depositToCurrentTab: 已归类的合并回原标签, 新种类进未分类
            deposit(player, st);
            items.set(i, ItemStack.EMPTY);
            moved++;
        }
        if (moved > 0) {
            player.inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
        return moved;
    }

    /**
     * 泰拉瑞亚式"快速堆叠": 只把主背包(9-35, 不含快捷栏)里仓库<b>已有种类</b>的物品补进去。
     * 仓库没有的种类、快捷栏、锁定格都不动。返回收走的格数。
     */
    public static int quickStack(ServerPlayer player) {
        PlayerStorage s = storage(player);
        NonNullList<ItemStack> items = player.inventory.items;
        Set<StackKey> existing = new HashSet<>();
        for (StorageEntry e : s.all()) existing.add(e.key());

        int moved = 0;
        for (int i = 9; i < items.size(); i++) { // 跳过快捷栏 0-8
            if (s.isLocked(i)) continue;
            ItemStack st = items.get(i);
            if (st.isEmpty()) continue;
            if (!existing.contains(StackKey.of(st))) continue; // 仓库没这种 → 不收
            deposit(player, st);
            items.set(i, ItemStack.EMPTY);
            moved++;
        }
        if (moved > 0) {
            player.inventory.setChanged();
            player.containerMenu.broadcastChanges();
        }
        return moved;
    }

    /**
     * F 键入口: 按当前收纳模式收纳, 然后刷新界面。
     * <p>
     * 刻意不发聊天提示 —— 这个键会被频繁连按, 每次都刷一行会把聊天框淹掉。
     * 收纳结果本来就一眼能看见(背包空了), 不需要文字复述。
     */
    public static void quickDepositFromKey(ServerPlayer player) {
        PlayerStorage s = storage(player);
        if (s.stackMatch()) quickStack(player);
        else quickDepositAll(player);
        refresh(player);
    }

    /**
     * 锁定格同步(开/关界面各调一次):
     * 1) 背包非锁定格里与锁定物同种的, 全部存入仓库;
     * 2) 每个非空锁定格从仓库补满到该物品的堆叠上限。
     * 空的锁定格不动。
     */
    public static void syncLockedSlots(ServerPlayer player) {
        PlayerStorage s = storage(player);
        if (s.lockedSlots() == 0) return;
        NonNullList<ItemStack> items = player.inventory.items;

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
            if (s.isLocked(i)) continue;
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
            player.inventory.setChanged();
            player.inventoryMenu.broadcastChanges();
            player.containerMenu.broadcastChanges();
        }
    }

    /** 只删除当前仓库会话中已确认的数量。库存变动时刷新并要求重新确认。 */
    public static void deleteFromStorage(ServerPlayer player, int containerId, long id, long observedCount, long amount) {
        if (!(player.containerMenu instanceof PortableStorageMenu menu) || menu.containerId != containerId) return;
        if (id <= 0 || amount <= 0 || amount > observedCount) return;

        PlayerStorage storage = storage(player);
        StorageEntry entry = storage.byId(id);
        if (entry == null || entry.count() != observedCount) {
            player.displayClientMessage(new TextComponent("物品数量已变化，请重新确认删除。"), false);
        } else {
            storage.extract(id, amount);
            data(player).setDirty();
        }
        refresh(player);
    }

    // ===== 界面动作分发 =====

    public static void handleAction(ServerPlayer player, int action, long id, String keyword, int offset) {
        switch (action) {
            case StorageActionMsg.TAKE_STACK -> takeToCursor(player, id, -1);
            case StorageActionMsg.TAKE_ONE -> takeToCursor(player, id, 1);
            case StorageActionMsg.TAKE_TO_INV -> takeToInventory(player, id);
            case StorageActionMsg.DEPOSIT_CURSOR -> {
                ItemStack held = player.inventory.getCarried();
                if (!held.isEmpty()) {
                    depositToCurrentTab(player, held);
                    setCarried(player, ItemStack.EMPTY);
                }
            }
            case StorageActionMsg.QUICK_DEPOSIT_ALL -> quickDepositAll(player);
            case StorageActionMsg.QUICK_STACK -> quickStack(player);
            case StorageActionMsg.TOGGLE_STACK_MODE -> {
                storage(player).toggleStackMatch();
                data(player).setDirty();
            }
            default -> {}
        }
        sendPage(player, keyword, offset, WINDOW, -1, -2);
    }

    // ===== 标签 =====

    public static void handleTabAction(ServerPlayer player, int op, int tabId, String name) {
        PlayerStorage s = storage(player);
        switch (op) {
            case ltd.mc233.net.TabActionMsg.CREATE -> s.createTab(name);
            case ltd.mc233.net.TabActionMsg.DELETE -> s.deleteTab(tabId);
            case ltd.mc233.net.TabActionMsg.RENAME -> s.renameTab(tabId, name);
            case ltd.mc233.net.TabActionMsg.ASSIGN_CURSOR -> assignCursorToTab(player, tabId);
            case ltd.mc233.net.TabActionMsg.REORDER -> s.reorderTab(tabId, parseIntOr(name, 0));
            default -> {}
        }
        data(player).setDirty();
        refresh(player);
    }

    /** 手持物品点某个标签: 先存入, 再打上该标签, 然后清空光标。点"全部"(-1)= 取消归类。 */
    private static void assignCursorToTab(ServerPlayer player, int tabId) {
        ItemStack held = player.inventory.getCarried();
        if (held.isEmpty()) return;
        StorageEntry e = deposit(player, held);
        if (e == null) return;
        e.setTab(Math.max(0, tabId));
        setCarried(player, ItemStack.EMPTY);
    }

    private static int parseIntOr(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    // ===== 开关 =====

    public static void toggleLock(ServerPlayer player, int slot) {
        storage(player).toggleLock(slot);
        data(player).setDirty();
        refresh(player);
    }

    public static void toggleRestock(ServerPlayer player) {
        storage(player).toggleRestock();
        data(player).setDirty();
        refresh(player);
    }

    public static void cycleMagnet(ServerPlayer player) {
        PlayerStorage s = storage(player);
        s.cycleMagnet();
        data(player).setDirty();
        PsNetwork.toPlayer(player, new MagnetModeMsg(s.magnetMode()));
    }

    // ===== 维护 =====

    /** 重建搜索索引(改了语言、装了改名的 mod 之后用)。返回 [已更新, 已跳过]。 */
    public static int[] reindex(ServerPlayer player) {
        PlayerStorage s = storage(player);
        int done = 0;
        int skipped = 0;
        List<StorageEntry> all = new ArrayList<>(s.all());
        for (StorageEntry e : all) {
            try {
                ItemIndexer.Index idx = ItemIndexer.index(e.proto(), player);
                e.setIndex(idx.name(), idx.lore());
                done++;
            } catch (Throwable t) {
                skipped++;
            }
        }
        data(player).setDirty();
        refresh(player);
        return new int[] { done, skipped };
    }
}
