// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import com.mojang.blaze3d.vertex.PoseStack;
import ltd.mc233.PsConfig;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Registry;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import org.lwjgl.glfw.GLFW;

final class BlockHighlightScreen extends Screen {
    private record Entry(Block block, String id, String name) {}
    private final Block targetedBlock;
    private final List<Entry> catalog = new ArrayList<>();
    private final List<Entry> matches = new ArrayList<>();
    private final List<Button> slots = new ArrayList<>();
    private EditBox search;
    private Button previous, next, action, masterToggle, nightVisionToggle;
    private RangeSlider range;
    private boolean adding;
    private String mainSearch = "";
    private int mainPage, page, left, top, panelWidth, rows;

    BlockHighlightScreen(Block targetedBlock) {
        super(new TextComponent("方块透视"));
        this.targetedBlock = targetedBlock;
        for (Block block : Registry.BLOCK) {
            if (BlockHighlights.selectable(block))
                catalog.add(new Entry(block, Registry.BLOCK.getKey(block).toString(), block.getName().getString()));
        }
        catalog.sort(Comparator.comparing(Entry::id));
    }

    @Override
    protected void init() {
        String query = search == null ? "" : search.getValue();
        slots.clear();
        rows = Math.max(1, Math.min(7, (height - 107) / 21));
        panelWidth = Math.min(216, width - 16);
        left = (width - panelWidth) / 2;
        top = (height - 102 - rows * 21) / 2;
        search = addButton(new EditBox(font, left, top + 1, panelWidth, 16, new TextComponent("搜索方块")));
        search.setMaxLength(128);
        search.setValue(query);
        int w = (panelWidth - 5) / 2;
        for (int i = 0; i < rows * 2; i++) {
            final int index = i;
            slots.add(button(left + (i / rows) * (w + 5), top + 25 + (i % rows) * 21, w, "", () -> {
                Entry entry = matches.get(page * slots.size() + index);
                if (adding) editColor(entry);
                else {
                    BlockHighlights.toggle(entry.block());
                    refresh();
                }
            }));
        }
        int y = top + 28 + rows * 21;
        previous = button(left, y, 27, "<", () -> changePage(-1));
        action = button(left + 31, y, 54, "", this::switchMode);
        Button nonEmpty = addButton(new Button(left + 89, y, panelWidth - 120, 20, nonEmptyLabel(), button -> {
            PsConfig.setNonEmptyChestsOnly(!PsConfig.nonEmptyChestsOnly());
            BlockHighlights.invalidate();
            button.setMessage(nonEmptyLabel());
        }));
        nonEmpty.active = minecraft.getSingleplayerServer() != null;
        next = button(left + panelWidth - 27, y, 27, ">", () -> changePage(1));
        range = addButton(new RangeSlider(left, y + 23, panelWidth));
        int footerWidth = (panelWidth - 15) / 4;
        int footerStep = footerWidth + 5;
        masterToggle = button(left, y + 46, footerWidth, "", () -> {
            PsConfig.setBlockHighlightsEnabled(!PsConfig.blockHighlightsEnabled());
            BlockHighlights.invalidate();
            refresh();
        });
        nightVisionToggle = button(left + footerStep, y + 46, footerWidth, "", () -> {
            PsConfig.setNightVisionOverride(!PsConfig.nightVisionOverride());
            updateNightVisionLabel();
        });
        button(left + footerStep * 2, y + 46, footerWidth, "选准星", () -> {
            BlockHighlights.toggle(targetedBlock);
            if (adding) switchMode();
            search.setValue(Registry.BLOCK.getKey(targetedBlock).toString());
            refresh();
        }).active = targetedBlock != null;
        button(left + footerStep * 3, y + 46, footerWidth, "完成", this::onClose);
        updateNightVisionLabel();
        search.setResponder(text -> { page = 0; refresh(); });
        refresh();
    }

    private TextComponent nonEmptyLabel() {
        String state = minecraft.getSingleplayerServer() == null ? "单人可用" : (PsConfig.nonEmptyChestsOnly() ? "开" : "关");
        return new TextComponent("仅非空箱 " + state);
    }

    private void updateNightVisionLabel() {
        nightVisionToggle.setMessage(new TextComponent(PsConfig.nightVisionOverride() ? "夜视 开" : "夜视 关"));
    }

    private Button button(int x, int y, int w, String text, Runnable click) {
        return addButton(new Button(x, y, w, 20, new TextComponent(text), b -> click.run()));
    }

    private void switchMode() {
        if (!adding) {
            mainSearch = search.getValue();
            mainPage = page;
            adding = true;
            page = 0;
        } else {
            adding = false;
            search.setValue(mainSearch);
            page = mainPage;
        }
        refresh();
    }

    void colorSaved() {
        if (adding) switchMode();
        minecraft.setScreen(this);
    }

    private void editColor(Entry entry) {
        minecraft.setScreen(new BlockColorScreen(this, entry.id(), entry.name()));
    }

