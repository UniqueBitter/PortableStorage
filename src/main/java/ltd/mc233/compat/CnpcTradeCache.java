// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.compat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.item.ItemStack;

/**
 * 客户端侧的"这件货币背包+仓库共有多少"缓存。
 * <p>
 * 为什么需要它: 仓库数据只存在服务端, 而 CNPC 的交易界面在<b>客户端</b>调 compareItems 来决定
 * 那行字是显示"足够"还是红色的"缺少物品"。客户端查不到仓库, 就会明明能买却显示缺货。
 * 所以打开交易界面时向服务端要一次全部货币的合计数, 存在这里, 客户端的判定和显示都读它。
 * <p>
 * 这个类刻意不碰任何客户端专属类, 这样 mixin 在服务端加载时也不会牵连出 Minecraft 客户端类。
 */
public final class CnpcTradeCache {

    private CnpcTradeCache() {}

    private static final List<ItemStack> KEYS = new ArrayList<>();
    private static long[] totals = new long[0];
    private static long lastRequestMs;

    public static synchronized void accept(List<ItemStack> keys, long[] counts) {
        KEYS.clear();
        KEYS.addAll(keys);
        totals = counts;
    }

    public static synchronized void clear() {
        KEYS.clear();
        totals = new long[0];
        lastRequestMs = 0;
    }

    /** 背包+仓库合计; 缓存里没有这件货币就返回 0(等于"不插手 CNPC 的原判定")。 */
    public static synchronized long available(ItemStack required, boolean ignoreDamage, boolean ignoreNBT) {
        for (int i = 0; i < KEYS.size() && i < totals.length; i++) {
            if (CnpcCompat.sameItem(required, KEYS.get(i), ignoreDamage, ignoreNBT)) return totals[i];
        }
        return 0;
    }

    /** 请求节流: 距上次请求不足 intervalMs 就返回 false; 返回 true 时顺便记下这一次。 */
    public static synchronized boolean shouldRequest(long nowMs, long intervalMs) {
        if (nowMs - lastRequestMs < intervalMs) return false;
        lastRequestMs = nowMs;
        return true;
    }

    /** 显式记一次请求(强制刷新走这条路, 免得下一帧又发一遍)。 */
    public static synchronized void markRequested(long nowMs) {
        lastRequestMs = nowMs;
    }
}
