// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.util.*;
import java.lang.reflect.Field;
import net.minecraft.inventory.*;
import net.minecraft.item.*;
import net.minecraft.item.crafting.*;
import net.minecraftforge.oredict.*;

final class Recipes {
    private static Object field(Object owner,String name)throws ReflectiveOperationException{
        Field f=owner.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(owner);
    }
    private static Object[] pattern(IRecipe recipe)throws ReflectiveOperationException{
        Object[] raw;int width;
        if(recipe.getClass()==ShapedRecipes.class){raw=(ItemStack[])field(recipe,"field_77574_d");width=(Integer)field(recipe,"field_77576_b");}
        else if(recipe.getClass()==ShapelessRecipes.class){raw=((List)field(recipe,"field_77579_b")).toArray();width=3;}
        else if(recipe.getClass()==ShapedOreRecipe.class){raw=((ShapedOreRecipe)recipe).getInput();width=(Integer)field(recipe,"width");}
        else if(recipe.getClass()==ShapelessOreRecipe.class){raw=((ShapelessOreRecipe)recipe).getInput().toArray();width=3;}
        else return null;
        if(width<1||width>3||raw.length>width*3)return null;
        Object[] grid=new Object[9];
        for(int i=0;i<raw.length;i++)grid[i/width*3+i%width]=raw[i];
        return grid;
    }
    private static boolean accepts(Object need,ItemStack item){
        if(need instanceof List){for(Object option:(List)need)if(accepts(option,item))return true;return false;}
        if(!(need instanceof ItemStack))return false;
        ItemStack s=(ItemStack)need;
        return s.field_77993_c==item.field_77993_c&&(s.func_77960_j()==32767||s.func_77960_j()==item.func_77960_j())
            && (!s.func_77942_o()||ItemStack.func_77970_a(s,item));
    }
    static final class Supply{
        final ItemStack item;long count;
        Supply(ItemStack item){this.item=item;}
    }
    private static void add(Map<Store.Key,Supply> pool,ItemStack s,long amount){
        if(s==null)return;Store.Key k=new Store.Key(s);Supply v=pool.get(k);if(v==null){v=new Supply(s);pool.put(k,v);}v.count+=Math.min(Long.MAX_VALUE-v.count,amount);
    }
    private static boolean choose(List<Supply>[] choices,int[] order,int at,int copies,Supply[] selected){
        if(at==order.length)return true;int slot=order[at];
        if(choices[slot]==null)return choose(choices,order,at+1,copies,selected);
        for(Supply v:choices[slot]){
            if(v.count<copies||v.item.func_77976_d()<copies)continue;
            v.count-=copies;selected[slot]=v;
            boolean ok=choose(choices,order,at+1,copies,selected);
            v.count+=copies;if(ok)return true;
        }
        selected[slot]=null;return false;
    }
    static void fill(Terminal t,boolean bulk){
        if(!t.crafting)return;
        ItemStack target=t.owner.field_71071_by.func_70445_o();
        if(target==null&&t.query.isEmpty()){Warehouse.say(t.owner,"先搜索成品名称或物品 ID，也可以用光标上的成品选配方。");return;}
        Map<Store.Key,Supply> pool=new LinkedHashMap<Store.Key,Supply>();
        for(Store.Entry e:t.store.entries.values())add(pool,e.item,e.count);
        for(int i=0;i<9;i++){ItemStack s=t.matrix.func_70301_a(i);if(s!=null)add(pool,s,s.field_77994_a);}
        ItemStack[] bag=t.owner.field_71071_by.field_70462_a;
        for(int i=0;i<bag.length;i++)if(!t.store.locked(i)&&bag[i]!=null)add(pool,bag[i],bag[i].field_77994_a);
        for(Object r:CraftingManager.func_77594_a().func_77592_b()){
            IRecipe recipe=(IRecipe)r;ItemStack out=recipe.func_77571_b();
            if(out==null || !(target==null?Search.matches(out,t.query):Store.same(target,out)))continue;
            Object[] pat;
            try{pat=pattern(recipe);}catch(ReflectiveOperationException unsupported){continue;}
            if(pat==null)continue;
            List<Supply>[] choices=new List[9];int[] order={0,1,2,3,4,5,6,7,8};
            boolean possible=true;
            for(int i=0;i<9;i++)if(pat[i]!=null){choices[i]=new ArrayList<Supply>();for(Supply v:pool.values())if(accepts(pat[i],v.item))choices[i].add(v);if(choices[i].isEmpty()){possible=false;break;}}
            if(!possible)continue;
            for(int i=0;i<8;i++)for(int j=i+1;j<9;j++){
                int a=order[i],b=order[j];if(choices[b]!=null&&(choices[a]==null||choices[b].size()<choices[a].size())){order[i]=b;order[j]=a;}}
            Supply[] selection=new Supply[9];
            int n=1;if(!choose(choices,order,0,1,selection))continue;
            if(bulk){int hi=64;while(n<hi){int mid=(n+hi+1)/2;if(choose(choices,order,0,mid,selection))n=mid;else hi=mid-1;}choose(choices,order,0,n,selection);}
            for(int i=0;i<9;i++){ItemStack old=t.matrix.func_70304_b(i);if(old!=null)t.store.add(old,0);}
            for(int i=0;i<9;i++)if(selection[i]!=null){
                ItemStack sample=selection[i].item;ItemStack stored=t.store.take(t.store.get(sample),n);
                int left=n-(stored==null?0:stored.field_77994_a);
                for(int b=0;b<bag.length&&left>0;b++)if(!t.store.locked(b)&&Store.same(bag[b],sample)){
                    int moved=Math.min(left,bag[b].field_77994_a);bag[b].field_77994_a-=moved;left-=moved;if(bag[b].field_77994_a==0)bag[b]=null;
                }
                t.matrix.func_70299_a(i,Store.copy(sample,n-left));
            }
            t.func_75130_a(t.matrix);return;
        }
        Warehouse.say(t.owner,"没有找到材料足够的普通或矿物词典配方。");
    }
}
