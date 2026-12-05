// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;

/** /god 无敌: 免疫一切伤害、攻击必杀、常驻饱食并自动清负面效果。 */
public final class GodHandler {

    private static final UUID LUCK_MODIFIER_ID = UUID.fromString("6b2f1a44-9d3e-4c17-8f5a-2e7c0d91b3f8");
    private static final String LUCK_MODIFIER_NAME = "portablestorage.god.luck";

    private GodHandler() {}

    public static boolean isGod(ServerPlayer player) {
        return StorageService.storage(player).god();
    }

    public static void setGod(ServerPlayer player, boolean on) {
        StorageService.storage(player).setGod(on);
        StorageService.data(player).setDirty();
    }

    private static void syncLuck(ServerPlayer player, boolean on) {
        AttributeInstance luck = player.getAttribute(Attributes.LUCK);
        if (luck == null) return;
        boolean applied = luck.getModifier(LUCK_MODIFIER_ID) != null;
        if (on == applied) return;
        if (on) {
            luck.addTransientModifier(new AttributeModifier(
                LUCK_MODIFIER_ID, LUCK_MODIFIER_NAME, 1.0, AttributeModifier.Operation.ADDITION));
        } else {
            luck.removeModifier(LUCK_MODIFIER_ID);
        }
    }

    /** 在最早的阶段整个取消伤害 —— 坠落、火、虚空全都拦得住。 */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && isGod(sp)) event.setCanceled(true);
    }

    /**
     * 无敌的人打别人 = 秒杀。
     * <p>
     * 必须钩 {@link LivingDamageEvent} 而不是 LivingHurtEvent —— 1.20.1 里 LivingHurtEvent 在
     * <b>护甲/抗性削减之前</b>触发, 在那儿设多大的伤害都还会被护甲按比例砍掉一截, 于是高护甲的怪
     * 砍不死、剩一点血。LivingDamageEvent 是最后一道, 它的返回值直接拿去扣血。
     * <p>
     * (1.7.10 的 LivingHurtEvent 是在护甲之后触发的, 所以老代码那样写没问题 —— 这是两版的语义差别。)
     */
    @SubscribeEvent
    public static void onDamage(LivingDamageEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer sp && StorageService.storage(sp).god(PlayerStorage.GOD_KILL)) {
            LivingEntity target = event.getEntity();
            // 加上护盾值: 吸收护盾在这一步之前已经扣过, 但多给一点没坏处
            event.setAmount(target.getMaxHealth() + target.getAbsorptionAmount() + 1.0F);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer sp)) return;
        PlayerStorage state = StorageService.storage(sp);
        syncLuck(sp, state.god(PlayerStorage.GOD_LUCK));
        if (state.god(PlayerStorage.GOD_FOOD)) {
            sp.getFoodData().setFoodLevel(20);
            sp.getFoodData().setSaturation(20.0F);
        }
        if (!state.god(PlayerStorage.GOD_CLEAN) || sp.getActiveEffects().isEmpty()) return;
        List<MobEffect> bad = new ArrayList<>();
        for (MobEffectInstance inst : sp.getActiveEffects()) {
            if (inst.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(inst.getEffect());
        }
        for (MobEffect e : bad) sp.removeEffect(e); // 先收集再删, 免得边遍历边改
    }
}
