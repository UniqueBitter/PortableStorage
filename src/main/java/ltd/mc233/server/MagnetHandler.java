// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.List;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
import ltd.mc233.core.MagnetRouter;
import ltd.mc233.core.Stacks;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;

/** 磁铁: 按档位把范围内的掉落物吸进背包或直接吸进随身仓库，经验球按原版规则拾取。K 键切档。 */
public final class MagnetHandler {

    private MagnetHandler() {}

    private static boolean loggedError = false;

    /** 由服务端 tick 事件每 tick 调一次, 自己遍历在线玩家。 */
    public static void tick(MinecraftServer server) {
        try {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) doTick(player);
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                PortableStorage.LOG.error("磁铁 tick 异常(已忽略, 不再重复报告)", t);
            }
        }
    }

    private static void doTick(ServerPlayer player) {
        PlayerStorage s = StorageService.storage(player);
        int mode = s.magnetMode();
        if (mode == 0) return;

        // 降频: 每 3 tick 扫一次就够(拾取延迟 ≤150ms 无感), 省掉每 tick 的范围实体查询
        if (player.tickCount % 3 != 0) return;

        AABB area = player.getBoundingBox().inflate(PsConfig.magnetRadius());
        if (!player.isSpectator() && player.takeXpDelay == 0) {
            List<ExperienceOrb> orbs = player.level.getEntitiesOfClass(ExperienceOrb.class, area, ExperienceOrb::isAlive);
            // 走原版拾取逻辑，保留经验修补、合并经验球计数和拾取冷却。
            if (!orbs.isEmpty()) orbs.get(0).playerTouch(player);
        }

        List<ItemEntity> list = player.level.getEntitiesOfClass(ItemEntity.class, area);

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
                ItemStack toInv = Stacks.count(st, split.toInv());
                player.inventory.add(toInv);
                taken += split.toInv() - toInv.getCount(); // 实际进了背包的部分
                if (!toInv.isEmpty()) { // 背包没全放下, 余量转进仓库(仓库无上限, 一定收得下)
                    int left = toInv.getCount();
                    StorageService.deposit(player, toInv);
                    taken += left;
                }
            }
            if (split.toStorage() > 0) {
                StorageService.deposit(player, Stacks.count(st, split.toStorage()));
                taken += split.toStorage();
            }

            if (taken <= 0) continue;
            if (taken >= st.getCount()) {
                ei.remove();
            } else {
                st.shrink(taken); // 只收走一部分, 剩下的留在地上
                ei.setItem(st);
            }
            player.level
                .playSound(null, player.blockPosition(), SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.1F, 1.0F);
        }
    }

    /** 背包里还能再装下多少个该物品(空格算满堆叠, 同种未满的格算剩余空间)。 */
    private static int freeSpaceFor(ServerPlayer player, ItemStack st) {
        int free = 0;
        int max = st.getMaxStackSize();
        for (ItemStack slot : player.inventory.items) {
            if (slot.isEmpty()) {
                free += max;
            } else if (Stacks.same(slot, st) && slot.getCount() < slot.getMaxStackSize()) {
                free += slot.getMaxStackSize() - slot.getCount();
            }
        }
        return free;
    }
}
