package ltd.mc233.server;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import ltd.mc233.PortableStorage;
import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.data.StackKey;

/**
 * /god 的六项: 免伤、攻击必杀、必掉、范围击杀、常驻饱食、自动清负面。六项各自独立开关。
 * <p>
 * 免伤/必杀/必掉挂在伤害与死亡事件上, 范围击杀和后两项在 tick 里做。
 * <p>
 * "必掉"的口径是<b>它能掉的必掉</b>, 不是"它身上有的都掉" —— 几率明写为 0 的装备位不碰,
 * 战利品表里没有的东西也不会凭空造出来。地图作者不想给的东西, 这个开关不该给。
 */
public final class GodHandler {

    private GodHandler() {}

    /** 范围击杀每几 tick 扫一次。5 tick(0.25 秒)已经完全无感, 但比每 tick 扫省掉 80% 的范围查询。 */
    private static final int AURA_SCAN_INTERVAL = 5;

    /**
     * "必掉"滚战利品表的两个上限。
     * <p>
     * 想要"爆出所有它能掉的东西", 但战利品表的条件是随机判定的, 没有"把所有分支都取出来"的公开入口
     * (那得去拆 LootPool 的私有结构)。所以改成反复滚同一张表、把出现过的种类并起来:
     * 连着 {@link #STABLE_ROLLS} 次没滚出新种类就收手, 最多滚 {@link #MAX_ROLLS} 次。
     * <p>
     * 普通怪一两种掉落, 32 次就停了; 凋灵骷髅头那种 2.5% 的稀有掉落靠 128 次把命中率顶到 96%。
     */
    private static final int MAX_ROLLS = 128;
    private static final int STABLE_ROLLS = 32;

    private static boolean loggedError = false;
    private static boolean loggedLootError = false;

    /** 伤害与死亡相关的三项。注册一次, 之后一直生效(没开 god 的玩家走的是最前面那几个 return)。 */
    public static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
            // 免伤: 在 LivingEntity#hurt 的最开头整个取消, 坠落、火、饥饿、虚空全都拦得住
            if (entity instanceof ServerPlayer victim && StorageService.storage(victim).godDamage()) return false;

