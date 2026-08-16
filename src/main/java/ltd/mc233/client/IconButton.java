package ltd.mc233.client;

import java.util.function.Supplier;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.resources.ResourceLocation;

import ltd.mc233.PortableStorage;

/**
 * 自绘的"凸起"木质小按钮 + 居中图标(取自 icons.png 的第 icon 个 16px 格, 缩放进按钮里)。
 * <p>
 * icons.png 里的图标 RGB 已统一刷成白色、只靠 alpha 表示形状, 所以这里用
 * {@link GuiGraphics#setColor} 乘一个颜色就能把图标染成任意色(白/绿/…)。
 */
public class IconButton extends AbstractButton {

    private static final ResourceLocation ICONS = new ResourceLocation(
        PortableStorage.MODID,
        "textures/gui/icons.png");

    // 木质配色(与箱子背景贴图呼应)
    static final int WOOD_LIGHT = 0xFFCBA76A; // 高光/上左
    static final int WOOD_FILL = 0xFF9A6A38; // 常态填充
    static final int WOOD_HOVER = 0xFFB07E44; // 悬停填充
    static final int WOOD_DARK = 0xFF4E3216; // 阴影/下右
    static final int WOOD_GOLD = 0xFFE8C36A; // 激活/高亮
    static final int WOOD_TRACK = 0xFF6B4A28; // 滚动条槽内

    public int icon;
    /** 图标着色(ARGB), 默认白; 切换模式时可上色(如"仅补充已有"= 绿)。 */
    public int tint = 0xFFFFFFFF;
    /** 悬停提示(惰性求值, 每次读实时状态; 支持 \n 多行)。 */
    public Supplier<String> tip;

    private final Runnable onPress;

    public IconButton(int x, int y, int size, int icon, Runnable onPress) {
        super(x, y, size, size, CommonComponents.EMPTY);
        this.icon = icon;
        this.onPress = onPress;
    }

    @Override
    public void onPress() {
        onPress.run();
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();

        g.fill(x, y, x + w, y + h, isHovered ? WOOD_HOVER : WOOD_FILL);
        g.fill(x, y, x + w, y + 1, WOOD_LIGHT); // 顶
        g.fill(x, y, x + 1, y + h, WOOD_LIGHT); // 左
        g.fill(x, y + h - 1, x + w, y + h, WOOD_DARK); // 底
        g.fill(x + w - 1, y, x + w, y + h, WOOD_DARK); // 右

        int size = Math.max(4, w - 2); // 图标缩到按钮内, 留 1px 边
        int dx = x + (w - size) / 2;
        int dy = y + (h - size) / 2;
        g.setColor(
            ((tint >> 16) & 0xFF) / 255F,
            ((tint >> 8) & 0xFF) / 255F,
            (tint & 0xFF) / 255F,
            ((tint >>> 24) & 0xFF) / 255F);
        g.blit(ICONS, dx, dy, size, size, icon * 16, 0, 16, 16, 256, 256);
        g.setColor(1F, 1F, 1F, 1F); // 还原, 免得污染后面的渲染
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        defaultButtonNarrationText(output);
    }

    public boolean isOver(double mx, double my) {
        return visible && mx >= getX() && my >= getY() && mx < getX() + getWidth() && my < getY() + getHeight();
    }
}
