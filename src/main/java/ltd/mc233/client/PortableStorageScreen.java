// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
import ltd.mc233.menu.PortableStorageMenu;
import ltd.mc233.net.LockSlotMsg;
import ltd.mc233.net.PageResultMsg;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.net.QueryPageMsg;
import ltd.mc233.net.StorageActionMsg;
import ltd.mc233.net.TabActionMsg;

/**
 * 随身仓库界面。
 * <p>
 * 上半部分那 9×6 的格子<b>不是</b>真正的 Slot —— 它们是按服务端发来的分页数据现画的, 点击走自定义包。
 * 这样仓库能装无限种物品, 而不受 Container 槽位数的限制。下半部分 36 格才是真的玩家背包。
 */
public class PortableStorageScreen extends AbstractContainerScreen<PortableStorageMenu> {

    public static final int COLS = 9;
    public static final int VIS_ROWS = 6; // 与原版大箱子一致
    private static final int SLOT = 18;
    private static final int GRID_X = 8;
    private static final int GRID_Y = 18; // 第一排仓库格的 y
    private static final int BTN_W = 11;
    private static final int BTN_GAP = 13; // 按钮高 + 2px 缝
    private static final int TAB_SZ = 11;
    private static final int TAB_STEP = 13;
    private static final int MAX_TABS = 15;
    private static final int RENAME_W = 140;
    private static final int RENAME_H = 20;

    // ===== 面板尺寸 =====
    // 界面整体是画出来的, 不贴图 —— 像 AE 终端那样: 面板 + 一格格画的槽位 + 面板内的滚动条。
    // 好处是滚动条能放进面板里、宽度随便定, 不受某张 176px 定宽贴图的摆布。
    private static final int PANEL_W = 195;
    private static final int PANEL_H = 222;
    /**
     * 合成模式往右加出来的宽度(3×3 + 结果格那一列)。
     * <p>
     * 刻意加宽而不是加高: 高度方向已经 222px, 再加 60 就是 282 —— GUI 缩放开到 4 时 1080p 只有
     * 270px 可用, 界面会被截掉。宽度那边宽裕得多(1920/4 = 480), 加 59 毫无压力。
     */
    private static final int CRAFT_EXTRA = 59;
    private static final int BAR_X = 175; // 滚动条(面板内, 网格右侧)
    private static final int BAR_W = 12;

    // 原版 GUI 的灰阶, 照着画才不会显得是外来货
    private static final int PANEL_FACE = 0xFFC6C6C6; // 面板主体
    private static final int PANEL_LIGHT = 0xFFFFFFFF; // 左上高光
    private static final int PANEL_SHADOW = 0xFF555555; // 右下阴影
    private static final int SLOT_DARK = 0xFF373737; // 槽位上/左深边
    private static final int SLOT_FACE = 0xFF8B8B8B; // 槽位内部
    private static final int LABEL_COLOR = 0x404040; // 面板上的文字

    // ===== 服务端发来的当前页 =====
    private int total;
    private long[] ids = new long[0];
    private ItemStack[] protos = new ItemStack[0];
    private long[] counts = new long[0];
    private String[] countLabels = new String[0];
    private long lockMask;
    private boolean restockOn = true;
    private int[] tabIds = new int[0];
    private String[] tabNames = new String[0];
    /** 显示顺序 [全部(-1), 自定义...]; 收到新数据时重建, 不每帧分配。 */
    private int[] tabOrder = { -1 };

    // ===== 界面自身状态 =====
    private EditBox search;
    private int rowOffset;
    private String keyword = "";
    private int sortBy; // 0名字 1数量 2类型 3时间
    private boolean sortDesc;
    /** 还没收到过服务端的排序前, 请求里发 -1 表示"用你记住的"。 */
    private boolean sortAdopted;
    /** -2 = 向服务端要它记住的标签; -1=全部, 0=未分类, >=1=自定义。 */
    private int curTab = -2;
    /** "全部"格的子模式(纯客户端偏好): -1=全部, 0=未分类。右键切换, 会话内保留。 */
    private static int allMode = -1;
    /** 收纳模式由服务端记住, 这里只是缓存最近一次收到的值。 */
    private static boolean stackMode;

    private IconButton stackBtn;
    private IconButton sortByBtn;
    private IconButton dirBtn;
    private IconButton searchBtn;
    private IconButton restockBtn;

    private boolean draggingBar;
    /** Shift+左键在仓库里划过 = 批量取出: 取过的格先空着, 松手才统一重排。 */
    private boolean draggingWithdraw;
    private int dragRow = -1; // 拖动中客户端预测的行, 让滑块跟手不回弹
    private long lastScrollMs;
    private long lastTypeMs;
    /**
     * 刚本地切过收纳模式的时刻。在这之后的一小段时间里不采信服务端回包里的 stackMatch ——
     * 切换之前就已经发出去的那些分页请求, 回来时带的还是旧值, 会把按钮闪回去。
     */
    private long stackModeTouchedMs;
    /** 同理: 刚中键锁/解锁过某格, 短时间内不采信回包里的 lockMask。 */
    private long lockMaskTouchedMs;

