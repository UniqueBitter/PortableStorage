// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.compat;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.fml.ModList;

import ltd.mc233.PortableStorage;

/**
 * Lootr 集成(全反射, 编译期不依赖它)。
 * <p>
 * Lootr 把结构里的战利品箱换成了自己的方块实体: <b>每个玩家一份独立战利品, 且在他亲手打开的那一刻
 * 才生成</b>。所以没被打开过的箱子里是真的空的, 只存着一个战利品表引用 —— 普通的"读容器"扫法
 * 什么也扫不到, 这就是 /vacuum 对战利品箱无效的原因。
 * <p>
 * 这里借它自己的 {@code ILootBlockEntity.unpackLootTable} 现场生成这名玩家那一份, 生成完把玩家记进
 * 开启者名单。<b>记名单这步不能省</b>: 不记的话玩家还能再开箱子拿第二份, 等于刷物品。
 */
public final class LootrCompat {

    private LootrCompat() {}

    public static final String MODID = "lootr";

    private static Boolean loaded;
    private static boolean resolved;
    private static Class<?> lootBlockEntity;
    private static Method unpackLootTable; // (Player, Container, ResourceLocation, long)
    private static Method getTable;
    private static Method getSeed;
    private static Method getOpeners;
    private static Method setOpened;
    private static Method updatePacket;

    public static boolean loaded() {
        if (loaded == null) loaded = ModList.get().isLoaded(MODID);
        return loaded;
    }

    private static synchronized boolean resolve() {
        if (resolved) return lootBlockEntity != null;
        resolved = true;
        if (!loaded()) return false;
        try {
            lootBlockEntity = Class.forName("noobanidus.mods.lootr.api.blockentity.ILootBlockEntity");
            unpackLootTable = lootBlockEntity
                .getMethod("unpackLootTable", Player.class, Container.class, ResourceLocation.class, long.class);
            getTable = lootBlockEntity.getMethod("getTable");
            getSeed = lootBlockEntity.getMethod("getSeed");
            getOpeners = lootBlockEntity.getMethod("getOpeners");
            setOpened = lootBlockEntity.getMethod("setOpened", boolean.class);
            updatePacket = lootBlockEntity.getMethod("updatePacketViaState");
        } catch (Throwable t) {
            PortableStorage.LOG.warn("Lootr 的接口对不上, 战利品箱将按普通容器处理", t);
            lootBlockEntity = null;
        }
        return lootBlockEntity != null;
    }

    public static boolean isLootChest(BlockEntity be) {
        return resolve() && lootBlockEntity.isInstance(be);
    }

    /**
     * 给这名玩家生成并取走这个战利品箱里的东西。
     *
     * @return 取到的物品; 箱子他已经开过(战利品在 Lootr 自己的存档里, 不在方块实体上)则返回空表 ——
     *         那种情况交给普通容器路径, 我们不重复生成
     */
    @SuppressWarnings("unchecked")
    public static List<ItemStack> takeLoot(ServerPlayer player, BlockEntity be) {
        List<ItemStack> out = new ArrayList<>();
        if (!isLootChest(be)) return out;
        try {
            Set<UUID> openers = (Set<UUID>) getOpeners.invoke(be);
            // 已经开过 → 那一份在 Lootr 的存档里, 这里再生成一次就是凭空多给
            if (openers != null && openers.contains(player.getUUID())) return out;

            ResourceLocation table = (ResourceLocation) getTable.invoke(be);
            if (table == null) return out;
            long seed = (Long) getSeed.invoke(be);

            int size = (be instanceof Container c) ? c.getContainerSize() : 27;
            SimpleContainer temp = new SimpleContainer(size);
            unpackLootTable.invoke(be, player, temp, table, seed);

            for (int i = 0; i < temp.getContainerSize(); i++) {
                ItemStack stack = temp.getItem(i);
                if (!stack.isEmpty()) out.add(stack.copy());
            }

            // 记成"这人开过了", 否则他走过去再开一次还能拿一份
            if (openers != null) openers.add(player.getUUID());
            setOpened.invoke(be, true);
            updatePacket.invoke(be);
        } catch (Throwable t) {
            reportOnce(t);
            return List.of();
        }
        return out;
    }

    private static boolean loggedError = false;

    private static void reportOnce(Throwable t) {
        if (loggedError) return;
        loggedError = true;
        PortableStorage.LOG.error("取 Lootr 战利品箱异常(已忽略, 不再重复)", t);
    }
}