    private void refresh() {
        String q = search.getValue().trim().toLowerCase(Locale.ROOT);
        matches.clear();
        for (Entry entry : catalog) {
            if (adding == PsConfig.tracksBlock(entry.id())) continue;
            if (entry.id().contains(q) || entry.name().toLowerCase(Locale.ROOT).contains(q)) matches.add(entry);
        }
        page = Math.max(0, Math.min(page, pages() - 1));
        for (int i = 0; i < slots.size(); i++) {
            Button slot = slots.get(i);
            int at = page * slots.size() + i;
            slot.visible = at < matches.size();
            if (slot.visible) {
                Entry e = matches.get(at);
                String suffix = adding ? "" : (PsConfig.highlightedBlocks().contains(e.id()) ? " 开" : " 关");
                String name = font.plainSubstrByWidth(e.name(), slot.getWidth() - 18 - font.width(suffix));
                slot.setMessage(new TextComponent(name + suffix));
            }
        }
        search.setSuggestion(q.isEmpty() ? (adding ? "添加方块：搜索名称或 ID…" : "搜索已追踪的方块…") : "");
        previous.active = page > 0;
        next.active = page + 1 < pages();
        masterToggle.setMessage(new TextComponent(PsConfig.blockHighlightsEnabled() ? "透视 开" : "透视 关"));
        action.setMessage(new TextComponent(adding ? "返回列表" : "添加"));
    }

    private static final class RangeSlider extends AbstractSliderButton {
        private static final int MIN = PsConfig.MIN_BLOCK_RADIUS;
        private static final int SPAN = PsConfig.MAX_BLOCK_RADIUS - MIN;

        RangeSlider(int x, int y, int width) {
            super(x, y, width, 20, TextComponent.EMPTY, (PsConfig.blockRadius() - MIN) / (double) SPAN);
            updateMessage();
        }

        private int radius() {
            return MIN + (int) Math.round(value * SPAN);
        }

        @Override
        protected void updateMessage() {
            setMessage(new TextComponent("范围 " + radius() + " 格"));
        }

        @Override
        protected void applyValue() {
            // 拖动时更新显示，松开后再保存并刷新扫描。
        }

        @Override
        public boolean keyPressed(int key, int scan, int mods) {
            if (key != GLFW.GLFW_KEY_LEFT && key != GLFW.GLFW_KEY_RIGHT) return super.keyPressed(key, scan, mods);
            int step = key == GLFW.GLFW_KEY_LEFT ? -1 : 1;
            value = Mth.clamp((radius() + step - MIN) / (double) SPAN, 0, 1);
            updateMessage();
            commit();
            return true;
        }

        void commit() {
            int radius = radius();
            if (radius != PsConfig.blockRadius()) {
                PsConfig.setBlockRadius(radius);
                BlockHighlights.invalidate();
            }
        }
    }

    private int pages() { return Math.max(1, (matches.size() + slots.size() - 1) / slots.size()); }
    private void changePage(int delta) { page += delta; refresh(); }

    @Override
    public boolean mouseClicked(double x, double y, int key) {
        if (key == 1 && !adding) {
            for (int i = 0; i < slots.size(); i++) {
                Button slot = slots.get(i);
                if (!slot.visible || !slot.isMouseOver(x, y)) continue;
                Entry entry = matches.get(page * slots.size() + i);
                if (hasControlDown()) {
                    PsConfig.forgetBlock(entry.id());
                    BlockHighlights.invalidate();
                    refresh();
                } else editColor(entry);
                return true;
            }
        }
        search.setFocus(search.isMouseOver(x, y));
        return super.mouseClicked(x, y, key);
    }

    @Override
    public boolean mouseReleased(double x, double y, int key) {
        if (key == 0 && isDragging() && getFocused() == range) range.commit();
        return super.mouseReleased(x, y, key);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!search.isFocused() && minecraft.options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override public void onClose() {
        if (adding) switchMode();
        else super.onClose();
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void tick() { search.tick(); }
    @Override public boolean mouseScrolled(double x, double y, double delta) {
        if (delta == 0) return false;
        changePage(delta > 0 ? -1 : 1);
        return true;
    }

    @Override
    public void render(PoseStack pose, int mx, int my, float delta) {
        renderBackground(pose);
        int bottom = top + 97 + rows * 21;
        fill(pose, left - 5, top + 20, left + panelWidth + 5, bottom, 0xff3f3f3f);
        fill(pose, left - 3, top + 22, left + panelWidth + 3, bottom - 2, 0xff1e1e1e);
        if (matches.isEmpty()) drawCenteredString(pose, font, adding ? "没有匹配的方块" : "没有匹配项，可点下方「添加」", width / 2, top + 35, 0xaaaaaa);
        super.render(pose, mx, my, delta);
        Entry hovered = null;
        for (int i = 0; i < slots.size(); i++) {
            Button slot = slots.get(i);
            if (!slot.visible) continue;
            Entry entry = matches.get(page * slots.size() + i);
            if (!adding) fill(pose, slot.x + 3, slot.y + 5, slot.x + 6, slot.y + 15, 0xff000000 | PsConfig.blockColor(entry.id()));
            if (slot.isMouseOver(mx, my)) hovered = entry;
        }
        if (hovered != null) renderComponentTooltip(pose, List.of(new TextComponent(hovered.id()),
            new TextComponent(adding ? "点击设置颜色并添加" : "左键开关 · 右键调色 · Ctrl+右键移除")), mx, my);
    }
}
