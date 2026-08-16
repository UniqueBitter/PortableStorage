package ltd.mc233.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import ltd.mc233.PortableStorage;
import ltd.mc233.compat.CnpcCompat;
import ltd.mc233.compat.CnpcTradeCache;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.net.TradeCountsMsg;

/**
 * CustomNPCs 交易界面上的一层信息覆盖。
 * <p>
 * 鼠标悬停在某组交易的商品格上时, 在屏幕左上角显示这组交易所需货币的<b>背包 + 随身仓库合计</b>。
 * 数量来自服务端(仓库只在服务端), 打开界面时问一次、之后每秒刷一次。
 * <p>
 * 整个类只在装了 CustomNPCs 且当前界面确实是它的交易界面时才做事; 其余情况一律直接返回。
 */
@Mod.EventBusSubscriber(modid = PortableStorage.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class CnpcTradeOverlay {

    private CnpcTradeOverlay() {}

    private static final long REFRESH_MS = 1000;

    /** 打开交易界面就问一次, 好让界面第一帧的"足够/缺少"判断就是对的。 */
    @SubscribeEvent
    public static void onScreenInit(ScreenEvent.Init.Post event) {
        Object role = roleOf(event.getScreen());
        if (role == null) {
            CnpcTradeCache.clear(); // 离开交易界面, 缓存作废
            return;
        }
        requestCounts(role, true);
    }

    @SubscribeEvent
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        Object role = roleOf(event.getScreen());
        if (role == null) return;
        try {
            requestCounts(role, false); // 每秒刷一次, 仓库数量变了也能跟上
            draw(event.getGuiGraphics(), (AbstractContainerScreen<?>) event.getScreen(), role);
        } catch (Throwable t) {
            reportOnce(t);
        }
    }

    /** 当前界面是 CNPC 的商人界面就返回它的 RoleTrader, 否则 null。 */
    private static Object roleOf(Screen screen) {
        if (!CnpcCompat.loaded()) return null;
        if (!(screen instanceof AbstractContainerScreen<?> cs)) return null;
        return CnpcCompat.traderRole(cs.getMenu());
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

    private static void draw(GuiGraphics g, AbstractContainerScreen<?> screen, Object role) {
        Slot hovered = screen.getSlotUnderMouse();
        if (hovered == null || !hovered.hasItem()) return;

        // 只在悬停"商品格"时显示。用格子在其所属容器里的下标判断, 而不是容器里的绝对槽位号 ——
        // 后者依赖 CNPC 添加槽位的顺序, 那是它的内部实现, 改了就错。
        Container sold = CnpcCompat.soldInventory(role);
        if (sold == null || hovered.container != sold) return;
        int trade = hovered.getSlotIndex();

        Container currency = CnpcCompat.currencyInventory(role);
        if (currency == null) return;
        boolean ignoreDamage = CnpcCompat.ignoreDamage(role);
        boolean ignoreNBT = CnpcCompat.ignoreNBT(role);

        List<String> lines = new ArrayList<>();
        // 第 n 组交易的两种货币分别在 n 和 n+18
        addCurrencyLine(lines, currency, trade, ignoreDamage, ignoreNBT);
        addCurrencyLine(lines, currency, trade + CnpcCompat.TRADE_SLOTS, ignoreDamage, ignoreNBT);
        if (lines.isEmpty()) return;

        int y = 6;
        for (String line : lines) {
            g.drawString(Minecraft.getInstance().font, line, 6, y, 0xFFFFFF, true);
            y += 10;
        }
    }

    private static void addCurrencyLine(List<String> out, Container currency, int index, boolean ignoreDamage,
        boolean ignoreNBT) {
        if (index < 0 || index >= currency.getContainerSize()) return;
        ItemStack c = currency.getItem(index);
        if (c.isEmpty()) return;
        // 两个货币格是同种就只显示一行
        for (String s : out) {
            if (s.startsWith(c.getHoverName().getString() + ":")) return;
        }
        long total = CnpcTradeCache.available(c, ignoreDamage, ignoreNBT);
        out.add(c.getHoverName().getString() + ": " + total);
    }

    private static boolean loggedError = false;

    private static void reportOnce(Throwable t) {
        if (loggedError) return;
        loggedError = true;
        PortableStorage.LOG.error("CustomNPCs 交易界面覆盖绘制异常(已忽略, 不再重复)", t);
    }
}
