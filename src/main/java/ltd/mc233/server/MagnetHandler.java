// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
import ltd.mc233.core.MagnetRouter;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;

/** 磁铁: 按档位把范围内的掉落物吸进背包或直接吸进随身仓库。K 键切档。 */
public final class MagnetHandler {

    private MagnetHandler() {}

    private static boolean loggedError = false;

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        try {
            doTick(event);
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                PortableStorage.LOG.error("磁铁 tick 异常(已忽略, 不再重复报告)", t);
            }
        }
    }

    private static void doTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        PlayerStorage s = StorageService.storage(player);
        int mode = s.magnetMode();
        if (mode == 0) return;

        // 降频: 每 3 tick 扫一次就够(拾取延迟 ≤150ms 无感), 省掉每 tick 的范围实体查询
        if (player.tickCount % 3 != 0) return;

        double r = PsConfig.magnetRadius();
        List<ItemEntity> list = player.level()
            .getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(r));
        if (list.isEmpty()) return;

        for (ItemEntity ei : list) {
            if (!ei.isAlive()) continue;
            // 还在拾取冷却里的不碰 —— 顺带也避开了"永久不可拾取"的展示物/任务物(它们的冷却是 32767)
            if (ei.hasPickUpDelay()) continue;
            if (ei.isInvulnerable()) continue;

            ItemStack st = ei.getItem();
            if (st.isEmpty()) continue;

            MagnetRouter.Split split = MagnetRouter.route(mode, st.getCount(), freeSpaceFor(player, st));
            int taken = 0;

            if (split.toInv() > 0) {
                ItemStack toInv = st.copyWithCount(split.toInv());
                player.getInventory().add(toInv);
                taken += split.toInv() - toInv.getCount(); // 实际进了背包的部分
                if (!toInv.isEmpty()) { // 背包没全放下, 余量转进仓库(仓库无上限, 一定收得下)
                    int left = toInv.getCount();
                    StorageService.deposit(player, toInv);
                    taken += left;
                }
            }
            if (split.toStorage() > 0) {
                StorageService.deposit(player, st.copyWithCount(split.toStorage()));
                taken += split.toStorage();
            }

            if (taken <= 0) continue;
            if (taken >= st.getCount()) {
                ei.discard();
            } else {
                st.shrink(taken); // 只收走一部分, 剩下的留在地上
                ei.setItem(st);
            }
            player.level()
                .playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.1F, 1.0F);
        }
    }

    /** 背包里还能再装下多少个该物品(空格算满堆叠, 同种未满的格算剩余空间)。 */
    private static int freeSpaceFor(ServerPlayer player, ItemStack st) {
        int free = 0;
        int max = st.getMaxStackSize();
        for (ItemStack slot : player.getInventory().items) {
            if (slot.isEmpty()) {
                free += max;
            } else if (ItemStack.isSameItemSameTags(slot, st) && slot.getCount() < slot.getMaxStackSize()) {
                free += slot.getMaxStackSize() - slot.getCount();
            }
        }
        return free;
    }
}
