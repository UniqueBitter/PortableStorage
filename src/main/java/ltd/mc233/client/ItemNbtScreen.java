// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.lwjgl.glfw.GLFW;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CollectionTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.util.Mth;

import ltd.mc233.net.ItemNbtGuiPackets;

final class ItemNbtScreen extends Screen {
    private static final int ROW_H = 15;
    private static final int INDENT = 11;
    private static final int FG = 0xffe5e7eb;
    private static final int MUTED = 0xffa2acb9;
    private static final List<Entry> ROOT = List.of();

    private record Entry(String key, int index) {
        String label() {
            return key != null ? key : "[" + index + "]";
        }

        Tag get(Tag parent) {
            return key != null ? ((CompoundTag) parent).get(key) : ((CollectionTag<?>) parent).get(index);
        }

        boolean replace(Tag parent, Tag value) {
            if (key == null) return ((CollectionTag<?>) parent).setTag(index, value);
            ((CompoundTag) parent).put(key, value);
            return true;
        }

        void remove(Tag parent) {
            if (key == null) ((CollectionTag<?>) parent).remove(index);
            else ((CompoundTag) parent).remove(key);
        }
    }

    private record Row(List<Entry> path, Tag tag, String label) {}
    private record CopiedNode(String key, Tag tag) {}
    private static CopiedNode clipboard;

    private final UUID token;
    private final Component item;
    private final Set<List<Entry>> expanded = new HashSet<>();
    private final List<Row> rows = new ArrayList<>();
    private CompoundTag root;
    private List<Entry> selection = ROOT;
    private List<Entry> addParent;
    private int offset;
    private boolean sending;
    private String shownName = "";
    private String shownValue = "";
    private String status = "";
    private boolean error;

    private int left;
    private int top;
    private int panelW;
    private int panelH;
    private int treeW;
    private int treeTop;
    private int visibleRows;
    private int editX;
    private int editW;
    private EditBox name;
    private EditBox value;
    private Button add;
    private Button copy;
    private Button paste;
    private Button delete;
    private Button apply;
    private Button revert;
    private Button save;

    ItemNbtScreen(UUID token, Component item, CompoundTag root) {
        super(new TextComponent("物品 NBT 编辑器"));
        this.token = token;
        this.item = item;
        this.root = root;
        this.expanded.add(ROOT);
    }

    @Override
    protected void init() {
        String draftValue = value == null ? null : value.getValue();
        String draftName = name == null ? null : name.getValue();
        panelW = Math.min(486, width - 12);
        panelH = Math.min(300, height - 12);
        left = (width - panelW) / 2;
        top = (height - panelH) / 2;
        treeW = (panelW - 26) * 55 / 100;
        editX = left + treeW + 17;
        editW = left + panelW - editX - 8;
        treeTop = top + 51;
        visibleRows = Math.max(1, (panelH - 101) / ROW_H);

        int x = left + 8;
        int gap = 3;
        int toolW = (treeW - gap * 3) / 4;
        add = button("新增", x, top + 25, toolW, this::beginAdd);
        copy = button("复制", x + toolW + gap, top + 25, toolW, this::copyNode);
        paste = button("粘贴", x + (toolW + gap) * 2, top + 25, toolW, this::pasteNode);
        delete = button("删除", x + (toolW + gap) * 3, top + 25, toolW, this::deleteNode);

        name = addButton(new EditBox(font, editX, treeTop + 18, editW, 18, new TextComponent("标签名")));
        name.setMaxLength(ItemNbtGuiPackets.MAX_TEXT);

        value = addButton(new EditBox(font, editX, treeTop + 43, editW, 18,
            new TextComponent("标签值（SNBT）")));
        value.setMaxLength(ItemNbtGuiPackets.MAX_TEXT);

        int actionsY = top + panelH - 64;
        int half = (editW - 4) / 2;
        apply = button("应用输入", editX, actionsY, half, this::applyDraft);
        revert = button("撤回输入", editX + half + 4, actionsY, editW - half - 4, this::revertDraft);
        save = button("保存到物品", left + panelW - 129, top + panelH - 26, 73, this::save);
        button("关闭", left + panelW - 52, top + panelH - 26, 44, this::onClose);

        refresh();
        if (draftValue != null) value.setValue(draftValue);
        if (draftName != null) name.setValue(draftName);
    }

    private Button button(String label, int x, int y, int width, Runnable action) {
        return addButton(new Button(x, y, width, 18, new TextComponent(label), button -> action.run()));
    }

    private Tag at(List<Entry> path) {
        Tag found = root;
        for (Entry entry : path) found = entry.get(found);
        return found;
    }