    private EditBox renameField;
    private int renamingTab; // 0=没在编辑; >=1=正在编辑的标签 id
    private boolean reorderMode; // true=在输入序号而非改名
    private int renameX;
    private int renameY;

    public PortableStorageScreen(PortableStorageMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        this.imageWidth = menu.craftMode() ? PANEL_W + CRAFT_EXTRA : PANEL_W;
        this.imageHeight = PANEL_H;
    }

    // ===== 初始化 =====

    @Override
    protected void init() {
        super.init();
        addRenderableWidget(net.minecraft.client.gui.components.Button.builder(net.minecraft.network.chat.Component.literal("透视"),
            b -> minecraft.setScreen(new BlockHighlightScreen(null))).bounds(Math.max(0, leftPos - 25), topPos + imageHeight - 18, 24, 16).build());

        // 搜索框在顶栏右侧(AE 终端就是这个位置), 左边留给标题
        this.search = new EditBox(this.font, this.leftPos + 99, this.topPos + 7, PANEL_W - 108, 10, Component.empty());
        this.search.setBordered(false);
        this.search.setMaxLength(64);
        this.search.setValue(this.keyword);
        this.search.setResponder(s -> this.lastTypeMs = System.currentTimeMillis());
        addRenderableWidget(this.search);
        if (PsConfig.autoFocusSearch()) setInitialFocus(this.search);

        int bx = this.leftPos - BTN_W - 2; // 一列悬浮按钮贴在面板左外缘
        int by = this.topPos + 4;

        this.stackBtn = addRenderableWidget(
            new IconButton(bx, by, BTN_W, 0, () -> sendGridAction(
                stackMode ? StorageActionMsg.QUICK_STACK : StorageActionMsg.QUICK_DEPOSIT_ALL,
                0L)));
        this.stackBtn.tip = () -> (stackMode ? "匹配已有物品" : "全部收纳") + "\n左键收纳, 右键切换模式";

        this.sortByBtn = addRenderableWidget(new IconButton(bx, by + BTN_GAP, BTN_W, sortByIcon(), () -> {
            this.sortBy = (this.sortBy + 1) % 4;
            updateButtons();
            requestWindow(0);
        }));
        this.sortByBtn.tip = () -> "排序: "
            + switch (this.sortBy) {
                case 1 -> "数量";
                case 2 -> "类型";
                case 3 -> "时间";
                default -> "名字";
            };

        this.dirBtn = addRenderableWidget(new IconButton(bx, by + BTN_GAP * 2, BTN_W, dirIcon(), () -> {
            this.sortDesc = !this.sortDesc;
            updateButtons();
            requestWindow(0);
        }));
        this.dirBtn.tip = () -> this.sortDesc ? "降序" : "升序";

        this.searchBtn = addRenderableWidget(new IconButton(bx, by + BTN_GAP * 3, BTN_W, searchIcon(), () -> {
            PsConfig.setAutoFocusSearch(!PsConfig.autoFocusSearch()); // 立刻写回配置文件, 重启仍记住
            setFocused(PsConfig.autoFocusSearch() ? this.search : null);
            updateButtons();
        }));
        this.searchBtn.tip = () -> PsConfig.autoFocusSearch() ? "自动聚焦: 开" : "自动聚焦: 关";

        this.restockBtn = addRenderableWidget(new IconButton(bx, by + BTN_GAP * 4, BTN_W, restockIcon(), () -> {
            this.restockOn = !this.restockOn; // 乐观更新, 服务端回包会确认
            updateButtons();
            PsNetwork.toServer(new ltd.mc233.net.PsActionMsg(ltd.mc233.net.PsActionMsg.TOGGLE_RESTOCK));
        }));
        this.restockBtn.tip = () -> this.restockOn ? "自动补货: 开(只补中键锁定的格)" : "自动补货: 关";

        requestWindow(0);
    }

    private int encodeSort() {
        return this.sortBy * 2 + (this.sortDesc ? 1 : 0);
    }

    private int sortByIcon() {
        return switch (this.sortBy) {
            case 1 -> 2;
            case 2 -> 3;
            case 3 -> 10;
            default -> 1;
        };
    }

    private int dirIcon() {
        return this.sortDesc ? 5 : 4;
    }

    private int searchIcon() {
        return PsConfig.autoFocusSearch() ? 6 : 7;
    }

    private int restockIcon() {
        return this.restockOn ? 8 : 9;
    }

