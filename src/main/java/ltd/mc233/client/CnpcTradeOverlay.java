// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.ArrayList;
import java.util.List;

import com.mojang.datafixers.util.Either;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderTooltipEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import ltd.mc233.PortableStorage;
import ltd.mc233.compat.CnpcCompat;
import ltd.mc233.compat.CnpcTradeCache;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.net.TradeCountsMsg;

/**
 * CustomNPCs 交易界面上的信息补充: 鼠标停在某组交易的商品上时, 在它的<b>物品提示框里</b>
 * 多加一行"这笔交易要的货币, 背包 + 随身仓库共有多少"。
 * <p>
 * 数量来自服务端(仓库只在服务端), 打开界面时问一次、之后每秒刷一次。
 * <p>
 * 早先是画在屏幕左上角的, 但那块地方被 FPS 显示和别的 mod 的 HUD 占着, 根本看不见。
 * 挂进 tooltip 就没有这个问题 —— 鼠标在哪它就在哪, 也不会跟任何东西抢位置。
 */
@Mod.EventBusSubscriber(modid = PortableStorage.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CnpcTradeOverlay {

    private CnpcTradeOverlay() {}

    private static final long REFRESH_MS = 1000;

    /** 打开交易界面就问一次, 好让第一帧的判断就是对的。 */
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Object role = roleOf(event.getScreen());
        if (role == null) {
            CnpcTradeCache.clear(); // 离开交易界面, 缓存作废
            return;
        }
        requestCounts(role, true);
    }

    /** 界面开着时每秒刷一次, 仓库数量变了也能跟上。 */
    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        Object role = roleOf(event.getScreen());
        if (role == null) return;
        try {
            requestCounts(role, false);
        } catch (Throwable t) {
            reportOnce(t);
        }
    }

    /** 往商品格的提示框里追加"货币共有多少"。 */
    @SubscribeEvent
    public static void onTooltip(RenderTooltipEvent.GatherComponents event) {
        try {
            appendCurrencyLines(event);
        } catch (Throwable t) {
            reportOnce(t);
        }
    }

    private static void appendCurrencyLines(RenderTooltipEvent.GatherComponents event) {
        Minecraft mc = Minecraft.getInstance();
        Object role = roleOf(mc.screen);
        if (role == null) return;
        if (!(mc.screen instanceof AbstractContainerScreen<?> screen)) return;

        Slot hovered = screen.getSlotUnderMouse();
        // 认准这个提示框确实是鼠标底下那一格的(JEI 之类也会发这个事件)
        if (hovered == null || hovered.getItem() != event.getItemStack()) return;

        Container sold = CnpcCompat.soldInventory(role);
        Container currency = CnpcCompat.currencyInventory(role);
        if (sold == null || currency == null) return;
        int trade = tradeIndexOf(sold, hovered);
        if (trade < 0) return; // 不是商品格(玩家背包 / 货币格)

        boolean ignoreDamage = CnpcCompat.ignoreDamage(role);
        boolean ignoreNBT = CnpcCompat.ignoreNBT(role);

        List<Component> lines = new ArrayList<>();
        // 第 n 组交易的两种货币分别在 n 和 n+18
        addCurrencyLine(lines, currency, trade, ignoreDamage, ignoreNBT);
        addCurrencyLine(lines, currency, trade + CnpcCompat.TRADE_SLOTS, ignoreDamage, ignoreNBT);
        if (lines.isEmpty()) return;

        event.getTooltipElements().add(Either.left(Component.empty()));
        event.getTooltipElements()
            .add(Either.left(Component.literal("背包 + 随身仓库").withStyle(ChatFormatting.DARK_GRAY)));
        for (Component line : lines) event.getTooltipElements().add(Either.left(line));
    }

    private static void addCurrencyLine(List<Component> out, Container currency, int index, boolean ignoreDamage,
        boolean ignoreNBT) {
        if (index < 0 || index >= currency.getContainerSize()) return;
        ItemStack c = currency.getItem(index);
        if (c.isEmpty()) return;

        String name = c.getHoverName().getString();
        for (Component existing : out) { // 两个货币格是同种就只显示一行
            if (existing.getString().startsWith(name + ": ")) return;
        }

        long have = CnpcTradeCache.available(c, ignoreDamage, ignoreNBT);
        int need = c.getCount();
        ChatFormatting color = have >= need ? ChatFormatting.GREEN : ChatFormatting.RED;
        out.add(Component.literal(name + ": " + have + " / " + need).withStyle(color));
    }

    /** 当前界面是 CNPC 的商人界面就返回它的 RoleTrader, 否则 null。 */
    private static Object roleOf(Screen screen) {
        if (!CnpcCompat.loaded()) return null;
        if (!(screen instanceof AbstractContainerScreen<?> cs)) return null;
        return CnpcCompat.traderRole(cs.getMenu());
    }

    /**
     * 鼠标底下这一格是第几组交易; 不是商品格就返回 -1。
     * <p>
     * 不能用 {@code hovered.container == role.inventorySold} 这种恒等判断 —— CNPC 的容器实际挂的是
     * 另一个对象(InventoryNpcTrader), 恒等永远为假。改成: 先信任槽位下标, 对不上再按物品扫一遍。
     */
    private static int tradeIndexOf(Container sold, Slot hovered) {
        ItemStack shown = hovered.getItem();
        if (shown.isEmpty()) return -1;

        int idx = hovered.getSlotIndex();
        if (idx >= 0 && idx < sold.getContainerSize() && ItemStack.isSameItemSameTags(sold.getItem(idx), shown)) {
            return idx;
        }
        for (int i = 0; i < sold.getContainerSize(); i++) {
            if (ItemStack.isSameItemSameTags(sold.getItem(i), shown)) return i;
        }
        return -1;
    }

    /** 把这家商人用到的全部货币去重后发给服务端, 换回"背包+仓库各有多少"。 */
    private static void requestCounts(Object role, boolean force) {
        long now = System.currentTimeMillis();
        if (force) CnpcTradeCache.markRequested(now);
        else if (!CnpcTradeCache.shouldRequest(now, REFRESH_MS)) return;

        Container currency = CnpcCompat.currencyInventory(role);
        if (currency == null) return;
        boolean ignoreDamage = CnpcCompat.ignoreDamage(role);
        boolean ignoreNBT = CnpcCompat.ignoreNBT(role);

        List<ItemStack> uniq = new ArrayList<>();
        for (int i = 0; i < currency.getContainerSize(); i++) {
            ItemStack st = currency.getItem(i);
            if (st.isEmpty()) continue;
            boolean dup = false;
            for (ItemStack seen : uniq) {
                if (CnpcCompat.sameItem(st, seen, ignoreDamage, ignoreNBT)) {
                    dup = true;
                    break;
                }
            }
            if (!dup) uniq.add(st.copy());
        }
        if (uniq.isEmpty()) return;
        PsNetwork.toServer(new TradeCountsMsg.Request(uniq, ignoreDamage, ignoreNBT));
    }

    private static boolean loggedError = false;

    private static void reportOnce(Throwable t) {
        if (loggedError) return;
        loggedError = true;
        PortableStorage.LOG.error("CustomNPCs 交易界面覆盖异常(已忽略, 不再重复)", t);
    }
}
