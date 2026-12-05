// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.List;
import ltd.mc233.PortableStorage;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.data.StorageSavedData;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class GodHandler {
    private GodHandler() {}

    private static final int AURA_SCAN_INTERVAL = 5;
    private static final ResourceLocation LUCK_ID = ResourceLocation.fromNamespaceAndPath(PortableStorage.MODID, "luck");

    private static PlayerStorage state(ServerPlayer player) {
        return StorageSavedData.get(player).of(player);
    }

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && state(player).god(PlayerStorage.GOD_DAMAGE)) {
            event.setCanceled(true);
        }
    }

    public static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player && state(player).god(PlayerStorage.GOD_KILL)) {
            event.setNewDamage(event.getEntity().getMaxHealth() + event.getEntity().getAbsorptionAmount() + 1);
        }
    }

    public static void syncMining(ServerPlayer player) {
        var attribute = player.getAttribute(PortableStorage.MINING_SPEED);
        if (attribute == null) return;
        var state = state(player);
        int multiplier = state.mineSpeedOn() ? state.mineSpeed() : 0;
        if (attribute.getBaseValue() != multiplier) attribute.setBaseValue(multiplier);
    }

    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        double multiplier = event.getEntity().getAttributeValue(PortableStorage.MINING_SPEED);
        if (multiplier <= 0) return;
        float boosted = (float) (event.getNewSpeed() * multiplier);
        var pos = event.getPosition().orElse(null);
        if (pos != null) {
            float hardness = event.getState().getDestroySpeed(event.getEntity().level(), pos);
            if (hardness > 0) boosted = Math.min(boosted, hardness * 30 * 0.95F);
        }
        event.setNewSpeed(boosted);
    }

    public static void onHarvest(PlayerEvent.HarvestCheck event) {
        if (event.getEntity().getAttributeValue(PortableStorage.MINING_SPEED) > 0) event.setCanHarvest(true);
    }

    public static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        PlayerStorage state = state(player);
        syncMining(player);
        var luck = player.getAttribute(Attributes.LUCK);
        if (luck != null && state.god(PlayerStorage.GOD_LUCK) != luck.hasModifier(LUCK_ID)) {
            if (state.god(PlayerStorage.GOD_LUCK)) {
                luck.addTransientModifier(new AttributeModifier(LUCK_ID, 1, AttributeModifier.Operation.ADD_VALUE));
            } else {
                luck.removeModifier(LUCK_ID);
            }
        }
        if (state.god(PlayerStorage.GOD_FOOD)) {
            player.getFoodData().setFoodLevel(20);
            player.getFoodData().setSaturation(20);
        }
        if (state.god(PlayerStorage.GOD_CLEAN)) {
            for (var effect : List.copyOf(player.getActiveEffects())) {
                if (effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) player.removeEffect(effect.getEffect());
            }
        }
        if (state.god(PlayerStorage.GOD_AURA)) aura(player, state.auraRadius());
    }

    private static void aura(ServerPlayer player, int radius) {
        if (!player.isAlive() || player.isSpectator()) return;
        if (player.tickCount % AURA_SCAN_INTERVAL != 0) return;

        List<LivingEntity> targets = player.level()
            .getEntitiesOfClass(
                LivingEntity.class,
                player.getBoundingBox().inflate(radius),
                e -> e.isAlive() && !player.isAlliedTo(e) && isHostileTo(e, player));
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

    private static boolean isHostileTo(LivingEntity entity, ServerPlayer player) {
        if (entity instanceof Enemy) return true;
        if (entity instanceof Mob mob && mob.getTarget() == player) return true;
        return entity instanceof NeutralMob neutral && neutral.isAngryAt(player);
    }
}
