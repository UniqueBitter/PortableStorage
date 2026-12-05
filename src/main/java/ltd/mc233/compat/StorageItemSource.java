// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.compat;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import ltd.mc233.core.StorageService;

/**
 * CNPC 集成的胶水层: 把"随身仓库"当成玩家背包之外的另一个物品来源。
 * <p>
 * 匹配一律走 {@link CnpcCompat#sameItem}(即 CNPC 自己的 compareItems), 与 CNPC 的判定零分歧。
 */
public final class StorageItemSource {

    private StorageItemSource() {}

    /** 背包里有几个符合 required 的。 */
    public static long countInInventory(Player player, ItemStack required, boolean ignoreDamage, boolean ignoreNBT) {
        if (player == null || required.isEmpty()) return 0;
        long sum = 0;
        for (ItemStack st : player.getInventory().items) {
            if (!st.isEmpty() && CnpcCompat.sameItem(required, st, ignoreDamage, ignoreNBT)) sum += st.getCount();
        }
        return sum;
    }

    /** 随身仓库里有几个符合 required 的。只有服务端拿得到仓库数据。 */
    public static long countInStorage(ServerPlayer player, ItemStack required, boolean ignoreDamage,
        boolean ignoreNBT) {
        if (player == null || required.isEmpty()) return 0;
        return StorageService.storage(player)
            .countMatching(proto -> CnpcCompat.sameItem(required, proto, ignoreDamage, ignoreNBT));
    }

    /** 背包 + 仓库合计。 */
    public static long countAvailable(ServerPlayer player, ItemStack required, boolean ignoreDamage,
        boolean ignoreNBT) {
        return countInInventory(player, required, ignoreDamage, ignoreNBT)
            + countInStorage(player, required, ignoreDamage, ignoreNBT);
    }

    /** 从仓库最多扣 need 个符合 required 的, 返回实际扣除量。 */
    public static long extractFromStorage(ServerPlayer player, ItemStack required, long need, boolean ignoreDamage,
        boolean ignoreNBT) {
        if (player == null || required.isEmpty() || need <= 0) return 0;
        long took = StorageService.storage(player)
            .extractMatching(need, proto -> CnpcCompat.sameItem(required, proto, ignoreDamage, ignoreNBT));
        if (took > 0) StorageService.data(player).setDirty();
        return took;
    }
}
