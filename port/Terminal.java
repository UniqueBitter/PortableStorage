// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.util.*;
import net.minecraft.entity.player.*;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.item.crafting.CraftingManager;

public final class Terminal extends Container {
    static final int ROWS=54, BAG=54, RESULT=90, MATRIX=91;
    final EntityPlayer owner;
    final Store store;
    final InventoryBasic display=new InventoryBasic("仓库",true,ROWS);
    final InventoryCrafting matrix=new InventoryCrafting(this,3,3);
    final InventoryCraftResult result=new InventoryCraftResult();
    final long[] ids=new long[ROWS],counts=new long[ROWS];
    long[] dragRows;
    final boolean crafting;
    String query="";
    int rowOffset, total;
    int maxRow(){return Math.max(0,(int)((total+8L)/9)-6);}
    long seen=-1;
    Terminal(EntityPlayer p,boolean craft){
        owner=p;store=p instanceof EntityPlayerMP?Store.of(p):null;crafting=craft;
        for(int i=0;i<ROWS;i++)func_75146_a(new Slot(display,i,8+(i%9)*18,18+(i/9)*18){
            public boolean func_75214_a(ItemStack s){return false;}
            public boolean func_82869_a(EntityPlayer p){return false;}
        });
        for(int i=0;i<36;i++){int slot=bagSlot(i);func_75146_a(new Slot(p.field_71071_by,slot,8+(i%9)*18,i<27?139+i/9*18:197));}
        if(craft){
            func_75146_a(new SlotCrafting(p,matrix,result,0,211,99){
                @Override public void func_82870_a(EntityPlayer user,ItemStack made){
                    ItemStack[] ingredients=new ItemStack[9];
                    for(int i=0;i<9;i++)ingredients[i]=matrix.func_70301_a(i)==null?null:Store.copy(matrix.func_70301_a(i),1);
                    super.func_82870_a(user,made);
                    if(store!=null)for(int i=0;i<9;i++)if(matrix.func_70301_a(i)==null&&ingredients[i]!=null){
                        ItemStack refill=store.take(store.get(ingredients[i]),1);if(refill!=null)matrix.func_70299_a(i,refill);
                    }
                }
            });
            for(int i=0;i<9;i++)func_75146_a(new Slot(matrix,i,193+i%3*18,27+i/3*18));
        }
        if(store!=null)store.refill(p, Store.RefillReason.OPEN_OR_CLOSE);
    }
    static int bagSlot(int idx){return idx<27?idx+9:idx-27;}
    public boolean func_75145_c(EntityPlayer p){return p==owner;}
    public boolean func_94531_b(Slot s){return s.field_75224_c!=display&&super.func_94531_b(s);}
    public boolean func_94530_a(ItemStack st,Slot s){return s.field_75224_c!=display&&s.field_75224_c!=result&&super.func_94530_a(st,s);}
    public ItemStack func_75144_a(int i,int b,int mode,EntityPlayer p){
        if(i>=0&&i<ROWS)return null;
        if(i==RESULT&&crafting&&mode==1){
            if(store==null)return null;
            ItemStack first=result.func_70301_a(0);
            for(int n=0;n<2304 && Store.same(first,result.func_70301_a(0));n++)
                if(func_82846_b(p,i)==null)break;
            return null;
        }
        return super.func_75144_a(i,b,mode,p);
    }
    public ItemStack func_82846_b(EntityPlayer p,int slot){
        if(store==null||slot<BAG||slot>=field_75151_b.size())return null;
        Slot s=func_75139_a(slot);ItemStack item=s.func_75211_c();if(item==null)return null;
        if(slot==RESULT && crafting){
            // Merge only complete recipe outputs so the input grid is charged once per craft.
            ItemStack probe=item.func_77946_l();
            if(InventoryOps.room(p,probe)<probe.field_77994_a)return null;
            if(!p.field_71071_by.func_70441_a(probe)||probe.field_77994_a!=0)return null;
            ItemStack made=s.func_75209_a(item.field_77994_a);s.func_82870_a(p,made);
            return made;
        }
        if (slot < RESULT) {
            store.depositInventorySlot(p, bagSlot(slot - BAG), store.tab);
        } else if (store.add(item, store.tab) != null) {
            s.func_75215_d(null);
        }
        return null;
    }
    public void func_75130_a(IInventory changed){
        if(crafting && result!=null)result.func_70299_a(0,CraftingManager.func_77594_a().func_82787_a(matrix,owner.field_70170_p));
    }
    public void func_75134_a(EntityPlayer p){
        if(store!=null){for(int i=0;i<9;i++){ItemStack s=matrix.func_70304_b(i);if(s!=null)store.add(s,0);}store.refill(p, Store.RefillReason.OPEN_OR_CLOSE);}
        super.func_75134_a(p);
    }
    public void func_75142_b(){
        boolean update=store!=null && seen!=store.revision && owner.field_71070_bA==this;
        if(update){
            List<Store.Entry> list=store.view(query);total=list.size();rowOffset=Math.max(0,Math.min(rowOffset,maxRow()));
            for(int i=0;i<ROWS;i++){
                int n=rowOffset*9+i;
                Store.Entry e=dragRows==null?(n<list.size()?list.get(n):null):store.entries.get(dragRows[i]);
                ids[i]=e==null?0:e.id;counts[i]=e==null?0:e.count;
                display.func_70299_a(i,e==null?null:Store.copy(e.item,1));
            }
            seen=store.revision;
        }
        super.func_75142_b();
        if(update){
            EntityPlayerMP player=(EntityPlayerMP)owner;
            // Vanilla suppresses slot deltas during an accepted predicted click. The storage exists only server-side.
            if(player.field_71137_h)player.func_71120_a(this);
            Wire.sync(player,this);
        }
    }
    void select(long id,int action){
        EntityPlayerMP p=(EntityPlayerMP)owner;
        ItemStack hand=p.field_71071_by.func_70445_o();
        if(hand!=null && action!=Wire.BAG_TAKE){store.add(hand,store.tab);p.field_71071_by.func_70437_b(null);}
        else {
            boolean visible=false;for(long row:ids)if(row==id&&id!=0){visible=true;break;}
            if(!visible)return;
            Store.Entry e=store.entries.get(id);if(e==null)return;
            if(action==Wire.BAG_TAKE){
                int n=Math.min(e.item.func_77976_d(),InventoryOps.room(p,e.item));
                ItemStack take=store.take(e,n);if(take!=null){p.field_71071_by.func_70441_a(take);if(take.field_77994_a>0)store.add(take,e.tab);}
            }else p.field_71071_by.func_70437_b(store.take(e,action==Wire.ONE?1:e.item.func_77976_d()));
        }
        p.func_71113_k();
    }
}
