// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class BlockColorScreen extends Screen {
    private final BlockHighlightScreen parent;
    private final String id;
    private final boolean existing;
    private int rgb;

    BlockColorScreen(BlockHighlightScreen parent, String id, String name) {
        super(Component.literal(name));
        this.parent = parent;
        this.id = id;
        existing = HighlightSettings.tracksBlock(id);
        rgb = HighlightSettings.blockColor(id);
    }

    private static Button makeButton(int x, int y, int width, int height, Component label, Button.OnPress action) {
        return Button.builder(label, action).bounds(x, y, width, height).build();
    }

    @Override
    protected void init() {
        int x = width / 2 - 94;
        int y = height / 2 - 52;
        addRenderableWidget(new ChannelSlider(x, y, "红", 16));
        addRenderableWidget(new ChannelSlider(x, y + 24, "绿", 8));
        addRenderableWidget(new ChannelSlider(x, y + 48, "蓝", 0));
        addRenderableWidget(makeButton(x, y + 80, 88, 20, Component.literal(existing ? "保存" : "添加"), b -> {
            HighlightSettings.saveBlockColor(id, rgb);
            BlockHighlights.invalidate();
            parent.colorSaved();
        }));
        if (existing) addRenderableWidget(makeButton(x + 94, y + 80, 88, 20, Component.literal("删除"), b -> {
            HighlightSettings.forgetBlock(id);
            BlockHighlights.invalidate();
            onClose();
        }));
        addRenderableWidget(makeButton(x, y + 104, 88, 20, Component.literal("恢复默认"), b -> {
            rgb = HighlightSettings.DEFAULT_BLOCK_COLOR;
            init(minecraft, width, height);
        }));
        addRenderableWidget(makeButton(x + 94, y + 104, 88, 20, Component.literal("取消"), b -> onClose()));
    }

    private final class ChannelSlider extends AbstractSliderButton {
        private final String label;
        private final int shift;
        ChannelSlider(int x, int y, String label, int shift) {
            super(x, y, 148, 20, Component.empty(), ((rgb >> shift) & 255) / 255.0);
            this.label = label;
            this.shift = shift;
            updateMessage();
        }
        @Override protected void updateMessage() {
            setMessage(Component.literal(label + "  " + Math.round(value * 255)));
        }
        @Override protected void applyValue() {
            rgb = (rgb & ~(255 << shift)) | ((int) Math.round(value * 255) << shift);
        }
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void render(GuiGraphics pose, int x, int y, float delta) {
        renderBackground(pose, x, y, delta);
        int left = width / 2 - 94;
        int top = height / 2 - 52;
        pose.fill(left - 6, top - 24, left + 188, top + 130, 0xff3f3f3f);
        pose.fill(left - 4, top - 22, left + 186, top + 128, 0xff1e1e1e);
        pose.drawString(font, title, left, top - 15, 0xffffff);
        pose.fill(left + 154, top, left + 182, top + 68, 0xff000000 | rgb);
        super.render(pose, x, y, delta);
    }
}
