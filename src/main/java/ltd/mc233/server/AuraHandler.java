package ltd.mc233.server;

import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;

/**
 * /aura 杀怪光环: 敌对生物一进半径就死。
 * <p>
 * 伤害来源刻意用 {@code playerAttack(玩家)} 而不是直接把血设成 0 —— 这样击杀算在玩家头上,
 * 掉落、经验、抢夺附魔、以及各种"击杀 N 只"的任务统计才都正常。
 */
public final class AuraHandler {

    private AuraHandler() {}

    public static final int DEFAULT_RADIUS = 10;
    /** 每几 tick 扫一次。5 tick(0.25 秒)已经完全无感, 但比每 tick 扫省掉 80% 的范围查询。 */
    private static final int SCAN_INTERVAL = 5;

    private static boolean loggedError = false;

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        try {
            doTick(event);
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                PortableStorage.LOG.error("杀怪光环 tick 异常(已忽略, 不再重复报告)", t);
            }
        }
    }

    private static void doTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer player)) return;

        int radius = StorageService.storage(player).auraRadius();
        if (radius <= 0) return;
        if (!player.isAlive() || player.isSpectator()) return;
        if (player.tickCount % SCAN_INTERVAL != 0) return;

        // 只挑敌对生物(Enemy): 村民、动物、驯服的宠物、铁傀儡、其他玩家都不实现这个接口, 自然不会误伤。
        List<LivingEntity> targets = player.level()
            .getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e instanceof Enemy && e.isAlive());
        if (targets.isEmpty()) return;

        double radiusSq = (double) radius * radius;
        DamageSource source = player.damageSources().playerAttack(player);
        for (LivingEntity mob : targets) {
            // 上面查的是方盒, 这里再按球形裁一次, 免得对角线上够到 17 格外的怪
            if (mob.distanceToSqr(player) > radiusSq) continue;
            // 给足够大的伤害, 保证穿透护甲(最多减 80%)与抗性
            mob.hurt(source, mob.getMaxHealth() * 100.0F + 1000.0F);
        }
    }
}
