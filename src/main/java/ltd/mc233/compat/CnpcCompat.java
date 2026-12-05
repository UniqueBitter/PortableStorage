// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.fml.ModList;

import ltd.mc233.PortableStorage;

/**
 * CustomNPCs 集成的反射层。
 * <p>
 * 故意<b>不</b>在编译期依赖 CNPC: 目标是一个非官方移植版(CustomNPCs-1.20.1-GBPort-Unofficial),
 * 类结构可能随作者更新而变。全走反射 + 一次性缓存, 拿不到就整套集成静默关闭, 绝不影响仓库本身。
 * 没装 CNPC 的存档也照常加载。
 */
public final class CnpcCompat {

    private CnpcCompat() {}

    public static final String MODID = "customnpcs";

    private static Boolean loaded;
    private static boolean resolved;
    private static Method compareStacks; // NoppesUtilPlayer.compareItems(ItemStack, ItemStack, boolean, boolean)

    public static boolean loaded() {
        if (loaded == null) loaded = ModList.get().isLoaded(MODID);
        return loaded;
    }

    /** 解析一次就缓存; 解析失败则永久返回 false, 集成整体降级为"不存在"。 */
    private static synchronized boolean resolve() {
        if (resolved) return compareStacks != null;
        resolved = true;
        if (!loaded()) return false;
        try {
            Class<?> util = Class.forName("noppes.npcs.NoppesUtilPlayer");
            compareStacks = util
                .getMethod("compareItems", ItemStack.class, ItemStack.class, boolean.class, boolean.class);
        } catch (Throwable t) {
            PortableStorage.LOG.warn("找不到 CustomNPCs 的 NoppesUtilPlayer.compareItems, 随身仓库的 NPC 集成已关闭", t);
            compareStacks = null;
        }
        return compareStacks != null;
    }

    /**
     * 「candidate 算不算 required 要的那件东西」—— 直接借 CNPC 自己的判定, 保证与它零分歧
     * (是否忽略耐久 / 忽略 NBT 都由 CNPC 那套规则说了算)。
     */
    public static boolean sameItem(ItemStack required, ItemStack candidate, boolean ignoreDamage, boolean ignoreNBT) {
        if (required.isEmpty() || candidate.isEmpty()) return false;
        if (!resolve()) return false;
        try {
            return (Boolean) compareStacks.invoke(null, required, candidate, ignoreDamage, ignoreNBT);
        } catch (Throwable t) {
            return false;
        }
    }

    // ===== 商人(RoleTrader)字段读取 =====

    /** 从 ContainerNPCTrader 里取出 RoleTrader(它的 role 字段是 public 的)。取不到返回 null。 */
    public static Object traderRole(Object menu) {
        if (menu == null) return null;
        try {
            if (!menu.getClass().getName().equals("noppes.npcs.containers.ContainerNPCTrader")) return null;
            Field f = menu.getClass().getField("role");
            return f.get(menu);
        } catch (Throwable t) {
            return null;
        }
    }

    /** RoleTrader.inventoryCurrency —— 它继承自 SimpleContainer, 所以能直接当 Container 用。 */
    public static Container currencyInventory(Object role) {
        return objectField(role, "inventoryCurrency", Container.class);
    }

    /** RoleTrader.inventorySold: 18 个"商品"格, 格子下标就是这家商人的第几组交易。 */
    public static Container soldInventory(Object role) {
        return objectField(role, "inventorySold", Container.class);
    }

    /** 一家商人最多 18 组交易; 第 n 组的两种货币分别在 inventoryCurrency 的 n 和 n+18。 */
    public static final int TRADE_SLOTS = 18;

    public static boolean ignoreDamage(Object role) {
        return booleanField(role, "ignoreDamage");
    }

    public static boolean ignoreNBT(Object role) {
        return booleanField(role, "ignoreNBT");
    }

    private static <T> T objectField(Object owner, String name, Class<T> type) {
        if (owner == null) return null;
        try {
            Object v = owner.getClass().getField(name).get(owner);
            return type.isInstance(v) ? type.cast(v) : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean booleanField(Object owner, String name) {
        if (owner == null) return false;
        try {
            return owner.getClass().getField(name).getBoolean(owner);
        } catch (Throwable t) {
            return false;
        }
    }
}
