// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import cpw.mods.fml.common.network.*;
import net.minecraft.entity.player.*;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;

public final class Trade {
    static final String TYPE="noppes.common.containers.ContainerNPCTrader";
    private static Method compare;
    static boolean matches(ItemStack a,ItemStack b){
        if(a==null||b==null)return false;
        try{if(compare==null)compare=Class.forName("noppes.util.NoppesUtilPlayer").getMethod("compareItems",ItemStack.class,ItemStack.class,boolean.class);
            return Boolean.TRUE.equals(compare.invoke(null,a,b,false));
        }catch(ReflectiveOperationException e){throw new IllegalStateException("无法识别 CustomNPCs 交易物品",e);}
    }
    static ItemStack price(Object container,int slot){
        try{Object role=container.getClass().getField("role").get(container);
            Object currency=role.getClass().getField("inventoryCurrency").get(role);
            return (ItemStack)((Map)currency.getClass().getField("items").get(currency)).get(slot);
        }catch(ReflectiveOperationException e){throw new IllegalStateException("无法读取 CustomNPCs 交易价格",e);}
    }
    static long bag(EntityPlayer p,ItemStack cost){long n=0;for(ItemStack s:p.field_71071_by.field_70462_a)if(matches(s,cost))n+=s.field_77994_a;return n;}
    static long saved(Store s,ItemStack cost){long n=0;for(Store.Entry e:s.entries.values())if(matches(e.item,cost))n+=Math.min(Long.MAX_VALUE-n,e.count);return n;}
    static void pay(EntityPlayer p,Store store,ItemStack cost){
        int left=cost.field_77994_a;
        ItemStack[] inv=p.field_71071_by.field_70462_a;
        for(int i=0;i<inv.length&&left>0;i++)if(matches(inv[i],cost)){
            int n=Math.min(left,inv[i].field_77994_a);left-=n;inv[i].field_77994_a-=n;if(inv[i].field_77994_a==0)inv[i]=null;
        }
        for(Store.Entry e:new ArrayList<Store.Entry>(store.entries.values()))if(left>0&&matches(e.item,cost)){ItemStack n=store.take(e,left);left-=n.field_77994_a;}
        p.field_71071_by.func_70296_d();
    }
    public static boolean supplement(Object rawCost,Object who){
        if(!(who instanceof EntityPlayerMP)||!(rawCost instanceof ItemStack))return false;
        EntityPlayerMP p=(EntityPlayerMP)who;ItemStack cost=(ItemStack)rawCost;int need=cost.field_77994_a;
        long have=bag(p,cost);if(need<=0||have>=need)return false;
        Store s=Store.of(p);if(saved(s,cost)<need-have)return false;
        pay(p,s,cost);return true;
    }
    public static boolean shift(Object obj,Object who,int slot){
        if(!(who instanceof EntityPlayerMP)||slot<0||slot>=18)return false;
        EntityPlayerMP p=(EntityPlayerMP)who;Container c=(Container)obj;if(p.field_71070_bA!=c)return false;
        ItemStack cost=price(c,slot),product=c.func_75139_a(slot).func_75211_c();if(cost==null||product==null||cost.field_77994_a<1||product.field_77994_a<1)return false;
        Store s=Store.of(p);long reserve=saved(s,cost);if(reserve==0)return false;
        long inBag=bag(p,cost);long budget=Math.min(Long.MAX_VALUE-inBag,reserve)+inBag;
        for(int i=0;i<64&&budget>=cost.field_77994_a&&InventoryOps.room(p,product)>=product.field_77994_a;i++){
            pay(p,s,cost);budget-=cost.field_77994_a;ItemStack result=product.func_77946_l();p.field_71071_by.func_70441_a(result);
            if(result.field_77994_a>0)s.add(result,0);
        }
        c.func_75142_b();return true;
    }
    static final WeakHashMap<EntityPlayerMP,String> last=new WeakHashMap<EntityPlayerMP,String>();
    static void update(EntityPlayerMP p){
        Container c=p.field_71070_bA;
        if(!TYPE.equals(c.getClass().getName())){last.remove(p);return;}
        long[] amounts=new long[18];Store store=Store.of(p);
        for(int i=0;i<18;i++){ItemStack cost=price(c,i);if(cost!=null)amounts[i]=bag(p,cost)+saved(store,cost);}
        String key=c.field_75152_c+Arrays.toString(amounts);if(key.equals(last.get(p)))return;last.put(p,key);
        try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeByte(Wire.TRADE);out.writeInt(c.field_75152_c);
            for(long v:amounts)out.writeLong(v);
            PacketDispatcher.sendPacketToPlayer(PacketDispatcher.getPacket(Wire.CHANNEL,bytes.toByteArray()),(Player)p);
        }catch(IOException e){throw new IllegalStateException(e);}
    }
}
