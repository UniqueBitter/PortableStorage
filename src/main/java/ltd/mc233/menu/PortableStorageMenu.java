// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.menu;

import java.util.Optional;
import java.util.function.Predicate;

import net.minecraft.core.NonNullList;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.Level;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.data.StackKey;
import ltd.mc233.data.StorageEntry;

/**
 * 界面打开时服务端这半边的逻辑对象。它管界面里玩家背包那 36 格
 * (上面 27 格主背包 + 下面 9 格快捷栏), 合成模式下再多 3×3 + 结果格。
 * <p>
 * 仓库那一大片物品格不归它管 —— 那些不是真正的 Slot, 而是客户端按服务端发来的分页数据自己画的,
 * 点击走自定义网络包(见 StorageActionMsg)。这样仓库才能装无限种物品, 不受 Container 槽位数限制。
 * <p>
 * <b>合成模式没有第二个 MenuType</b>: 全 mod 的注册项仍然只有一个, 模式是开界面时通过
 * {@code IForgeMenuType} 的附加数据传过来的。两端槽位数必须一致, 所以这个开关一旦定下,
 * 界面开着期间就不能变 —— 切换只在下次开界面时生效。
 */
public class PortableStorageMenu extends AbstractContainerMenu {

    /** 背包在界面里的起始高度(与原版大箱子对齐: 主背包 y=139, 快捷栏 y=197)。 */
    public static final int INV_TOP = 139;

    /** 合成区在面板里的位置(3×3 左上角那格物品的左上角)。 */
    public static final int CRAFT_X = 193;
    public static final int CRAFT_Y = 27;
    /** 结果格摆在 3×3 正下方居中, 不摆右边 —— 竖着排, 面板能窄 40px。 */
    public static final int RESULT_X = CRAFT_X + 18;
    public static final int RESULT_Y = CRAFT_Y + 72;

    /** 背包 36 格永远排在最前, 索引 0..35 保持稳定。 */
    public static final int INV_START = 0;
    public static final int INV_END = 36;
    public static final int CRAFT_START = 36;
    public static final int CRAFT_END = 45;
    public static final int RESULT_INDEX = 45;

    private final boolean craftMode;
    private final Inventory playerInv;
    /** 普通模式下这两个是 null。 */
    private final CraftingContainer craftSlots;
    private final ResultContainer resultSlots;

    /** 兜底构造: 万一走到不带附加数据的那条路, 按普通模式开。 */
    public PortableStorageMenu(int containerId, Inventory inv) {
        this(containerId, inv, false);
    }

