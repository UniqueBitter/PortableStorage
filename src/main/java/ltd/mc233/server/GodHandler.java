package ltd.mc233.server;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.core.StorageService;

/** /god 无敌: 免疫一切伤害、攻击必杀、常驻饱食并自动清负面效果。 */
public final class GodHandler {

    private GodHandler() {}

    public static boolean isGod(ServerPlayer player) {
        return StorageService.storage(player).god();
    }

    public static void setGod(ServerPlayer player, boolean on) {
        StorageService.storage(player).setGod(on);
        StorageService.data(player).setDirty();
    }

    /** 在最早的阶段整个取消伤害 —— 坠落、火、虚空全都拦得住。 */
    @SubscribeEvent
    public static void onAttack(LivingAttackEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp && isGod(sp)) event.setCanceled(true);
    }

    /** 无敌的人打别人 = 秒杀: 伤害拉到目标血上限 +1(这一步已过护甲/抗性, 直接扣血)。 */
    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer sp && isGod(sp)) {
            event.setAmount(event.getEntity().getMaxHealth() + 1.0F);
        }
    }

    @SubscribeEvent
    public static void onTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        if (!(event.player instanceof ServerPlayer sp)) return;
        if (!isGod(sp)) return;

        sp.getFoodData().setFoodLevel(20);
        sp.getFoodData().setSaturation(20.0F);

        if (sp.getActiveEffects().isEmpty()) return;
        List<MobEffect> bad = new ArrayList<>();
        for (MobEffectInstance inst : sp.getActiveEffects()) {
            if (inst.getEffect().getCategory() == MobEffectCategory.HARMFUL) bad.add(inst.getEffect());
        }
        for (MobEffect e : bad) sp.removeEffect(e); // 先收集再删, 免得边遍历边改
    }
}
