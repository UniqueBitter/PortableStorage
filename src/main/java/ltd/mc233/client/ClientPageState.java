// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import net.minecraft.network.chat.TextComponent;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;

import ltd.mc233.net.PageResultMsg;

/**
 * 客户端侧的收件箱: 网络线程把服务端发来的分页结果丢进来, 界面下一帧自己取走。
 * <p>
 * 只用一个 volatile 字段而不是队列 —— 快速滚动时中间那些页本来就该被丢掉, 只画最新的一页。
 */
public final class ClientPageState {

    private ClientPageState() {}

    private static volatile PageResultMsg pending;

    public static void accept(PageResultMsg msg) {
        pending = msg;
    }

    /** 取走待处理的一页(取完就清空); 没有新数据则返回 null。 */
    public static PageResultMsg poll() {
        PageResultMsg m = pending;
        pending = null;
        return m;
    }

    /** 丢弃攒下的刷新(拖动批量取出时用, 免得画面一边取一边重排)。 */
    public static void discard() {
        pending = null;
    }

    public static void onMagnetMode(int mode) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String text = switch (mode) {
            case 1 -> "磁铁: 开 (优先进背包)";
            case 2 -> "磁铁: 开 (直接进仓库)";
            default -> "磁铁: 关";
        };
        mc.player.displayClientMessage(
            new TextComponent(text).withStyle(mode == 0 ? ChatFormatting.GRAY : ChatFormatting.GREEN),
            true);
    }
}