    public PortableStorageMenu(int containerId, Inventory inv, boolean craft) {
        super(PortableStorage.STORAGE_MENU.get(), containerId);
        this.craftMode = craft;
        this.playerInv = inv;

        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inv, col + row * 9 + 9, 8 + col * 18, INV_TOP + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inv, col, 8 + col * 18, INV_TOP + 58));
        }

        if (!craft) {
            this.craftSlots = null;
            this.resultSlots = null;
            return;
        }

        this.craftSlots = new TransientCraftingContainer(this, 3, 3);
        this.resultSlots = new ResultContainer();
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                addSlot(new Slot(this.craftSlots, col + row * 3, CRAFT_X + col * 18, CRAFT_Y + row * 18));
            }
        }
        addSlot(new RefillingResultSlot(inv.player, this.craftSlots, this.resultSlots, 0, RESULT_X, RESULT_Y));
    }

    public boolean craftMode() {
        return this.craftMode;
    }

    /** 随身仓库不像箱子有距离限制, 走多远都能开着。 */
    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    // ===== 合成 =====

    /**
     * 结果格。原版 {@link ResultSlot} 已经管好了"扣料 + 返还桶之类的容器物品",
     * 我们只在它扣完之后补一手: 空掉的格子从随身仓库再抓一个回来。
     * <p>
     * 这是"合成终端"和"开在仓库里的工作台"的全部区别 —— 没有它, 每做一次都得重新摆料。
     */
    private final class RefillingResultSlot extends ResultSlot {

        private RefillingResultSlot(Player player, CraftingContainer craft, ResultContainer result, int slot, int x,
            int y) {
            super(player, craft, result, slot, x, y);
        }

        @Override
        public void onTake(Player player, ItemStack stack) {
            // 先记下扣料前每格是什么 —— 扣完就看不出这格原来放的是啥了
            ItemStack[] before = new ItemStack[craftSlots.getContainerSize()];
            for (int i = 0; i < before.length; i++) before[i] = craftSlots.getItem(i).copy();

            super.onTake(player, stack);

            if (player instanceof ServerPlayer sp) refill(sp, before);
        }
    }

    /** 把扣空的格子从仓库补回来。仓库没货就让它空着 —— 配方自然算不出结果, 连做到此为止。 */
    private void refill(ServerPlayer player, ItemStack[] before) {
        PlayerStorage s = StorageService.storage(player);
        boolean took = false;
        for (int i = 0; i < before.length; i++) {
            if (!this.craftSlots.getItem(i).isEmpty()) continue; // 这格还有料(或被换成了空桶), 不动
            ItemStack was = before[i];
            if (was.isEmpty()) continue;
            StorageEntry e = s.byKey(StackKey.of(was));
            if (e == null) continue;
            if (s.extract(e.id(), 1) <= 0) continue;
            this.craftSlots.setItem(i, e.stackOf(1));
            took = true;
        }
        if (took) {
            StorageService.data(player).setDirty();
            StorageService.refresh(player); // 仓库数量变了, 刷新上半屏
        }
    }

    /** 3×3 里的东西一变就重算配方。补料也会走到这里, 所以连做时结果格会自己续上。 */
    @Override
    public void slotsChanged(Container container) {
        if (!this.craftMode) return;
        if (this.playerInv.player instanceof ServerPlayer sp) refreshResult(sp);
    }

    /**
     * 重算结果格并推给客户端。
     * <p>
     * 原版 {@code CraftingMenu.slotChangedCraftingGrid} 干的是同一件事, 但它是 protected static、
     * 只有同包或子类够得着, 而且要一个 {@code ContainerLevelAccess} —— 随身仓库没有方块坐标,
     * 给不出来。所以照着重写一份, 世界直接从玩家身上拿。
     */
    private void refreshResult(ServerPlayer player) {
        Level level = player.level();
        ItemStack result = ItemStack.EMPTY;
        Optional<CraftingRecipe> found = level.getRecipeManager()
            .getRecipeFor(RecipeType.CRAFTING, this.craftSlots, level);
        if (found.isPresent()) {
            CraftingRecipe recipe = found.get();
            if (this.resultSlots.setRecipeUsed(level, player, recipe)) {
                result = recipe.assemble(this.craftSlots, level.registryAccess());
            }
        }
        this.resultSlots.setItem(0, result);
        setRemoteSlot(RESULT_INDEX, result);
        player.connection
            .send(new ClientboundContainerSetSlotPacket(this.containerId, incrementStateId(), RESULT_INDEX, result));
    }

    /** 关界面时同步锁定格; 合成模式下还要把 3×3 里剩的料收回仓库, 免得凭空消失。 */
    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!(player instanceof ServerPlayer sp)) return;
        if (this.craftMode) {
            // 原版工作台是把料扔一地(clearContainer), 这里收进仓库 —— 仓库无上限, 一定收得下,
            // 而且"关个界面东西掉一地"在随身仓库里说不通。
            for (int i = 0; i < this.craftSlots.getContainerSize(); i++) {
                ItemStack left = this.craftSlots.removeItemNoUpdate(i);
                if (!left.isEmpty()) StorageService.deposit(sp, left);
            }
            this.resultSlots.setItem(0, ItemStack.EMPTY);
        }
        StorageService.syncLockedSlots(sp);
    }

    // ===== JEI 一键填料 =====

    /**
     * 按配方从随身仓库(不够再从背包)把料摆进 3×3。JEI 里点配方的 "+" 会走到这。
     * <p>
     * 一轮一轮地填, 每轮给每个需要的格子添一个 —— 也就是"一份配方的量"。某一格凑不齐就把<b>这一轮</b>
     * 已经拿的还回去, 停在上一个完整份数上。这样格子里永远是能凑成整数份的料, 不会出现
     * "八个格有料、第九个空着"这种半吊子状态。
     *
     * @param maxTransfer Shift+点 "+" 时为 true, 尽量多填几份
     * @return 是否至少填成了一份
     */
    public boolean fillFromRecipe(ServerPlayer player, CraftingRecipe recipe, boolean maxTransfer) {
        if (!this.craftMode) return false;

        // 先把现有的料收回仓库: 换配方时别把上一份的料卡在格子里
        for (int i = 0; i < this.craftSlots.getContainerSize(); i++) {
            ItemStack left = this.craftSlots.removeItemNoUpdate(i);
            if (!left.isEmpty()) StorageService.deposit(player, left);
        }

        Ingredient[] plan = layout(recipe);
        int rounds = 0;
        int maxRounds = maxTransfer ? 64 : 1;
        while (rounds < maxRounds) {
            if (!takeOneRound(player, plan)) break;
            rounds++;
        }

        StorageService.data(player).setDirty();
        StorageService.refresh(player);
        broadcastChanges();
        return rounds > 0;
    }

    /**
     * 把配方的配料摆成 3×3 的位置。
     * <p>
     * 有形状的配方必须按它自己的宽高摆 —— 一个 2×2 的配方, 配料表里是 4 项, 但在 3×3 里得放成
     * 左上那个田字, 顺着填会摆成一横排, 配方就对不上了。无形状的怎么放都行, 顺序填。
     */
    private static Ingredient[] layout(CraftingRecipe recipe) {
        Ingredient[] plan = new Ingredient[9];
        NonNullList<Ingredient> ing = recipe.getIngredients();
        if (recipe instanceof ShapedRecipe shaped) {
            int w = shaped.getWidth();
            int h = shaped.getHeight();
            for (int row = 0; row < h && row < 3; row++) {
                for (int col = 0; col < w && col < 3; col++) {
                    int src = row * w + col;
                    if (src < ing.size()) plan[row * 3 + col] = ing.get(src);
                }
            }
        } else {
            int k = 0;
            for (Ingredient one : ing) {
                if (one.isEmpty() || k >= 9) continue;
                plan[k++] = one;
            }
        }
        return plan;
    }

    /** 给每个需要料的格子各添一个。中途凑不齐就把这一轮拿的全还回去, 返回 false。 */
    private boolean takeOneRound(ServerPlayer player, Ingredient[] plan) {
        ItemStack[] taken = new ItemStack[9];
        for (int i = 0; i < 9; i++) {
            if (plan[i] == null || plan[i].isEmpty()) continue;
            ItemStack current = this.craftSlots.getItem(i);
            if (!current.isEmpty() && current.getCount() >= current.getMaxStackSize()) return rollback(player, taken);
            ItemStack one = takeOneFor(player, plan[i], current);
            if (one.isEmpty()) return rollback(player, taken);
            taken[i] = one;
        }
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            if (taken[i] == null) continue;
            ItemStack current = this.craftSlots.getItem(i);
            if (current.isEmpty()) this.craftSlots.setItem(i, taken[i]);
            else current.grow(taken[i].getCount());
            any = true;
        }
        if (any) this.craftSlots.setChanged();
        return any;
    }

    private boolean rollback(ServerPlayer player, ItemStack[] taken) {
        for (ItemStack st : taken) {
            if (st != null && !st.isEmpty()) StorageService.deposit(player, st);
        }
        return false;
    }

    /**
     * 取一个能满足该配料的物品。仓库优先, 仓库没有再从背包里抠。
     * <p>
     * {@code current} 非空时只认<b>同一件</b>物品 —— 一个格子只能放一种, 第二轮不能换成
     * 另一件同样满足配料的东西(比如第一轮橡木板、第二轮桦木板), 那样会堆不到一起。
     */
    private ItemStack takeOneFor(ServerPlayer player, Ingredient ing, ItemStack current) {
        PlayerStorage s = StorageService.storage(player);
        if (!current.isEmpty()) {
            StorageEntry e = s.byKey(StackKey.of(current));
            if (e != null && s.extract(e.id(), 1) > 0) return e.stackOf(1);
            return takeFromInventory(player, st -> ItemStack.isSameItemSameTags(st, current));
        }
        for (StorageEntry e : s.all()) {
            if (!ing.test(e.proto())) continue;
            if (s.extract(e.id(), 1) > 0) return e.stackOf(1);
        }
        return takeFromInventory(player, ing);
    }

    private static ItemStack takeFromInventory(ServerPlayer player, Predicate<ItemStack> match) {
        for (ItemStack st : player.getInventory().items) {
            if (st.isEmpty() || !match.test(st)) continue;
            ItemStack one = st.copyWithCount(1);
            st.shrink(1);
            return one;
        }
        return ItemStack.EMPTY;
    }

    /**
     * Shift+左键。
     * <ul>
     * <li>结果格 = 连做, 做到背包塞不下为止</li>
     * <li>其余格(背包 / 3×3) = 整格存进仓库</li>
     * </ul>
     */
    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        if (!(player instanceof ServerPlayer sp)) return ItemStack.EMPTY;

        if (this.craftMode && index == RESULT_INDEX) return craftAll(sp, slot);

        StorageService.depositToCurrentTab(sp, slot.getItem());
        slot.set(ItemStack.EMPTY);
        slot.setChanged();
        broadcastChanges();
        StorageService.refresh(sp); // 数量变了, 刷新仓库那半边
        return ItemStack.EMPTY;
    }

    /**
     * 结果格连做。
     * <p>
     * 刻意<b>只</b>往背包里塞, 塞不下就停 —— 而不是溢出到仓库。因为补料是从无上限的仓库来的,
     * 一旦允许溢出回仓库, 这个循环就只剩"料耗尽"一个出口, 几万次合成会把服务端卡死。
     * 以背包为闸, 一次最多做满 36 格, 想接着做再点一下。
     */
    private ItemStack craftAll(ServerPlayer player, Slot slot) {
        ItemStack inSlot = slot.getItem();
        ItemStack snapshot = inSlot.copy();
        if (!moveItemStackTo(inSlot, INV_START, INV_END, true)) return ItemStack.EMPTY;
        slot.onQuickCraft(inSlot, snapshot);
        if (inSlot.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        if (inSlot.getCount() == snapshot.getCount()) return ItemStack.EMPTY; // 一个都没塞进去
        slot.onTake(player, inSlot);
        broadcastChanges();
        return snapshot;
    }
}
