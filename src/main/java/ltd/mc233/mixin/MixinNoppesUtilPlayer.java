// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import ltd.mc233.compat.CnpcTradeCache;
import ltd.mc233.compat.StorageItemSource;

/**
 * 让 CustomNPCs 的商人交易把随身仓库也算进去。
 * <p>
 * CNPC 里所有 role 的"够不够 / 扣多少"最终都落到 NoppesUtilPlayer 这两个静态方法上, 钩住它们
 * 就等于一次性覆盖了交易(以及任何复用这两个方法的地方)。
 * <p>
 * 目标是 CNPC 自有的、未混淆的类与方法, 所以用 {@code targets=} 字符串 + {@code remap = false} ——
 * 这样本 mod 编译期完全不依赖 CNPC, 没装 CNPC 时这个 mixin 直接不生效(见 mixins.json 的 defaultRequire=0)。
 * compareItems 有 2 参与 4 参两个重载, 用完整描述符区分, 只钩 (Player, ItemStack, boolean, boolean) 那个。
 */
@Pseudo
@Mixin(targets = "noppes.npcs.NoppesUtilPlayer", remap = false)
public abstract class MixinNoppesUtilPlayer {

    /** HEAD 算出"背包扣完还差多少", RETURN 时再从仓库补扣 —— 靠它在两个注入点之间传值。 */
    private static final ThreadLocal<Long> ps$remain = new ThreadLocal<>();

    /** "够不够"判定: CNPC 判 false 时, 把仓库算进去再判一次。 */
    @Inject(
        method = "compareItems(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZZ)Z",
        at = @At("RETURN"),
        cancellable = true,
        remap = false)
    private static void ps$compareItems(Player player, ItemStack item, boolean ignoreDamage, boolean ignoreNBT,
        CallbackInfoReturnable<Boolean> cir) {
        if (cir.getReturnValueZ() || item == null || item.isEmpty()) return; // 背包已够, 不插手

        long have;
        if (player instanceof ServerPlayer sp) {
            have = StorageItemSource.countAvailable(sp, item, ignoreDamage, ignoreNBT);
        } else {
            // 客户端没有仓库数据, 读打开界面时同步过来的缓存, 好让界面上的"足够/缺少"跟服务端说的一致
            have = CnpcTradeCache.available(item, ignoreDamage, ignoreNBT);
        }
        if (have >= item.getCount()) cir.setReturnValue(true);
    }

    /** 消耗前: 记下"背包出得起多少、还差多少", 免得等会儿把背包已付的那部分从仓库重复扣一遍。 */
    @Inject(
        method = "consumeItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZZ)V",
        at = @At("HEAD"),
        remap = false)
    private static void ps$consumeHead(Player player, ItemStack item, boolean ignoreDamage, boolean ignoreNBT,
        CallbackInfo ci) {
        // 只在服务端扣仓库: 交易点击在两端各跑一次, 两端都扣就是双扣
        if (!(player instanceof ServerPlayer sp) || item == null || item.isEmpty()) {
            ps$remain.remove();
            return;
        }
        long inInv = StorageItemSource.countInInventory(sp, item, ignoreDamage, ignoreNBT);
        ps$remain.set(item.getCount() - Math.min(item.getCount(), inInv));
    }

    /** 消耗后: CNPC 已经扣完背包能出的部分, 差额从仓库补上。 */
    @Inject(
        method = "consumeItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/item/ItemStack;ZZ)V",
        at = @At("RETURN"),
        remap = false)
    private static void ps$consumeReturn(Player player, ItemStack item, boolean ignoreDamage, boolean ignoreNBT,
        CallbackInfo ci) {
        Long remain = ps$remain.get();
        ps$remain.remove();
        if (remain == null || remain <= 0) return;
        if (!(player instanceof ServerPlayer sp) || item == null || item.isEmpty()) return;
        StorageItemSource.extractFromStorage(sp, item, remain, ignoreDamage, ignoreNBT);
    }
}
