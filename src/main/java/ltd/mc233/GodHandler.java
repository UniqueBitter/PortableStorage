// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.EntityLiving;
import net.minecraft.entity.EntityCreature;
import net.minecraft.entity.ai.attributes.IAttribute;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.ai.attributes.RangedAttribute;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;

// 无敌(/god): 在 LivingAttackEvent 最早阶段取消该玩家受到的所有伤害(含坠落/火/虚空等)。
public class GodHandler {

    static final int DAMAGE = 1, KILL = 2, FOOD = 4, CLEAN = 8, LUCK = 16, AURA = 32;
    static final int ALL = DAMAGE | KILL | FOOD | CLEAN | LUCK | AURA;
    public static final IAttribute MINING = new RangedAttribute("portablestorage.mining", 0, 0, 10000).setShouldWatch(true);

    static int mode(String name) {
        switch (name) {
            case "damage": return DAMAGE;
            case "kill": return KILL;
            case "food": return FOOD;
            case "clean": return CLEAN;
            case "luck": return LUCK;
            case "aura": return AURA;
            default: return 0;
        }
    }

    static NBTTagCompound data(EntityPlayer p) {
        NBTTagCompound data = p.getEntityData();
        if (!data.hasKey("PlayerPersisted")) data.setTag("PlayerPersisted", new NBTTagCompound());
        return data.getCompoundTag("PlayerPersisted");
    }

    static int modes(EntityPlayer player) {
        NBTTagCompound data = data(player);
        if (data.hasKey("psGodModes")) return data.getInteger("psGodModes");
        return data.getBoolean("psGod") ? DAMAGE | KILL | FOOD | CLEAN : 0;
    }

    static boolean enabled(EntityPlayer player, int flag) {
        return (modes(player) & flag) != 0;
    }

    public static boolean lucky(EntityPlayer player) {
        return enabled(player, LUCK);
    }

    static int radius(EntityPlayer player) {
        int radius = data(player).getInteger("psAuraRadius");
        return radius > 0 ? Math.min(radius, 128) : 10;
    }

    static int syncMining(EntityPlayer player) {
        NBTTagCompound data = data(player);
        int speed = data.hasKey("psMineSpeed") ? data.getInteger("psMineSpeed") : 5;
        int value = data.getBoolean("psMining") ? speed : 0;
        IAttributeInstance attribute = player.getEntityAttribute(MINING);
        if (attribute.getBaseValue() != value) attribute.setBaseValue(value);
        return value;
    }

    @SubscribeEvent
    public void onBreak(PlayerEvent.BreakSpeed event) {
        double multiplier = event.entityPlayer.getEntityAttribute(MINING).getAttributeValue();
        if (multiplier <= 0) return;
        float speed = (float) (event.newSpeed * multiplier);
        float hardness = event.block.getBlockHardness(event.entityPlayer.worldObj, event.x, event.y, event.z);
        event.newSpeed = hardness > 0 ? Math.min(speed, hardness * 30 * 0.95F) : speed;
    }

    @SubscribeEvent
    public void onHarvest(PlayerEvent.HarvestCheck event) {
        if (event.entityPlayer.getEntityAttribute(MINING).getAttributeValue() > 0) event.success = true;
    }

    private static void aura(EntityPlayer p) {
        if (!p.isEntityAlive() || p.ticksExisted % 5 != 0) return;
        int r = radius(p);
        for (Object candidate : p.worldObj.getEntitiesWithinAABB(EntityLiving.class, p.boundingBox.expand(r, r, r))) {
            EntityLiving mob = (EntityLiving) candidate;
            if (!mob.isEntityAlive() || p.isOnSameTeam(mob) || p.getDistanceSqToEntity(mob) > r * r) continue;
            if (mob instanceof IMob || mob.getAttackTarget() == p
                || (mob instanceof EntityCreature && ((EntityCreature) mob).getEntityToAttack() == p)) {
                mob.attackEntityFrom(DamageSource.causePlayerDamage(p), mob.getMaxHealth() * 100 + 1000);
            }
        }
    }

    @SubscribeEvent
    public void onAttack(LivingAttackEvent e) {
        if (e.entityLiving instanceof EntityPlayer && enabled((EntityPlayer) e.entityLiving, DAMAGE)) {
            e.setCanceled(true);
        }
    }

    // god 攻击者秒杀: 伤害设为目标血上限+1(已过护甲/抗性, 直接扣血必死); 近战和自己射出的箭都算。
    @SubscribeEvent
    public void onHurt(LivingHurtEvent e) {
        if (e.source == null || e.entityLiving == null) return;
        if (e.source.getEntity() instanceof EntityPlayer && enabled((EntityPlayer) e.source.getEntity(), KILL)) {
            e.ammount = e.entityLiving.getMaxHealth() + 1.0F;
        }
    }

    // 无敌时: 每 tick 补满饱食度 + 清除所有负面药水效果(中毒/凋零/缓慢/虚弱/失明等)。
    @SubscribeEvent
    public void onTick(TickEvent.PlayerTickEvent e) {
        if (e.player instanceof net.minecraft.entity.player.EntityPlayerMP) {
            LocalFlight.update((net.minecraft.entity.player.EntityPlayerMP)e.player);
            if (e.phase == TickEvent.Phase.END) ChestSnapshot.tick((net.minecraft.entity.player.EntityPlayerMP)e.player);
        }
        if (e.phase != TickEvent.Phase.END) return;
        EntityPlayer p = e.player;
        if (p == null || p.worldObj == null || p.worldObj.isRemote) return;
        syncMining(p);
        int modes = modes(p);
        if ((modes & AURA) != 0) aura(p);
        if ((modes & FOOD) != 0) p.getFoodStats().addStats(20, 1.0F);
        if ((modes & CLEAN) == 0 || p.getActivePotionEffects().isEmpty()) return;
        List<Integer> remove = new ArrayList<Integer>();
        for (Object o : p.getActivePotionEffects()) {
            PotionEffect pe = (PotionEffect) o;
            Potion pot = Potion.potionTypes[pe.getPotionID()];
            if (pot != null && pot.isBadEffect()) remove.add(pe.getPotionID());
        }
        for (Integer id : remove) p.removePotionEffect(id);
    }
}