    private void updateButtons() {
        if (this.stackBtn != null) {
            // 全部收纳=常态深灰; 仅补充已有=深绿(呼应"只收仓库已有的种类")
            this.stackBtn.tint = stackMode ? 0xFF1E7D32 : IconButton.ICON;
        }
        if (this.sortByBtn != null) this.sortByBtn.icon = sortByIcon();
        if (this.dirBtn != null) this.dirBtn.icon = dirIcon();
        if (this.searchBtn != null) this.searchBtn.icon = searchIcon();
        if (this.restockBtn != null) this.restockBtn.icon = restockIcon();
    }

    // ===== 请求 / 收数据 =====

    private void requestWindow(int rowOff) {
        int maxRow = maxRowOffset();
        this.rowOffset = Math.max(0, Math.min(rowOff, maxRow));
        PsNetwork.toServer(
            new QueryPageMsg(
                this.keyword,
                this.rowOffset * COLS,
                VIS_ROWS * COLS * 2,
                this.sortAdopted ? encodeSort() : -1,
                this.curTab));
    }

    private int maxRowOffset() {
        int rows = (int) Math.ceil(this.total / (double) COLS);
        return Math.max(0, rows - VIS_ROWS);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        if (this.renameField != null) this.renameField.tick();

        // 拖动批量取出期间冻结刷新: 取过的格保持空着, 松手后统一重排
        if (!this.draggingWithdraw) {
            PageResultMsg p = ClientPageState.poll();
            if (p != null) accept(p);
        }

        // 输入防抖: 停手 150ms 再搜, 免得每敲一个字就发一次请求
        if (this.lastTypeMs != 0 && System.currentTimeMillis() - this.lastTypeMs > 150) {
            this.lastTypeMs = 0;
            String t = this.search.getValue().toLowerCase();
            if (!t.equals(this.keyword)) {
                this.keyword = t;
                requestWindow(0);
            }
        }
    }

    private void accept(PageResultMsg p) {
        this.total = p.total();
        this.ids = p.ids();
        this.protos = p.protos();
        this.counts = p.counts();
        if (System.currentTimeMillis() - this.lockMaskTouchedMs > 500) this.lockMask = p.lockMask();
        this.restockOn = p.restock();
        // 刚本地翻过就先不采信: 这一包可能是切换之前发出去的请求的回音, 带的是旧值
        if (System.currentTimeMillis() - this.stackModeTouchedMs > 500) stackMode = p.stackMatch();
        this.curTab = p.curTab();
        if (p.curTab() <= 0) allMode = p.curTab(); // 停在"全部/未分类"时同步子模式偏好
        this.tabIds = p.tabIds();
        this.tabNames = p.tabNames();

        int[] order = new int[1 + this.tabIds.length];
        order[0] = -1; // "全部"永远在第一格
        System.arraycopy(this.tabIds, 0, order, 1, this.tabIds.length);
        this.tabOrder = order;

        if (!this.draggingBar) this.rowOffset = p.offset() / COLS; // 拖动中不让异步包把滑块拽回去
        this.sortBy = p.sort() / 2;
        this.sortDesc = p.sort() % 2 == 1;
        this.sortAdopted = true;
        updateButtons();

        this.countLabels = new String[this.counts.length];
        for (int i = 0; i < this.counts.length; i++) this.countLabels[i] = abbrev(this.counts[i]);
    }

    private void sendGridAction(int action, long id) {
        PsNetwork.toServer(new StorageActionMsg(action, id, this.keyword, this.rowOffset * COLS));
    }

    // ===== 渲染 =====

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        renderBackground(g);
        super.render(g, mouseX, mouseY, partialTick);

        drawTabs(g);
        if (this.renamingTab >= 1 && this.renameField != null) drawRenamePopup(g, mouseX, mouseY, partialTick);

        String tip = buttonTip(mouseX, mouseY);
        if (tip == null) tip = tabTip(mouseX, mouseY);
        if (tip != null) {
            List<Component> lines = new ArrayList<>();
            for (String line : tip.split("\n")) lines.add(Component.literal(line));
            g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
        } else {
            drawHoveredStorageTooltip(g, mouseX, mouseY);
            renderTooltip(g, mouseX, mouseY); // 背包那 36 格的原版 tooltip
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        int l = this.leftPos;
        int t = this.topPos;

        drawPanel(g, l, t, this.imageWidth, this.imageHeight);

        // 仓库网格: 6×9 个空槽位。里面的物品由 renderLabels 画在上面。
        for (int row = 0; row < VIS_ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                drawSlot(g, l + GRID_X + col * SLOT, t + GRID_Y + row * SLOT);
            }
        }
        // 玩家背包那 36 格是真 Slot, 直接照它们的坐标画框, 保证永远对齐
        for (Slot s : this.menu.slots) drawSlot(g, l + s.x, t + s.y);