    private static List<Entry> parent(List<Entry> path) {
        return path.subList(0, path.size() - 1);
    }

    private static Entry last(List<Entry> path) {
        return path.get(path.size() - 1);
    }

    private static List<Entry> child(List<Entry> path, Entry entry) {
        var result = new ArrayList<>(path);
        result.add(entry);
        return List.copyOf(result);
    }

    private static boolean isContainer(Tag tag) {
        return tag instanceof CompoundTag || tag instanceof CollectionTag<?>;
    }

    private void appendRows(List<Entry> path, Tag tag, String label) {
        rows.add(new Row(path, tag, label));
        if (!expanded.contains(path)) return;

        if (tag instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys().stream().sorted().toList()) {
                appendRows(child(path, new Entry(key, -1)), compound.get(key), key);
            }
        } else if (tag instanceof CollectionTag<?> list) {
            for (int i = 0; i < list.size(); i++) {
                Entry entry = new Entry(null, i);
                appendRows(child(path, entry), list.get(i), entry.label());
            }
        }
    }

    private void refresh() {
        rows.clear();
        appendRows(ROOT, root, "root");
        revealSelection();

        Entry entry = selection.isEmpty() ? null : last(selection);
        boolean nameEditable = addParent != null ? at(addParent) instanceof CompoundTag
            : entry != null && entry.key() != null;
        name.setVisible(nameEditable);
        name.setValue(addParent == null && nameEditable ? entry.key() : "");
        shownName = name.getValue();
        value.setValue(addParent == null ? at(selection).toString() : "");
        shownValue = value.getValue();
        updateControls();
    }

    private int selectedRow() {
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).path().equals(selection)) return i;
        }
        return 0;
    }

    private void revealSelection() {
        int index = selectedRow();
        if (index < offset) offset = index;
        if (index >= offset + visibleRows) offset = index - visibleRows + 1;
        offset = Mth.clamp(offset, 0, Math.max(0, rows.size() - visibleRows));
    }

    private void updateControls() {
        boolean available = !sending && addParent == null;
        add.active = available;
        copy.active = available;
        paste.active = available && clipboard != null;
        delete.active = available && !selection.isEmpty();
        apply.active = !sending && (addParent != null || editedInput());
        revert.active = apply.active;
        save.active = !sending;
        value.active = !sending;
        name.active = !sending;
    }

    private boolean editedInput() {
        return !value.getValue().equals(shownValue) || !name.getValue().equals(shownName);
    }

    private boolean canNavigate() {
        if (sending) return false;
        if (addParent == null && !editedInput()) return true;
        return report("先应用或撤回当前输入。", true);
    }

    private void select(List<Entry> path) {
        selection = path;
        name.setFocus(false);
        value.setFocus(false);
        setFocused(null);
        refresh();
    }

    private void toggle(Row row) {
        if (!isContainer(row.tag())) return;
        if (!expanded.remove(row.path())) expanded.add(row.path());
        select(row.path());
    }

    private List<Entry> destination() {
        return isContainer(at(selection)) ? selection : parent(selection);
    }

    private void beginAdd() {
        if (!canNavigate()) return;
        addParent = destination();
        refresh();
        name.setFocus(name.isVisible());
        value.setFocus(!name.isVisible());
        setFocused(name.isVisible() ? name : value);
    }

    private void revertDraft() {
        addParent = null;
        refresh();
        report("已撤回当前输入。", false);
    }

    private boolean applyDraft() {
        if (addParent == null && !editedInput()) return true;
        String text = value.getValue();
        if (!ItemNbtGuiPackets.canParse(text)) return report("NBT 太长或嵌套太深。", true);
        Tag parsed;
        try {
            StringReader reader = new StringReader(text);
            parsed = new TagParser(reader).readValue();
            reader.skipWhitespace();
            if (reader.canRead()) return report("输入里包含多余字符。", true);
        } catch (CommandSyntaxException e) {
            return report(e.getRawMessage().getString(), true);
        }

        if (addParent != null) {
            List<Entry> added = insert(addParent, name.getValue(), parsed);
            if (added == null) return false;
            addParent = null;
            select(added);
        } else if (selection.isEmpty()) {
            if (!(parsed instanceof CompoundTag compound)) return report("根标签必须是复合标签。", true);
            if (!fitsPacket(compound)) return false;
            root = compound;
            expanded.clear();
            expanded.add(ROOT);
            refresh();
        } else {
            List<Entry> ownerPath = parent(selection);
            Tag owner = at(ownerPath);
            Entry old = last(selection);
            Tag previous = old.get(owner);
            String key = name.getValue();
            if (old.key() != null && !old.key().equals(key)) {
                CompoundTag compound = (CompoundTag) owner;
                if (key.isEmpty()) return report("请输入标签名。", true);
                if (compound.contains(key)) return report("同一层已有这个标签名。", true);
                compound.remove(old.key());
                compound.put(key, parsed);
                if (!fitsPacket(root)) {
                    compound.remove(key);
                    compound.put(old.key(), previous);
                    return false;
                }
                forgetExpansion(selection);
                select(child(ownerPath, new Entry(key, -1)));
            } else {
                if (!old.replace(owner, parsed)) return report("值的类型与列表或数组不匹配。", true);
                if (!fitsPacket(root)) {
                    old.replace(owner, previous);
                    return false;
                }
                forgetExpansion(selection);
                refresh();
            }
        }
        return report("已更新草稿。", false);
    }

    private List<Entry> insert(List<Entry> ownerPath, String key, Tag tag) {
        Tag owner = at(ownerPath);
        Entry entry;
        if (owner instanceof CompoundTag compound) {
            if (key.isEmpty() || compound.contains(key)) {
                report(key.isEmpty() ? "请输入新标签名。" : "同一层已有这个标签名。", true);
                return null;
            }
            compound.put(key, tag);
            entry = new Entry(key, -1);
        } else {
            CollectionTag<?> list = (CollectionTag<?>) owner;
            int index = list.size();
            if (!list.addTag(index, tag)) {
                report("值的类型与列表或数组不匹配。", true);
                return null;
            }
            entry = new Entry(null, index);
        }
        if (!fitsPacket(root)) {
            entry.remove(owner);
            return null;
        }
        expanded.add(ownerPath);
        return child(ownerPath, entry);
    }

    private void forgetExpansion(List<Entry> path) {
        expanded.removeIf(candidate -> candidate.size() >= path.size()
            && candidate.subList(0, path.size()).equals(path));
    }

    private void copyNode() {
        if (!canNavigate()) return;
        clipboard = new CopiedNode(selection.isEmpty() ? null : last(selection).key(), at(selection).copy());
        report("已复制标签。", false);
    }

    private void cutNode() {
        if (selection.isEmpty() || !canNavigate()) return;
        copyNode();
        deleteNode();
    }

    private void pasteNode() {
        if (clipboard == null || !canNavigate()) return;
        List<Entry> ownerPath = destination();
        String suggested = clipboard.key() == null ? "tag" : clipboard.key();
        String key = suggested;
        if (at(ownerPath) instanceof CompoundTag compound) {
            for (int i = 2; compound.contains(key); i++) key = suggested + "_" + i;
        }
        List<Entry> added = insert(ownerPath, key, clipboard.tag().copy());
        if (added != null) {
            select(added);
            report("已粘贴标签。", false);
        }
    }

    private void deleteNode() {
        if (selection.isEmpty() || !canNavigate()) return;
        List<Entry> ownerPath = parent(selection);
        Entry entry = last(selection);
        Tag owner = at(ownerPath);
        entry.remove(owner);
        if (owner instanceof CollectionTag<?>) {
            // 列表删除后索引会移动，重置该列表下旧的展开路径。
            forgetExpansion(ownerPath);
            expanded.add(ownerPath);
        } else {
            forgetExpansion(selection);
        }
        select(ownerPath);
        report("已从草稿删除。", false);
    }

    private boolean fitsPacket(CompoundTag tag) {
        return ItemNbtGuiPackets.canParse(tag.toString()) || report("NBT 太长或嵌套太深。", true);
    }

    private void save() {
        if (sending || !applyDraft()) return;
        String snbt = root.toString();
        if (!ItemNbtGuiPackets.canParse(snbt)) {
            report("NBT 太长或嵌套太深。", true);
        } else if (ItemNbtGuiClient.save(token, snbt)) {
            sending = true;
            report("正在保存…", false);
            updateControls();
        } else {
            report("无法连接到服务端的 NBT 编辑器。", true);
        }
    }

    void onResult(UUID responseToken, boolean success, String message) {
        if (!token.equals(responseToken)) return;
        sending = false;
        if (success) onClose();
        else {
            report(message, true);
            updateControls();
        }
    }

    private boolean report(String text, boolean error) {
        status = text;
        this.error = error;
        return !error;
    }

    private boolean overTree(double x, double y) {
        return x >= left + 8 && x < left + 8 + treeW
            && y >= treeTop && y < treeTop + ROW_H * visibleRows;
    }

    private static int indent(Row row, int treeWidth) {
        return Math.min(row.path().size() * INDENT, treeWidth / 3);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && overTree(x, y)) {
            int i = offset + (int) (y - treeTop) / ROW_H;
            if (i < rows.size() && canNavigate()) {
                Row row = rows.get(i);
                int arrowX = left + 12 + indent(row, treeW);
                if (x >= arrowX && x < arrowX + 11 && isContainer(row.tag())) toggle(row);
                else select(row.path());
            }
            return true;
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dy) {
        if (overTree(x, y) && dy != 0) {
            offset = Mth.clamp(offset + (dy < 0 ? 3 : -3), 0, Math.max(0, rows.size() - visibleRows));
            return true;
        }
        return super.mouseScrolled(x, y, dy);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (hasControlDown() && key == GLFW.GLFW_KEY_S) {
            save();
            return true;
        }
        if (getFocused() == value || getFocused() == name || sending || addParent != null) {
            return super.keyPressed(key, scanCode, modifiers);
        }
        if (hasControlDown()) {
            switch (key) {
                case GLFW.GLFW_KEY_C -> copyNode();
                case GLFW.GLFW_KEY_V -> pasteNode();
                case GLFW.GLFW_KEY_X -> cutNode();
                case GLFW.GLFW_KEY_D -> deleteNode();
                default -> { return super.keyPressed(key, scanCode, modifiers); }
            }
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_DELETE -> deleteNode();
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_DOWN -> {
                if (canNavigate()) {
                    int next = Mth.clamp(selectedRow() + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 0, rows.size() - 1);
                    select(rows.get(next).path());
                }
            }
            case GLFW.GLFW_KEY_LEFT -> {
                if (canNavigate()) {
                    if (expanded.contains(selection)) toggle(rows.get(selectedRow()));
                    else if (!selection.isEmpty()) select(parent(selection));
                }
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                if (canNavigate() && !expanded.contains(selection)) toggle(rows.get(selectedRow()));
            }
            default -> { return super.keyPressed(key, scanCode, modifiers); }
        }
        return true;
    }

    @Override
    public void render(PoseStack g, int mouseX, int mouseY, float tickDelta) {
        renderBackground(g);
        fill(g, left, top, left + panelW, top + panelH, 0xff20252c);
        fill(g, left + 8, treeTop, left + 8 + treeW, treeTop + ROW_H * visibleRows, 0xff141920);
        drawString(g, font, title, left + 8, top + 9, FG);
        drawString(g, font, font.plainSubstrByWidth(item.getString(), panelW - 110), left + 102, top + 9, MUTED);

        for (int i = 0; i < visibleRows && i + offset < rows.size(); i++) {
            Row row = rows.get(i + offset);
            int y = treeTop + i * ROW_H;
            int x = left + 12 + indent(row, treeW);
            if (row.path().equals(selection)) {
                fill(g, left + 8, y, left + 8 + treeW, y + ROW_H, 0xff2c5274);
                fill(g, left + 8, y, left + 10, y + ROW_H, 0xff7db9f0);
            }
            if (isContainer(row.tag())) {
                drawString(g, font, expanded.contains(row.path()) ? "−" : "+", x, y + 4, 0xff99caff);
            } else {
                fill(g, x + 2, y + 6, x + 5, y + 9, 0xffa2acb9);
            }
            String label = row.label();
            String preview = preview(row.tag());
            if (!preview.isEmpty()) label += "  " + preview;
            drawString(g, font, font.plainSubstrByWidth(label, left + treeW - x - 8), x + 11, y + 4, FG);
        }

        if (rows.size() > visibleRows) {
            String shown = (offset + 1) + "–" + Math.min(offset + visibleRows, rows.size()) + " / " + rows.size();
            drawString(g, font, shown, left + 8, top + panelH - 32, MUTED);
        }
        String type = addParent != null ? "新增标签" : at(selection).getType().getPrettyName();
        drawString(g, font, font.plainSubstrByWidth(type, editW), editX, treeTop, 0xff99caff);
        drawString(g, font, font.plainSubstrByWidth(status, panelW - 16), left + 8, top + panelH - 45,
            error ? 0xffff9898 : 0xff9bd7b5);
        updateControls();
        super.render(g, mouseX, mouseY, tickDelta);
    }

    private static String preview(Tag tag) {
        if (tag instanceof CompoundTag compound) return "{" + compound.size() + "}";
        if (tag instanceof CollectionTag<?> list) return "[" + list.size() + "]";
        return tag.toString().replace('\n', ' ');
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