            if (source.getEntity() instanceof ServerPlayer attacker && attacker != entity) {
                PlayerStorage s = StorageService.storage(attacker);

                // 攻击必杀: 把目标的血压到一个必死的值, 再放这一下伤害正常走完。
                //
                // 为什么不是"把伤害改大" —— 这个事件只能允许/取消, 改不了数值。而如果在这里直接
                // 取消并另外补一记致命伤, 就会在 hurt() 的调用栈里重入 hurt(), 还得自己防递归。
                // 压血这种写法让原版的死亡流程原样跑完, 击杀归属、掉落、经验、抢夺附魔、任务统计
                // 全都正常。
                //
                // 0.001 这个值: 伤害要先过护甲和抗性。满附魔护甲(80%) × 抗性 III(60%) × 保护(80%)
                // 叠下来也只能把 1 点基础伤害削到 0.016, 仍然够致死。
                if (s.godKill()) {
                    entity.setAbsorptionAmount(0);
                    entity.setHealth(0.001F);
                }
            }
            return true;
        });

        // 必掉的第一半: 装备。挂在 ALLOW_DEATH 而不是 ALLOW_DAMAGE ——
        // 这个事件只在"这一下确实致命"时触发, 且仍排在 die() → dropAllDeathLoot 之前。
        // 挂在伤害事件上的话, 没打死的怪会被永久改掉几率, 白留一身后遗症。
        ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
            if (source.getEntity() instanceof ServerPlayer killer && entity != killer
                && StorageService.storage(killer).godDrop() && entity instanceof Mob mob) {
                forceEquipmentDrops(mob);
            }
            return true; // 只是搭个便车改几率, 死亡本身照常
        });

        // 必掉的第二半: 原版按自己的几率掉完之后, 再把"这张表还能掉出什么"补上。
        // AFTER_DEATH injected 在 die() 里 broadcastEntityEvent 那一句, 排在 dropAllDeathLoot 之后,
        // 所以这时候原版该掉的已经落地了, 这里补的是额外的。
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (!(source.getEntity() instanceof ServerPlayer killer)) return;
            if (entity == killer) return;
            if (!StorageService.storage(killer).godDrop()) return;
            try {
                dropEverything(killer, entity, source);
            } catch (Throwable t) {
                if (!loggedLootError) {
                    loggedLootError = true;
                    PortableStorage.LOG.error("/god drop 滚战利品表失败(已忽略, 不再重复报告)", t);
                }
            }
        });
    }

    /**
     * 把装备位的掉落几率提到必掉 —— 但<b>只提本来就大于 0 的那些</b>。
     * <p>
     * 几率为 0 的槽位一律不碰。地图作者给 NPC 穿的成套装备、任务用的道具, 常常是
     * {@code ArmorDropChances:[0f,0f,0f,0f]} 明写着"不掉"的; 一律拉满就等于把人家压根没打算
     * 给出去的东西变成可刷的。"必掉"的本意是<b>它能掉的必掉</b>, 不是"它有的都掉"。
     * <p>
     * 提到 1.0 而不是 2.0: 原版 {@code Mob#dropCustomDeathLoot} 里"几率 &gt; 1"是另一条分支,
     * 掉出来的装备<b>不磨损</b>。那已经超出"必掉"了, 属于额外的白送。1.0 保留原版那套随机耐久。
     */
    private static void forceEquipmentDrops(Mob mob) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            if (mob.getItemBySlot(slot).isEmpty()) continue;
            // getEquipmentDropChance 本来是 protected, 靠 access widener 开出来的
            if (mob.getEquipmentDropChance(slot) <= 0.0F) continue; // 明写着不掉的, 尊重它
            mob.setDropChance(slot, 1.0F);
        }
    }

    /**
     * 反复滚这只生物的战利品表, 把出现过的<b>每种</b>物品各掉一份(数量取滚到过的最多那次)。
     * <p>
     * 只对<b>挂了自定义战利品表</b>的生物生效 —— 也就是地图用 {@code DeathLootTable} 指到自己那套
     * (如 {@code att2:entities/boss/...})的怪。用原版默认表的一律不碰: 那种表里全是腐肉、铁锭、
     * 胡萝卜、土豆之类, 把它们凑齐了掉出来既没意义, 又会把地面刷满。
     * <p>
     * 是"每种一份"而不是"把 N 次的结果全给": 后者杀一只怪能掉出几十组东西, 那不是"必掉", 是刷物品。
     * <p>
     * 用的参数和原版 {@code LivingEntity#dropFromLootTable} 那套一致(含 luck), 所以按抽取次数
     * 放大的条目、只对玩家击杀生效的条目都会照常判定。
     */
    private static void dropEverything(ServerPlayer killer, LivingEntity victim, DamageSource source) {
        if (!(victim.level() instanceof ServerLevel level)) return;
        if (!(victim instanceof Mob mob)) return; // 只有 Mob 认 DeathLootTable
        MinecraftServer server = level.getServer();
        ResourceLocation tableId = mob.getLootTable();
        if (tableId == null || tableId.equals(mob.getDefaultLootTable())) return; // 原版默认表, 不碰
        LootTable table = server.getLootData().getLootTable(tableId);
        if (table == LootTable.EMPTY) return;

        LootParams params = new LootParams.Builder(level)
            .withParameter(LootContextParams.THIS_ENTITY, victim)
            .withParameter(LootContextParams.ORIGIN, victim.position())
            .withParameter(LootContextParams.DAMAGE_SOURCE, source)
            .withOptionalParameter(LootContextParams.KILLER_ENTITY, source.getEntity())
            .withOptionalParameter(LootContextParams.DIRECT_KILLER_ENTITY, source.getDirectEntity())
            .withParameter(LootContextParams.LAST_DAMAGE_PLAYER, killer)
            .withLuck(killer.getLuck())
            .create(LootContextParamSets.ENTITY);

        // 用 StackKey 当键: 它就是"(物品, NBT)"这个身份, 附魔不同的两把剑因此算两种
        Map<StackKey, ItemStack> best = new LinkedHashMap<>();
        int sinceNew = 0;
        for (int i = 0; i < MAX_ROLLS && sinceNew < STABLE_ROLLS; i++) {
            boolean foundNew = false;
            for (ItemStack st : table.getRandomItems(params)) {
                if (st.isEmpty()) continue;
                StackKey key = StackKey.of(st);
                ItemStack cur = best.get(key);
                if (cur == null) {
                    best.put(key, st.copy());
                    foundNew = true;
                } else if (st.getCount() > cur.getCount()) {
                    best.put(key, st.copy()); // 同一种取滚到过的最多的那次
                }
            }
            sinceNew = foundNew ? 0 : sinceNew + 1;
        }

        for (ItemStack st : best.values()) {
            ItemEntity ie = new ItemEntity(level, victim.getX(), victim.getY(0.5), victim.getZ(), st);
            ie.setDefaultPickUpDelay();
            level.addFreshEntity(ie);
        }
    }

    /** 范围击杀、饱食、清负面。由服务端 tick 事件每 tick 调一次, 自己遍历在线玩家。 */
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

        if (s.godAura()) aura(player, s.auraRadius());
    }

    /**
     * 范围击杀: 敌对生物一进半径就死。
     * <p>
     * 伤害来源刻意用 {@code playerAttack(玩家)} 而不是直接把血设成 0 —— 这样击杀算在玩家头上,
     * 掉落、经验、抢夺附魔、以及各种"击杀 N 只"的任务统计才都正常(必掉那一项也是靠这个认人的)。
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
     * <li><b>正在攻击玩家的生物</b> —— 有些模组的敌对 NPC 直接继承 Mob, 并不实现 Enemy 接口,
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