        // 搜索框: 原版那种"凹进去"的输入框(EditBox 自带边框已关)
        g.fill(l + 96, t + 4, l + PANEL_W - 7, t + 17, SLOT_DARK);
        g.fill(l + 97, t + 5, l + PANEL_W - 8, t + 16, 0xFF000000);

        drawScrollBar(g, l, t);
    }

    /** 原版风格的面板: 主体浅灰 + 左上高光 + 右下阴影。 */
    private static void drawPanel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL_FACE);
        g.fill(x, y, x + w, y + 1, PANEL_LIGHT); // 上
        g.fill(x, y, x + 1, y + h, PANEL_LIGHT); // 左
        g.fill(x + w - 1, y + 1, x + w, y + h, PANEL_SHADOW); // 右
        g.fill(x + 1, y + h - 1, x + w, y + h, PANEL_SHADOW); // 下
    }

    /**
     * 原版风格的物品格。传进来的 (x,y) 是<b>物品</b>那 16×16 的左上角, 边框往外扩 1px ——
     * 和原版 Slot 坐标的含义一致, 所以直接拿 Slot.x/y 调用就能对齐。
     */
    private static void drawSlot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, SLOT_DARK); // 上/左深边
        g.fill(x, y, x + 17, y + 17, PANEL_LIGHT); // 下/右白边
        g.fill(x, y, x + 16, y + 16, SLOT_FACE); // 格内
    }

    private void drawScrollBar(GuiGraphics g, int l, int t) {
        int barX = l + BAR_X;
        int barTop = t + GRID_Y;
        int barH = VIS_ROWS * SLOT;

        // 槽: 和物品格一样内凹
        g.fill(barX - 1, barTop - 1, barX + BAR_W - 1, barTop + barH - 1, SLOT_DARK);
        g.fill(barX, barTop, barX + BAR_W - 1, barTop + barH - 1, PANEL_LIGHT);
        g.fill(barX, barTop, barX + BAR_W - 2, barTop + barH - 2, SLOT_DARK);

        // 滑块: 凸起的小方块。拖动中用客户端预测行画 → 跟手, 不被异步回包拽回去。
        int maxRow = maxRowOffset();
        int shownRow = (this.draggingBar && this.dragRow >= 0) ? this.dragRow : this.rowOffset;
        int knobH = 15;
        int knobY = barTop + (maxRow == 0 ? 0 : (int) ((barH - knobH - 2) * (shownRow / (double) maxRow)));
        int knobW = BAR_W - 2;
        g.fill(barX, knobY, barX + knobW, knobY + knobH, PANEL_FACE);
        g.fill(barX, knobY, barX + knobW, knobY + 1, PANEL_LIGHT);
        g.fill(barX, knobY, barX + 1, knobY + knobH, PANEL_LIGHT);
        g.fill(barX + knobW - 1, knobY, barX + knobW, knobY + knobH, PANEL_SHADOW);
        g.fill(barX, knobY + knobH - 1, barX + knobW, knobY + knobH, PANEL_SHADOW);
    }

    /** 注意: 这里的坐标是界面内的相对坐标(外层已经平移到 leftPos/topPos)。 */
    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(this.font, "随身仓库", GRID_X, 6, LABEL_COLOR, false);
        // 条目数, 放在仓库网格与玩家背包之间那条空隙里(原版"物品栏"那行的位置)
        g.drawString(this.font, "共 " + this.total + " 种", GRID_X, 128, LABEL_COLOR, false);

        int n = Math.min(this.ids.length, VIS_ROWS * COLS);
        for (int i = 0; i < n; i++) {
            ItemStack stack = this.protos[i];
            if (stack == null || stack.isEmpty()) continue;
            int x = GRID_X + (i % COLS) * SLOT;
            int y = GRID_Y + (i / COLS) * SLOT;
            g.renderItem(stack, x, y);
            g.renderItemDecorations(this.font, stack, x, y, this.countLabels[i]);
        }

        if (this.menu.craftMode()) {
            g.drawString(this.font, "合成", PortableStorageMenu.CRAFT_X, 16, LABEL_COLOR, false);
            drawDownArrow(g, PortableStorageMenu.RESULT_X + 8, PortableStorageMenu.CRAFT_Y + 56);
        }

        // 锁定标记画在最后, 盖在物品图标之上。
        // 只认背包那 36 格: 合成格自己的 slotIndex 也是 0..8, 不挡掉的话中键锁了快捷栏第 3 格,
        // 合成区第 3 格也会跟着亮个锁。
        for (Slot s : this.menu.slots) {
            if (!isInvSlot(s)) continue;
            if ((this.lockMask & (1L << s.getSlotIndex())) != 0) drawLockMarker(g, s.x, s.y);
        }
    }

    /** 这个格子是不是玩家背包的格(而不是合成格)。锁定只对背包有意义。 */
    private boolean isInvSlot(Slot s) {
        return this.minecraft != null && this.minecraft.player != null
            && s.container == this.minecraft.player.getInventory();
    }

    /** 3×3 指向结果格的那个下箭头。 */
    private static void drawDownArrow(GuiGraphics g, int cx, int y) {
        final int c = 0xFF6E6E6E;
        g.fill(cx - 1, y, cx + 2, y + 7, c); // 竖杆
        for (int i = 0; i < 4; i++) g.fill(cx - 3 + i, y + 7 + i, cx + 4 - i, y + 8 + i, c); // 箭头
    }

    /** 锁定标记: 整格淡金高亮 + 右上角小挂锁, 在任何物品上都读得清。 */
    private void drawLockMarker(GuiGraphics g, int x, int y) {
        final int gold = 0xFFFFD24D;
        final int dark = 0xFF231A00;
        g.fill(x, y, x + 16, y + 16, 0x33FFD24D);
        g.fill(x + 8, y, x + 16, y + 9, 0xC8202020); // 徽标深色底
        int bx = x + 9;
        int by = y + 1;
        g.fill(bx + 1, by, bx + 5, by + 1, gold); // 锁环顶
        g.fill(bx + 1, by, bx + 2, by + 4, gold); // 锁环左
        g.fill(bx + 4, by, bx + 5, by + 4, gold); // 锁环右
        g.fill(bx, by + 3, bx + 6, by + 8, gold); // 锁体
        g.fill(bx + 2, by + 5, bx + 4, by + 7, dark); // 锁孔
    }

    private void drawHoveredStorageTooltip(GuiGraphics g, int mouseX, int mouseY) {
        int idx = gridIndexAt(mouseX, mouseY);
        if (idx < 0 || idx >= Math.min(this.ids.length, VIS_ROWS * COLS)) return;
        ItemStack stack = this.protos[idx];
        if (stack == null || stack.isEmpty()) return;
        List<Component> lines = new ArrayList<>(
            stack.getTooltipLines(
                this.minecraft.player,
                this.minecraft.options.advancedItemTooltips ? TooltipFlag.Default.ADVANCED : TooltipFlag.Default.NORMAL));
        lines.add(Component.literal("§7数量: " + this.counts[idx]));
        g.renderComponentTooltip(this.font, lines, mouseX, mouseY);
    }

    private void drawRenamePopup(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int px = this.renameX;
        int py = this.renameY;
        g.fill(px - 4, py - 15, px + RENAME_W + 4, py + RENAME_H + 4, 0xF01A1A1A);
        g.fill(px - 4, py - 15, px + RENAME_W + 4, py - 14, 0xFF5A5A5A);
        g.fill(px - 4, py + RENAME_H + 3, px + RENAME_W + 4, py + RENAME_H + 4, 0xFF5A5A5A);
        String title = this.reorderMode ? ("输入新序号 1-" + this.tabIds.length + "  §7回车确定 / Esc 取消")
            : "重命名标签  §7回车确定 / Esc 取消";
        g.drawString(this.font, title, px, py - 12, 0xFFFFFF, false);
        g.fill(px, py, px + RENAME_W, py + RENAME_H, 0xFF000000);
        g.fill(px + 1, py + 1, px + RENAME_W - 1, py + RENAME_H - 1, 0xFF2B2B2B);
        this.renameField.render(g, mouseX, mouseY, partialTick);
    }

    // ===== 标签列 =====

    private int tabColX() {
        return this.leftPos + this.imageWidth + 2; // 滚动条已经挪进面板里了, 标签列紧贴面板右外缘
    }

    private boolean hasPlusButton() {
        return this.tabIds.length < MAX_TABS;
    }

    private void drawTabs(GuiGraphics g) {
        int x = tabColX();
        int y = this.topPos + 4;
        for (int i = 0; i < this.tabOrder.length; i++) {
            boolean isAll = this.tabOrder[i] == -1;
            // "全部"在 全部(-1)/未分类(0) 两种视图下都算激活(未分类是它的子视图)
            boolean active = isAll ? this.curTab <= 0 : this.tabOrder[i] == this.curTab;
            drawTabButton(g, x, y, isAll ? null : tabLabelAt(i), active, isAll);
            y += TAB_STEP;
        }
        if (hasPlusButton()) drawTabButton(g, x, y, "+", false, false);
    }

    private void drawTabButton(GuiGraphics g, int x, int y, String label, boolean active, boolean gridIcon) {
        int w = TAB_SZ;
        int h = TAB_SZ;
        // 选中的标签用亮面, 未选的用暗一档的格子灰 —— 靠明暗区分, 不靠颜色
        g.fill(x, y, x + w, y + h, active ? IconButton.ACTIVE : IconButton.FILL);
        g.fill(x, y, x + w, y + 1, IconButton.LIGHT);
        g.fill(x, y, x + 1, y + h, IconButton.LIGHT);
        g.fill(x, y + h - 1, x + w, y + h, IconButton.DARK);
        g.fill(x + w - 1, y, x + w, y + h, IconButton.DARK);

        if (gridIcon) { // "全部" = 2×2 小方格
            g.fill(x + 2, y + 2, x + 5, y + 5, IconButton.DARK);
            g.fill(x + 6, y + 2, x + 9, y + 5, IconButton.DARK);
            g.fill(x + 2, y + 6, x + 5, y + 9, IconButton.DARK);
            g.fill(x + 6, y + 6, x + 9, y + 9, IconButton.DARK);
        } else {
            int tw = this.font.width(label);
            g.drawString(this.font, label, x + (w - tw) / 2 + 1, y + 2, LABEL_COLOR, false);
        }
    }

    /** 自定义标签按位置编号(1..N), 改过名则显示名字首字。 */
    private String tabLabelAt(int orderIndex) {
        String name = tabNameOf(this.tabOrder[orderIndex]);
        if (name != null && !name.isEmpty()) return name.substring(0, 1);
        return String.valueOf(orderIndex); // 顺序是[全部, 自定义...], 自定义从 index 1 起 → 编号即 index
    }

    private String tabNameOf(int tabId) {
        for (int i = 0; i < this.tabIds.length; i++) {
            if (this.tabIds[i] == tabId) {
                String nm = this.tabNames[i];
                return (nm == null || nm.isEmpty()) ? null : nm;
            }
        }
        return null;
    }

    /** 鼠标所在的标签行: 0..order.length-1 是标签, order.length 是加号; 不在列上返回 MIN_VALUE。 */
    private int hitTabSlot(double mx, double my) {
        int x = tabColX();
        if (mx < x || mx >= x + TAB_SZ) return Integer.MIN_VALUE;
        int rel = (int) my - (this.topPos + 4);
        if (rel < 0) return Integer.MIN_VALUE;
        int idx = rel / TAB_STEP;
        if (rel % TAB_STEP > TAB_SZ) return Integer.MIN_VALUE;
        int maxIdx = this.tabOrder.length - 1 + (hasPlusButton() ? 1 : 0);
        return idx > maxIdx ? Integer.MIN_VALUE : idx;
    }

    private String tabTip(int mx, int my) {
        int hit = hitTabSlot(mx, my);
        if (hit == Integer.MIN_VALUE) return null;
        if (hit == this.tabOrder.length) return "新建标签";
        int tid = this.tabOrder[hit];
        if (tid == -1) return allMode == 0 ? "未分类 · 右键切回全部" : "全部 · 右键看未分类";
        String nm = tabNameOf(tid);
        return nm != null ? nm : "标签 " + hit;
    }

    private String buttonTip(int mx, int my) {
        for (IconButton b : new IconButton[] { this.stackBtn, this.sortByBtn, this.dirBtn, this.searchBtn,
            this.restockBtn }) {
            if (b != null && b.tip != null && b.isOver(mx, my)) return b.tip.get();
        }
        return null;
    }

    // ===== 鼠标 =====

    private int scrollBarX() {
        return this.leftPos + BAR_X;
    }

    private boolean inScrollbar(double mx, double my) {
        int barTop = this.topPos + GRID_Y;
        return mx >= scrollBarX() && mx < scrollBarX() + BAR_W && my >= barTop && my < barTop + VIS_ROWS * SLOT;
    }

    /** 鼠标在仓库网格上对应的下标; 不在网格上返回 -1。 */
    private int gridIndexAt(double mx, double my) {
        int relX = (int) mx - this.leftPos - GRID_X;
        int relY = (int) my - this.topPos - GRID_Y;
        if (relX < 0 || relY < 0) return -1;
        int col = relX / SLOT;
        int row = relY / SLOT;
        if (col >= COLS || row >= VIS_ROWS) return -1;
        return row * COLS + col;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        // 改名框开着时: 框内点击交给它, 框外点击=确认并关闭
        if (this.renamingTab >= 1) {
            if (inRenameBox(mx, my)) return this.renameField.mouseClicked(mx, my, button);
            endRename(true);
            return true;
        }

        if (handleTabColumnClick(mx, my, button)) return true;

        // 右键收纳按钮 = 切换收纳模式。本地先翻(乐观更新), 再发包让服务端持久化。
        // 不这么做的话按钮要等一个网络往返才变色, 而旁边四个按钮都是点了就变, 独它慢半拍。
        if (button == 1 && this.stackBtn != null && this.stackBtn.isOver(mx, my)) {
            stackMode = !stackMode;
            this.stackModeTouchedMs = System.currentTimeMillis();
            updateButtons();
            sendGridAction(StorageActionMsg.TOGGLE_STACK_MODE, 0L);
            playClick();
            return true;
        }

        // 中键 = 锁定/解锁鼠标下的背包格。同样本地先翻, 锁标记立刻出现/消失。
        // 合成格不参与 —— 它们的 slotIndex 和快捷栏撞号, 锁过去等于锁错格。
        if (button == 2) {
            Slot s = slotUnderMouse(mx, my);
            if (s != null && isInvSlot(s)) {
                int slot = s.getSlotIndex();
                if (slot >= 0 && slot < 64) {
                    this.lockMask ^= 1L << slot;
                    this.lockMaskTouchedMs = System.currentTimeMillis();
                }
                PsNetwork.toServer(new LockSlotMsg(slot));
                return true;
            }
        }

        if (button == 0 && inScrollbar(mx, my)) {
            this.draggingBar = true;
            scrollToMouse(my);
            return true;
        }

        boolean handled = super.mouseClicked(mx, my, button);

        int idx = gridIndexAt(mx, my);
        if (idx < 0) return handled;
        boolean onItem = idx < this.ids.length;
        ItemStack carried = this.menu.getCarried();

        // 右键仓库物品: 始终"取一个到光标"(可连点累加同种), 不因手上有东西改成存回
        if (button == 1 && onItem) {
            sendGridAction(StorageActionMsg.TAKE_ONE, this.ids[idx]);
            return true;
        }
        // 左键且手上拿着东西 → 整组存入
        if (!carried.isEmpty()) {
            if (button == 0) sendGridAction(StorageActionMsg.DEPOSIT_CURSOR, 0L);
            return true;
        }
        if (button == 0 && onItem) {
            if (hasShiftDown()) { // Shift+左键: 取进背包, 并进入"划过批量取出"
                this.draggingWithdraw = true;
                withdrawAt(idx);
            } else {
                sendGridAction(StorageActionMsg.TAKE_STACK, this.ids[idx]);
            }
            return true;
        }
        return handled;
    }

    private boolean handleTabColumnClick(double mx, double my, int button) {
        int hit = hitTabSlot(mx, my);
        if (hit == Integer.MIN_VALUE) return false;

        if (hit == this.tabOrder.length) { // 加号
            if (button == 0) PsNetwork.toServer(new TabActionMsg(TabActionMsg.CREATE, 0, ""));
            return true;
        }
        int tid = this.tabOrder[hit];
        boolean holding = !this.menu.getCarried().isEmpty();

        if (button == 2) { // 中键: 输入序号改排序
            if (tid >= 1) openTabInput(tid, true, String.valueOf(hit), 2);
            return true;
        }
        if (button == 1) { // 右键
            if (tid == -1) {
                if (!holding) { // "全部"格右键 = 在 全部/未分类 之间切
                    allMode = (allMode == 0 ? -1 : 0);
                    switchTab(allMode);
                }
            } else if (tid >= 1) {
                if (hasShiftDown()) PsNetwork.toServer(new TabActionMsg(TabActionMsg.DELETE, tid, ""));
                else openTabInput(tid, false, defaultString(tabNameOf(tid)), 16);
            }
            return true;
        }
        if (button == 0) {
            if (holding) PsNetwork.toServer(new TabActionMsg(TabActionMsg.ASSIGN_CURSOR, tid, ""));
            else switchTab(tid == -1 ? allMode : tid);
        }
        return true;
    }

    private static String defaultString(String s) {
        return s == null ? "" : s;
    }

    private void switchTab(int tab) {
        this.curTab = tab;
        requestWindow(0);
    }

    private Slot slotUnderMouse(double mx, double my) {
        for (Slot s : this.menu.slots) {
            if (mx >= this.leftPos + s.x && mx < this.leftPos + s.x + 16
                && my >= this.topPos + s.y
                && my < this.topPos + s.y + 16)
                return s;
        }
        return null;
    }

    /** 取出该格到背包, 并把本地这一格置空(拖动中冻结刷新, 保持空着)。 */
    private void withdrawAt(int idx) {
        if (idx < 0 || idx >= this.protos.length) return;
        ItemStack st = this.protos[idx];
        if (st == null || st.isEmpty()) return;
        sendGridAction(StorageActionMsg.TAKE_TO_INV, this.ids[idx]);
        this.protos[idx] = ItemStack.EMPTY;
    }

    /** 结束批量取出: 解冻, 丢掉拖动中攒下的刷新, 按当前排序统一重排。 */
    private void endWithdrawDrag() {
        if (!this.draggingWithdraw) return;
        this.draggingWithdraw = false;
        ClientPageState.discard();
        requestWindow(this.rowOffset);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (this.draggingBar) {
            scrollToMouse(my);
            return true;
        }
        if (this.draggingWithdraw) {
            if (button == 0 && hasShiftDown()) withdrawAt(gridIndexAt(mx, my)); // 划过谁取谁
            else endWithdrawDrag();
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == 0) {
            // 松手补一发最终位置(拖动中因节流可能没请求到位)
            if (this.draggingBar && this.dragRow >= 0 && this.dragRow != this.rowOffset) requestWindow(this.dragRow);
            this.draggingBar = false;
            this.dragRow = -1;
            endWithdrawDrag();
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        if (delta != 0) {
            requestWindow(this.rowOffset + (delta > 0 ? -1 : 1));
            return true;
        }
        return super.mouseScrolled(mx, my, delta);
    }

    private void scrollToMouse(double my) {
        int maxRow = maxRowOffset();
        if (maxRow <= 0) return;
        int barTop = this.topPos + GRID_Y;
        int barH = VIS_ROWS * SLOT;
        // 以滑块中心对准鼠标: 减去半个滑块高, 再按可移动行程归一化
        double frac = (my - barTop - 7) / (double) (barH - 17);
        frac = Math.max(0, Math.min(1, frac));
        int row = (int) Math.round(frac * maxRow);
        this.dragRow = row; // 滑块立刻跟到这里(客户端预测)

        // 节流: 快速拖动时别逐行狂发请求(约 60ms 一次), 松手再补最终位置
        long now = System.currentTimeMillis();
        if (row != this.rowOffset && now - this.lastScrollMs >= 60) {
            this.lastScrollMs = now;
            requestWindow(row);
        }
    }

    private void playClick() {
        this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    // ===== 键盘 =====

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (this.renamingTab >= 1) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) endRename(true);
            else if (key == GLFW.GLFW_KEY_ESCAPE) endRename(false);
            else this.renameField.keyPressed(key, scan, mods);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            this.lastTypeMs = 0;
            this.keyword = this.search.getValue().toLowerCase();
            requestWindow(0);
            return true;
        }
        // 背包键(默认 E)在这个界面里有两种含义, 按"搜索框里有没有字"来分:
        // - 已经在搜索(框里有字): 这一下是想打字, 吞掉, 字符由随后的 charTyped 送进输入框。
        //   否则搜"egg"打到 e 界面就没了。
        // - 搜索框是空的(刚开界面还没打字): 按原版习惯再按一次关掉界面。
        //   注意搜索框默认是聚焦的, 所以不能只看聚焦状态 —— 那样永远关不掉。
        if (this.minecraft.options.keyInventory.isActiveAndMatches(InputConstants.getKey(key, scan))) {
            if (this.search != null && this.search.isFocused() && !this.search.getValue().isEmpty()) return true;
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (this.renamingTab >= 1) {
            if (this.reorderMode && !Character.isDigit(c)) return true; // 序号只收数字
            return this.renameField.charTyped(c, mods);
        }
        return super.charTyped(c, mods);
    }

    // ===== 标签改名 / 改序号 =====

    private void openTabInput(int tabId, boolean reorder, String initial, int maxLen) {
        this.renamingTab = tabId;
        this.reorderMode = reorder;
        this.renameX = this.leftPos + GRID_X + (COLS * SLOT - RENAME_W) / 2;
        this.renameY = this.topPos + GRID_Y + 30;
        this.renameField = new EditBox(
            this.font,
            this.renameX + 3,
            this.renameY + 6,
            RENAME_W - 6,
            RENAME_H - 6,
            Component.empty());
        this.renameField.setBordered(false); // 用上面自绘的面板, 免得双框
        this.renameField.setMaxLength(maxLen);
        this.renameField.setValue(initial);
        this.renameField.setFocused(true);
    }

    private void endRename(boolean save) {
        if (save && this.renamingTab >= 1 && this.renameField != null) {
            String t = this.renameField.getValue().trim();
            if (!t.isEmpty()) {
                PsNetwork.toServer(
                    new TabActionMsg(
                        this.reorderMode ? TabActionMsg.REORDER : TabActionMsg.RENAME,
                        this.renamingTab,
                        t));
            }
        }
        this.renamingTab = 0;
        this.reorderMode = false;
        this.renameField = null;
    }

    private boolean inRenameBox(double mx, double my) {
        return this.renamingTab >= 1 && mx >= this.renameX
            && mx < this.renameX + RENAME_W
            && my >= this.renameY
            && my < this.renameY + RENAME_H;
    }

    // ===== 工具 =====

    static String abbrev(long n) {
        if (n >= 1_000_000L) return String.format("%.1fM", n / 1_000_000.0);
        if (n >= 1_000L) return String.format("%.1fK", n / 1_000.0);
        return Long.toString(n);
    }
}
