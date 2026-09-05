package ltd.mc233.server;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;

/**
 * /god 的四项: 免伤、攻击必杀、常驻饱食、自动清负面。四项各自独立开关。
 * <p>
 * 前两项挂在伤害事件上, 后两项在 tick 里做。
 */
public final class GodHandler {

    private GodHandler() {}

    private static boolean loggedError = false;

    /** 伤害相关的两项。注册一次, 之后一直生效(不开 god 的玩家走的是最开头那个 return true)。 */
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            // 免伤: 在 LivingEntity#hurt 的最开头整个取消, 坠落、火、饥饿、虚空全都拦得住
            if (entity instanceof ServerPlayer victim && StorageService.storage(victim).godDamage()) return false;

            // 攻击必杀: 把目标的血压到一个必死的值, 再放这一下伤害正常走完。
            //
            // 为什么不是"把伤害改大" —— 这个事件只能允许/取消, 改不了数值。而如果在这里直接
            // 取消并另外补一记致命伤, 就会在 hurt() 的调用栈里重入 hurt(), 还得自己防递归。
            // 压血这种写法让原版的死亡流程原样跑完, 击杀归属、掉落、经验、抢夺附魔、任务统计全都正常。
            //
            // 0.001 这个值: 伤害要先过护甲和抗性。满附魔护甲(80%) × 抗性 III(60%) × 保护(80%)
            // 叠下来也只能把 1 点基础伤害削到 0.016, 仍然够致死。
            if (source.getEntity() instanceof ServerPlayer attacker && attacker != entity
                && StorageService.storage(attacker).godKill()) {
                entity.setAbsorptionAmount(0);
                entity.setHealth(0.001F);
            }
            return true;
        });
    }

    /** 饱食与清负面。由服务端 tick 事件每 tick 调一次, 自己遍历在线玩家。 */
    public static void tick(MinecraftServer server) {
        try {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) doTick(player);
        } catch (Throwable t) {
            if (!loggedError) {
                loggedError = true;
                PortableStorage.LOG.error("/god tick 异常(已忽略, 不再重复报告)", t);
            }
        }
    }

    private static void doTick(ServerPlayer player) {
        PlayerStorage s = StorageService.storage(player);

        if (s.godFood()) {
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(20.0F);
        }

        if (s.godClean() && !player.getActiveEffects().isEmpty()) {
            List<MobEffect> bad = new ArrayList<>();
            for (MobEffectInstance inst : player.getActiveEffects()) {
                if (inst.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(inst.getEffect());
            }
            for (MobEffect e : bad) player.removeEffect(e); // 先收集再删, 免得边遍历边改
        }
    }
}
