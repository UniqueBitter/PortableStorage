package ltd.mc233.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

import ltd.mc233.data.PlayerStorage;
import ltd.mc233.net.GodStateMsg;

/**
 * 屏幕左下角那条 /god 状态提示: 哪几项开着, 一项一行。
 * <p>
 * 只画开着的项 —— 全关时整个不画。这几项都是"开了容易忘"的作弊开关(尤其免伤和范围击杀),
 * 一直摆在眼前才不会带着它们去打本还以为自己很强。
 */
public final class GodHud {

    private GodHud() {}

    /** 和服务端 {@code PsCommands.GodMode} 的声明顺序一致, 位序就是 PlayerStorage.GOD_* 那几个常量。 */
    private static final String[] LABELS = new String[6];
    static {
        LABELS[PlayerStorage.GOD_DAMAGE] = "免伤";
        LABELS[PlayerStorage.GOD_KILL] = "攻击必杀";
        LABELS[PlayerStorage.GOD_LUCK] = "幸运拉满";
        LABELS[PlayerStorage.GOD_AURA] = "范围击杀";
        LABELS[PlayerStorage.GOD_FOOD] = "常驻饱食";
        LABELS[PlayerStorage.GOD_CLEAN] = "自动清负面";
    }

    private static final int GOLD = 0xFFFFD24D;
    private static final int MARGIN = 4;
    private static final int LINE = 10;

    /** 服务端推来的最新状态; null = 还没收到过(或者全关)。 */
    private static volatile GodStateMsg state;

    public static void accept(GodStateMsg msg) {
        state = msg.mask() == 0 ? null : msg;
    }

    /** 退出世界时清掉, 免得下次进另一个存档还挂着上一局的提示。 */
    public static void clear() {
        state = null;
    }

    public static void render(GuiGraphics g) {
        GodStateMsg s = state;
        if (s == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        // 聊天框打开时让位 —— 提示画在左下角, 正好压着聊天区
        if (mc.screen instanceof ChatScreen) return;

        int n = 0;
        for (int mode = 0; mode < LABELS.length; mode++) {
            if (s.on(mode)) n++;
        }
        if (n == 0) return;

        // 从底边往上码, 这样开着的项越多越往上长, 最后一行始终贴着左下角
        int y = g.guiHeight() - MARGIN - n * LINE;
        for (int mode = 0; mode < LABELS.length; mode++) {
            if (!s.on(mode)) continue;
            String text = LABELS[mode];
            // 范围击杀单看"开着"没用, 半径才是它实际的威力
            if (mode == PlayerStorage.GOD_AURA) text = text + " " + s.auraRadius() + " 格";
            g.drawString(mc.font, text, MARGIN, y, GOLD, true);
            y += LINE;
        }
    }
}
