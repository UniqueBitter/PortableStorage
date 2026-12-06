// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import com.mojang.blaze3d.vertex.PoseStack;
import ltd.mc233.PsConfig;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.TextComponent;

final class BlockColorScreen extends Screen {
    private final BlockHighlightScreen parent;
    private final String id;
    private final boolean existing;
    private int rgb;

    BlockColorScreen(BlockHighlightScreen parent, String id, String name) {
        super(new TextComponent(name));
        this.parent = parent;
        this.id = id;
        existing = PsConfig.tracksBlock(id);
        rgb = PsConfig.blockColor(id);
    }

    @Override
    protected void init() {
        int x = width / 2 - 94;
        int y = height / 2 - 52;
        addButton(new ChannelSlider(x, y, "红", 16));
        addButton(new ChannelSlider(x, y + 24, "绿", 8));
        addButton(new ChannelSlider(x, y + 48, "蓝", 0));
        addButton(new Button(x, y + 80, 88, 20, new TextComponent(existing ? "保存" : "添加"), b -> {
            PsConfig.saveBlockColor(id, rgb);
            BlockHighlights.invalidate();
            parent.colorSaved();
        }));
        if (existing) addButton(new Button(x + 94, y + 80, 88, 20, new TextComponent("删除"), b -> {
            PsConfig.forgetBlock(id);
            BlockHighlights.invalidate();
            onClose();
        }));
        addButton(new Button(x, y + 104, 88, 20, new TextComponent("恢复默认"), b -> {
            rgb = PsConfig.DEFAULT_BLOCK_COLOR;
            init(minecraft, width, height);
        }));
        addButton(new Button(x + 94, y + 104, 88, 20, new TextComponent("取消"), b -> onClose()));
    }

    private final class ChannelSlider extends AbstractSliderButton {
        private final String label;
        private final int shift;
        ChannelSlider(int x, int y, String label, int shift) {
            super(x, y, 148, 20, TextComponent.EMPTY, ((rgb >> shift) & 255) / 255.0);
            this.label = label;
            this.shift = shift;
            updateMessage();
        }
        @Override protected void updateMessage() {
            setMessage(new TextComponent(label + "  " + Math.round(value * 255)));
        }
        @Override protected void applyValue() {
            rgb = (rgb & ~(255 << shift)) | ((int) Math.round(value * 255) << shift);
        }
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void render(PoseStack pose, int x, int y, float delta) {
        renderBackground(pose);
        int left = width / 2 - 94;
        int top = height / 2 - 52;
        fill(pose, left - 6, top - 24, left + 188, top + 130, 0xff3f3f3f);
        fill(pose, left - 4, top - 22, left + 186, top + 128, 0xff1e1e1e);
        drawString(pose, font, title, left, top - 15, 0xffffff);
        fill(pose, left + 154, top, left + 182, top + 68, 0xff000000 | rgb);
        super.render(pose, x, y, delta);
    }
}
