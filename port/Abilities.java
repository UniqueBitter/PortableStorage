// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.ArrayList;
import java.util.UUID;
import java.util.WeakHashMap;
import java.lang.reflect.Field;
import cpw.mods.fml.common.network.PacketDispatcher;
import cpw.mods.fml.common.network.Player;
import net.minecraft.block.Block;
import net.minecraft.entity.*;
import net.minecraft.entity.ai.attributes.*;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.potion.Potion;
import net.minecraft.potion.PotionEffect;
import net.minecraft.util.DamageSource;
import net.minecraftforge.event.*;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.event.entity.player.PlayerEvent;

public final class Abilities {
    static final int DAMAGE=1, KILL=2, LUCK=4, AURA=8, FOOD=16, CLEAN=32, ALL=63;
    static final String ETERNAL="PortableWarehouseEternal";
    private static final UUID LUCK_ID=UUID.fromString("6b2f1a44-9d3e-4c17-8f5a-2e7c0d91b3f8");
    private static final WeakHashMap<EntityPlayerMP,Integer> sentMining=new WeakHashMap<EntityPlayerMP,Integer>();
    static int clientMining;
    private static boolean enabled(Entity entity,int flag){
        if(!(entity instanceof EntityPlayerMP))return false;
        EntityPlayerMP p=(EntityPlayerMP)entity;
        return (Store.of(p).godModes&flag)!=0;
    }
    @ForgeSubscribe(priority=EventPriority.HIGHEST)
    public void onAttack(LivingAttackEvent event){
        if(enabled(event.entityLiving,DAMAGE))event.setCanceled(true);
    }
    @ForgeSubscribe
    public void onHurt(LivingHurtEvent event){
        if(event.source!=null&&event.source.func_76346_g()!=event.entityLiving&&enabled(event.source.func_76346_g(),KILL)){
            event.ammount=Math.max(event.ammount,lethalDamage(event.entityLiving));
        }
    }
    private static float lethalDamage(EntityLivingBase mob){
        return (mob.func_110138_aP()+mob.func_110139_bj())*100+1000;
    }
    static void tick(EntityPlayerMP p,Store s){
        syncMining(p,s);
        if((s.godModes&FOOD)!=0)p.func_71024_bL().func_75122_a(20,1f);
        if((s.godModes&CLEAN)!=0&&!p.func_70651_bq().isEmpty()){
            for(Object obj:new ArrayList(p.func_70651_bq())){
                int id=((PotionEffect)obj).func_76456_a();
                if(id>=0&&id<Potion.field_76425_a.length&&Potion.field_76425_a[id]!=null&&Potion.field_76425_a[id].func_76398_f())p.func_82170_o(id);
            }
        }
        if((s.godModes&LUCK)!=0&&p.field_70173_aa%20==0)syncLuck(p,s);
        if((s.godModes&AURA)==0||p.field_70173_aa%5!=0||!p.func_70089_S())return;
        int r=s.auraRadius;
        DamageSource source=DamageSource.func_76365_a(p);
        for(Object obj:p.field_70170_p.func_72872_a(EntityLivingBase.class,p.field_70121_D.func_72314_b(r,r,r))){
            EntityLivingBase mob=(EntityLivingBase)obj;
            if(mob instanceof EntityPlayer||!mob.func_70089_S()||p.func_70068_e(mob)>r*r)continue;
            boolean targetsPlayer=mob instanceof EntityLiving&&((EntityLiving)mob).func_70638_az()==p;
            if(mob instanceof IMob||targetsPlayer||mob instanceof EntityCreature&&((EntityCreature)mob).func_70777_m()==p)
                mob.func_70097_a(source,lethalDamage(mob));
        }
    }
    static boolean luckyKill(DamageSource source){return source!=null&&enabled(source.func_76346_g(),LUCK);}
    static void syncLuck(EntityPlayerMP p,Store s){
        AttributeInstance attr=p.func_110140_aT().func_111152_a("generic.luck");
        if(attr==null)return;
        AttributeModifier applied=attr.func_111127_a(LUCK_ID);
        if((s.godModes&LUCK)!=0){
            if(applied==null)attr.func_111121_a(new AttributeModifier(LUCK_ID,"PortableStorage luck",15,0).func_111168_a(false));
        }else if(applied!=null)attr.func_111124_b(applied);
    }
    public static boolean hasEternal(Object stack){
        ItemStack item=(ItemStack)stack;
        return item.func_77978_p()!=null&&item.func_77978_p().func_74767_n(ETERNAL);
    }
    static void syncMining(EntityPlayerMP p,Store s){
        int speed=s.miningEnabled?s.miningMultiplier:0;
        Integer previous=sentMining.get(p);
        if(previous!=null&&previous.intValue()==speed)return;
        byte[] payload={(byte)Wire.MINING,(byte)(speed>>>8),(byte)speed};
        PacketDispatcher.sendPacketToPlayer(PacketDispatcher.getPacket(Wire.CHANNEL,payload),(Player)p);
        sentMining.put(p,speed);
    }
    private static int miningSpeed(EntityPlayer p){
        if(!(p instanceof EntityPlayerMP))return clientMining;
        Store s=Store.of(p);return s.miningEnabled?s.miningMultiplier:0;
    }
    private static Field baseHardness;
    @ForgeSubscribe public void breakSpeed(PlayerEvent.BreakSpeed e){
        int multiplier=miningSpeed(e.entityPlayer);
        if(multiplier==0)return;
        float boosted=e.newSpeed*multiplier;
        // Legacy BreakSpeed carries metadata but no target coordinates. Use the block's base hardness for the cap.
        try{
            if(baseHardness==null){baseHardness=Block.class.getDeclaredField("field_71989_cb");baseHardness.setAccessible(true);}
            float hardness=baseHardness.getFloat(e.block);
            if(hardness>0)boosted=Math.min(boosted,hardness*30f*.95f);
        }catch(ReflectiveOperationException ignored){}
        e.newSpeed=boosted;
    }
    @ForgeSubscribe public void harvest(PlayerEvent.HarvestCheck e){
        if(miningSpeed(e.entityPlayer)>0)e.success=true;
    }
}
