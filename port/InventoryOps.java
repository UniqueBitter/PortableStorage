// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.util.*;
import cpw.mods.fml.common.*;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.item.EntityXPOrb;
import net.minecraft.entity.Entity;
import net.minecraft.command.IEntitySelector;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.block.Block;
import net.minecraft.world.World;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;

public class InventoryOps implements ITickHandler {
    private static final Set<EntityItem> npcLoot=Collections.newSetFromMap(new WeakHashMap<EntityItem,Boolean>());
    private static final IEntitySelector MAGNET_TARGETS=new IEntitySelector(){
        public boolean func_82704_a(Entity entity){return entity instanceof EntityItem||entity instanceof EntityXPOrb;}
    };
    public static void markNpcLoot(Object obj){
        EntityItem item=(EntityItem)obj;
        if(!item.field_70170_p.field_72995_K)npcLoot.add(item);
    }
    private static boolean ready(EntityItem item){
        int delay=item.field_70293_c;
        if(delay==0)return true;
        if(delay<0||delay>40||item.field_70292_b<0)return false;
        long initialDelay=(long)item.field_70292_b+delay;
        return initialDelay<=10 || initialDelay<=40&&npcLoot.contains(item);
    }
    static int room(EntityPlayer p,ItemStack s){
        int space=0,limit=Math.min(s.func_77976_d(),64);
        for(ItemStack slot:p.field_71071_by.field_70462_a){
            if(slot==null)space+=limit;
            else if(Store.same(slot,s))space+=Math.max(0,limit-slot.field_77994_a);
        }
        return space;
    }
    public EnumSet<TickType> ticks(){return EnumSet.of(TickType.PLAYER);}
    public String getLabel(){return "PortableWarehouse";}
    public void tickStart(EnumSet<TickType> t,Object... data){}
    public void tickEnd(EnumSet<TickType> t,Object... data){
        if(!(data[0] instanceof EntityPlayerMP))return;
        EntityPlayerMP p=(EntityPlayerMP)data[0];LocalFlight.update(p);ChestSnapshot.tick(p);if(p.field_70128_L)return;
        Store s=Store.of(p);
        Abilities.tick(p,s);
        if(p.field_70173_aa%4==0 && s.locked!=0 && Warehouse.autoRestock && s.restock && p.field_71070_bA==p.field_71069_bz)s.refill(p, Store.RefillReason.CONSUMPTION);
        if(p.field_70173_aa%12==0)Trade.update(p);
        if(s.magnet==0)return;
        int radius=Warehouse.radius;
        List targets=p.field_70170_p.func_94576_a(p,p.field_70121_D.func_72314_b(radius,radius,radius),MAGNET_TARGETS);
        for(Object obj:targets){
            Entity target=(Entity)obj;
            if(target.field_70128_L||p.func_70068_e(target)>radius*radius)continue;
            if(target instanceof EntityXPOrb){
                EntityXPOrb orb=(EntityXPOrb)target;
                if(orb.field_70532_c!=0||p.field_71090_bL>2)continue;
                int cooldown=p.field_71090_bL;
                p.field_71090_bL=0;
                try{orb.func_70100_b_(p);}finally{p.field_71090_bL=Math.max(cooldown,p.field_71090_bL);}
                continue;
            }
            EntityItem entity=(EntityItem)target;
            if(entity.func_85032_ar()||!ready(entity))continue;
            ItemStack st=entity.func_92059_d();if(st==null||st.field_77994_a<=0)continue;
            // Let quest and protection mods handle the same pickup event as an ordinary pickup.
            EntityItemPickupEvent event=new EntityItemPickupEvent(p,entity);
            if(MinecraftForge.EVENT_BUS.post(event)||event.getResult()==net.minecraftforge.event.Event.Result.DENY||entity.field_70128_L)continue;
            st=entity.func_92059_d();if(st==null||st.field_77994_a<=0)continue;
            int before=st.field_77994_a;
            ItemStack picked=st.func_77946_l();
            if(s.magnet==1)p.field_71071_by.func_70441_a(picked);
            if(picked.field_77994_a>0)s.add(picked,0);
            cpw.mods.fml.common.registry.GameRegistry.onPickupNotification(p,entity);
            p.func_71001_a(entity,before);entity.func_70106_y();
        }
    }
    static void pick(EntityPlayerMP p,int x,int y,int z){
        World w=p.field_70170_p;
        if(p.func_70092_e(x+0.5,y+0.5,z+0.5)>64 || !w.func_72899_e(x,y,z))return;
        int block=w.func_72798_a(x,y,z);if(block<=0)return;
        Block b=Block.field_71973_m[block];if(b==null)return;
        ItemStack sample;
        try {
            // This method is added by legacy Forge's binary patch at boot.
            sample=(ItemStack)Block.class.getMethod("getPickBlock",net.minecraft.util.MovingObjectPosition.class,World.class,
                int.class,int.class,int.class).invoke(b,new net.minecraft.util.MovingObjectPosition(x,y,z,1,p.func_70040_Z()),w,x,y,z);
        } catch(ReflectiveOperationException ex){return;}
        if(sample==null)return;
        ItemStack[] bag=p.field_71071_by.field_70462_a;
        for(ItemStack st:bag)if(Store.same(st,sample))return;
        Store store=Store.of(p);ItemStack got=store.take(store.get(sample),sample.func_77976_d());if(got==null)return;
        int slot=p.field_71071_by.field_70461_c;
        for(int i=0;i<9;i++)if(bag[i]==null){slot=i;break;}
        if(bag[slot]!=null)store.add(bag[slot],0);bag[slot]=got;p.field_71071_by.field_70461_c=slot;
        p.field_71135_a.func_72567_b(new net.minecraft.network.packet.Packet16BlockItemSwitch(slot));p.field_71070_bA.func_75142_b();
    }
}
