// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import ltd.mc233.PortableStorage;
import ltd.mc233.PsConfig;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;

/**
 * /god 的六项: 免伤、攻击必杀、幸运拉满、范围击杀、常驻饱食、自动清负面。六项各自独立开关。
 * <p>
 * 前两项挂在伤害事件上, 其余四项在 tick 里维持。
 */
public final class GodHandler {

    private GodHandler() {}

    /** 范围击杀每几 tick 扫一次。5 tick(0.25 秒)已经完全无感, 但比每 tick 扫省掉 80% 的范围查询。 */
    private static final int AURA_SCAN_INTERVAL = 5;

    /** 幸运加成那个属性修饰符的固定 id。固定下来才能反复"查有没有 → 加/删"而不会叠出好几份。 */
    private static final UUID LUCK_MODIFIER_ID = UUID.fromString("6b2f1a44-9d3e-4c17-8f5a-2e7c0d91b3f8");
    private static final String LUCK_MODIFIER_NAME = "portablestorage.god.luck";

    private static boolean loggedError = false;

    /** 伤害相关的两项。注册一次, 之后一直生效(没开 god 的玩家走的是最前面那几个 return)。 */
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            // 免伤: 在 LivingEntity#hurt 的最开头整个取消, 坠落、火、饥饿、虚空全都拦得住
            if (entity instanceof ServerPlayer victim && StorageService.storage(victim).godDamage()) return false;

            // 攻击必杀: 把目标的血压到一个必死的值, 再放这一下伤害正常走完。
            //
            // 为什么不是"把伤害改大" —— 这个事件只能允许/取消, 改不了数值。而如果在这里直接
            // 取消并另外补一记致命伤, 就会在 hurt() 的调用栈里重入 hurt(), 还得自己防递归。
            // 压血这种写法让原版的死亡流程原样跑完, 击杀归属、掉落、经验、抢夺附魔、任务统计
            // 全都正常。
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

    /** 幸运、范围击杀、饱食、清负面。由服务端 tick 事件每 tick 调一次, 自己遍历在线玩家。 */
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

        syncLuck(player, s.godLuck());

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

        if (s.godAura()) aura(player, s.auraRadius());
    }

    /**
     * 幸运拉满: 往 {@code generic.luck} 上挂一个加成, 关掉就摘下来。
     * <p>
     * 走属性而不是去改地图自己那套记分板, 有三个好处:
     * <ul>
     * <li><b>不用知道地图是怎么算幸运的</b>, 换一张图照样能用;</li>
     * <li><b>不会被覆盖</b> —— 冒险地图那套幸运常常每隔几 tick 就整个重算一遍, 直接写记分板会被
     * 立刻抹掉; 属性修饰符是独立的一份, 和地图挂上来的那份叠加;</li>
     * <li><b>关掉自动回到原值</b>, 不需要自己记"之前是多少"。</li>
     * </ul>
     * 战利品表读的就是 {@code player.getLuck()}(即这个属性), 杀怪掉落和开箱都吃它。
     * <p>
     * 用 <b>transient</b>(不写进玩家存档): 每 tick 自愈, 重连后由这里重新挂上; 哪天把 mod 卸了,
     * 存档里也不会留下一个摘不掉的幸运。
     */
    private static void syncLuck(ServerPlayer player, boolean on) {
        AttributeInstance luck = player.getAttribute(Attributes.LUCK);
        if (luck == null) return;
        AttributeModifier now = luck.getModifier(LUCK_MODIFIER_ID);

        if (!on) {
            if (now != null) luck.removeModifier(LUCK_MODIFIER_ID);
            return;
        }
        double want = PsConfig.luckBonus();
        if (now != null && now.getAmount() == want) return; // 已经是对的, 不用动
        if (now != null) luck.removeModifier(LUCK_MODIFIER_ID); // 配置改过了, 换成新值
        luck.addTransientModifier(
            new AttributeModifier(LUCK_MODIFIER_ID, LUCK_MODIFIER_NAME, want, AttributeModifier.Operation.ADDITION));
    }

    /**
     * 范围击杀: 敌对生物一进半径就死。
     * <p>
     * 伤害来源刻意用 {@code playerAttack(玩家)} 而不是直接把血设成 0 —— 这样击杀算在玩家头上,
     * 掉落、经验、抢夺附魔、以及各种"击杀 N 只"的任务统计才都正常。
     */
    private static void aura(ServerPlayer player, int radius) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (player.tickCount % AURA_SCAN_INTERVAL != 0) return;

        List<LivingEntity> targets = player.level()
            .getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e.isAlive() && isHostileTo(e, player));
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

    /**
     * 判定"这东西该不该被范围击杀清掉"。三条, 命中任意一条即可:
     * <ol>
     * <li>原版认定的敌对生物({@link Enemy}) —— 僵尸骷髅那些;
     * <li><b>正在攻击玩家的生物</b> —— 有些模组/地图的敌对 NPC 直接继承 Mob, 并不实现 Enemy 接口,
     * 光看第 1 条会整个漏掉。而中立的商人 NPC 不会把玩家设成攻击目标, 所以不会误杀;
     * <li>被玩家惹毛的中立生物(僵尸猪灵、末影人等)。
     * </ol>
     * 村民、动物、驯服的宠物、铁傀儡、其他玩家三条都不沾, 天然安全。
     */
    private static boolean isHostileTo(LivingEntity entity, ServerPlayer player) {
        if (entity instanceof Enemy) return true;
        if (entity instanceof Mob mob && mob.getTarget() == player) return true;
        return entity instanceof NeutralMob neutral && neutral.isAngryAt(player);
    }
}
