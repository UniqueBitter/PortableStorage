// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.*;
import java.nio.charset.Charset;
import net.minecraft.entity.player.*;
import net.minecraft.inventory.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldSavedData;
import net.minecraft.world.storage.MapStorage;

public final class Store extends WorldSavedData {
    final LinkedHashMap<Long,Entry> entries = new LinkedHashMap<Long,Entry>();
    final Map<Key,Entry> index = new HashMap<Key,Entry>();
    final ArrayList<Tab> tabs = new ArrayList<Tab>();
    private final ItemStack[] locks = new ItemStack[36];
    private final int[] lastCounts = new int[36];
    private final int[] refillTargets = new int[36];
    long locked, revision, nextId = 1;
    int nextTab = 1, tab, sort, magnet;
    int godModes, auraRadius = 10, miningMultiplier = 5;
    boolean miningEnabled;
    boolean descending, match, restock = true, craft;
    public Store(String key) { super(key); }

    static Store of(EntityPlayer p) {
        UUID id = UUID.nameUUIDFromBytes(p.func_70005_c_().toLowerCase(Locale.ROOT).getBytes(Charset.forName("UTF-8")));
        String key = "portablewarehouse164_" + id;
        MapStorage map = MinecraftServer.func_71276_C().func_71218_a(0).field_72988_C;
        Store s = (Store)map.func_75742_a(Store.class,key);
        if (s == null) { s = new Store(key); map.func_75745_a(key,s); }
        return s;
    }
    static final class Key {
        final int id, damage;
        final NBTTagCompound tag;
        Key(ItemStack s) { id=s.field_77993_c; damage=s.func_77960_j(); tag=s.func_77978_p(); }
        public int hashCode(){ return (id*31+damage)*31+(tag==null?0:tag.hashCode()); }
        public boolean equals(Object o){
            if (!(o instanceof Key)) return false;
            Key k=(Key)o;
            return id==k.id && damage==k.damage && (tag==null?k.tag==null:tag.equals(k.tag));
        }
    }
    static final class Entry {
        long id,count; int tab;
        final ItemStack item;
        Entry(ItemStack s){item=copy(s,1);}
        String name(){return item.func_82833_r();}
    }
    static final class Tab {
        final int id; String name;
        Tab(int id,String name){this.id=id;this.name=name;}
    }
    static ItemStack copy(ItemStack s,int n){ ItemStack c=s.func_77946_l();c.field_77994_a=n;return c; }
    static boolean same(ItemStack a,ItemStack b){return a!=null && b!=null && a.func_77969_a(b) && ItemStack.func_77970_a(a,b);}
    void dirty(){revision++;func_76185_a();}
    Entry get(ItemStack s){return s==null?null:index.get(new Key(s));}
    Entry add(ItemStack s,int dest){
        if(s==null||s.field_77994_a<=0)return null;
        Entry e=get(s);
        if(e==null){e=new Entry(s);e.id=nextId++;e.tab=Math.max(0,dest);entries.put(e.id,e);index.put(new Key(e.item),e);}
        if(Long.MAX_VALUE-e.count<s.field_77994_a)throw new IllegalStateException("仓库计数溢出");
        e.count+=s.field_77994_a;dirty();return e;
    }
    ItemStack take(Entry e,int want){
        if(e==null||want<=0)return null;
        int n=(int)Math.min(e.count,want);
        if((e.count-=n)==0){entries.remove(e.id);index.remove(new Key(e.item));}
        dirty();return copy(e.item,n);
    }
    boolean locked(int slot) {
        return (locked & (1L << slot)) != 0;
    }

    private void rememberLockedStack(int slot, ItemStack stack, int target) {
        locks[slot] = stack == null ? null : copy(stack, 1);
        lastCounts[slot] = stack == null ? 0 : stack.field_77994_a;
        refillTargets[slot] = target;
        dirty();
    }

    void lock(int slot, ItemStack stack) {
        locked ^= 1L << slot;
        rememberLockedStack(slot, locked(slot) ? stack : null, 0);
    }

    void recordCountCommand(int slot, ItemStack stack) {
        if (locked(slot)) rememberLockedStack(slot, stack, stack.field_77994_a);
    }

    void depositInventorySlot(EntityPlayer player, int slot, int destination) {
        ItemStack[] bag = player.field_71071_by.field_70462_a;
        if (slot < 0 || slot >= bag.length || locked(slot)) return;
        if (add(bag[slot], destination) != null) {
            player.field_71071_by.func_70299_a(slot, null);
            player.field_71071_by.func_70296_d();
        }
    }

    void depositBag(EntityPlayer player) {
        ItemStack[] bag = player.field_71071_by.field_70462_a;
        for (int slot = 0; slot < bag.length; slot++) {
            if (!match || get(bag[slot]) != null) depositInventorySlot(player, slot, 0);
        }
    }

    enum RefillReason { CONSUMPTION, OPEN_OR_CLOSE }

    void refill(EntityPlayer player, RefillReason reason) {
        if (locked == 0) return;
        ItemStack[] bag = player.field_71071_by.field_70462_a;
        boolean enabled = Warehouse.autoRestock && restock;
        boolean changed = false;
        for (int slot = 0; slot < Math.min(bag.length, locks.length); slot++) {
            if (!locked(slot)) continue;
            ItemStack current = bag[slot];
            if (current != null && !same(current, locks[slot])) {
                rememberLockedStack(slot, current, 0);
            }
            ItemStack template = locks[slot];
            if (template == null) continue;

            int count = current == null ? 0 : current.field_77994_a;
            boolean needsRefill = reason == RefillReason.CONSUMPTION ? count < lastCounts[slot] : count > 0;
            if (enabled && needsRefill) {
                int target = Math.min(64, template.func_77976_d());
                if (refillTargets[slot] > 0) target = Math.min(target, refillTargets[slot]);
                if (count < target) {
                    ItemStack more = take(get(template), target - count);
                    if (more != null) {
                        if (current == null) bag[slot] = more;
                        else current.field_77994_a += more.field_77994_a;
                        count = bag[slot].field_77994_a;
                        changed = true;
                    }
                }
            }
            lastCounts[slot] = count;
        }
        if (changed) player.field_71071_by.func_70296_d();
    }
    boolean tabExists(int id){if(id<=0)return id>=-1;for(Tab t:tabs)if(t.id==id)return true;return false;}
    void editTab(int id,String name,int op){
        if(op==0 && tabs.size()<15){tabs.add(new Tab(nextTab++,name));dirty();return;}
        for(int i=0;i<tabs.size();i++)if(tabs.get(i).id==id){
            if(op==1)tabs.get(i).name=name;
            if(op==2){tabs.remove(i);if(tab==id)tab=0;for(Entry e:entries.values())if(e.tab==id)e.tab=0;}
            if(op==3){try{int at=Math.max(0,Math.min(tabs.size()-1,Integer.parseInt(name)-1));Tab t=tabs.remove(i);tabs.add(at,t);}catch(NumberFormatException ignored){}}
            dirty();return;
        }
    }
    List<Entry> view(String query){
        List<Entry> rows=new ArrayList<Entry>();
        for(Entry e:entries.values())if((tab==0 || (tab==-1?e.tab==0:e.tab==tab)) && Search.matches(e.item,query))rows.add(e);
        Collections.sort(rows,new Comparator<Entry>(){public int compare(Entry a,Entry b){
            int c=sort==0?a.name().compareToIgnoreCase(b.name()):sort==1?Long.compare(a.count,b.count):
                  sort==2?Integer.compare(a.item.field_77993_c,b.item.field_77993_c):Long.compare(a.id,b.id);
            if(c==0)c=Long.compare(a.id,b.id);return descending?-c:c;
        }});return rows;
    }
    @Override public void func_76187_b(NBTTagCompound r){
        r.func_74768_a("GodModes",godModes);
        r.func_74768_a("AuraRadius",auraRadius);
        r.func_74768_a("MiningMultiplier",miningMultiplier);
        r.func_74757_a("MiningEnabled",miningEnabled);
        NBTTagList rows=new NBTTagList(), groups=new NBTTagList(), savedLocks=new NBTTagList();
        for(Entry e:entries.values()){
            NBTTagCompound n=e.item.func_77955_b(new NBTTagCompound());n.func_74772_a("Amount",e.count);
            n.func_74772_a("Row",e.id);n.func_74768_a("Group",e.tab);rows.func_74742_a(n);
        }
        for(Tab t:tabs){NBTTagCompound n=new NBTTagCompound();n.func_74768_a("Id",t.id);n.func_74778_a("Name",t.name);groups.func_74742_a(n);}
        for(int i=0;i<36;i++)if(locks[i]!=null){
            NBTTagCompound n=locks[i].func_77955_b(new NBTTagCompound());
            n.func_74768_a("Index",i);
            if(refillTargets[i]>0)n.func_74768_a("RefillTarget",refillTargets[i]);
            savedLocks.func_74742_a(n);
        }
        r.func_74782_a("Entries",rows);r.func_74782_a("Groups",groups);r.func_74782_a("Templates",savedLocks);
        r.func_74772_a("Locked",locked);r.func_74772_a("NextRow",nextId);r.func_74768_a("NextTab",nextTab);
        r.func_74768_a("Tab",tab);r.func_74768_a("Sort",sort);r.func_74768_a("Magnet",magnet);
        r.func_74757_a("Desc",descending);r.func_74757_a("Match",match);r.func_74757_a("NoRestock",!restock);r.func_74757_a("Craft",craft);
    }
    @Override public void func_76184_a(NBTTagCompound r){
        godModes=r.func_74762_e("GodModes") & Abilities.ALL;
        if(r.func_74764_b("AuraRadius"))auraRadius=Math.max(1,Math.min(128,r.func_74762_e("AuraRadius")));
        if(r.func_74764_b("MiningMultiplier"))miningMultiplier=Math.max(1,Math.min(10000,r.func_74762_e("MiningMultiplier")));
        miningEnabled=r.func_74767_n("MiningEnabled");
        NBTTagList rows=r.func_74761_m("Entries");
        for(int i=0;i<rows.func_74745_c();i++){
            NBTTagCompound n=(NBTTagCompound)rows.func_74743_b(i);ItemStack s=ItemStack.func_77949_a(n);if(s==null)continue;
            if(!n.func_74764_b("Amount")){add(s,0);continue;} // Migrate v1.0 pages as ordinary stacks.
            Entry e=new Entry(s);e.id=n.func_74763_f("Row");e.count=n.func_74763_f("Amount");e.tab=n.func_74762_e("Group");
            if(e.count>0){entries.put(e.id,e);index.put(new Key(e.item),e);nextId=Math.max(nextId,e.id+1);}
        }
        NBTTagList groups=r.func_74761_m("Groups");for(int i=0;i<groups.func_74745_c();i++){NBTTagCompound n=(NBTTagCompound)groups.func_74743_b(i);tabs.add(new Tab(n.func_74762_e("Id"),n.func_74779_i("Name")));}
        NBTTagList ls=r.func_74761_m("Templates");for(int i=0;i<ls.func_74745_c();i++){
            NBTTagCompound n=(NBTTagCompound)ls.func_74743_b(i);
            int k=n.func_74762_e("Index");
            if(k>=0&&k<36){
                locks[k]=ItemStack.func_77949_a(n);
                refillTargets[k]=Math.max(0,Math.min(127,n.func_74762_e("RefillTarget")));
            }
        }
        locked=r.func_74763_f("Locked");nextId=Math.max(nextId,r.func_74763_f("NextRow"));nextTab=Math.max(1,r.func_74762_e("NextTab"));
        tab=r.func_74762_e("Tab");sort=r.func_74762_e("Sort");magnet=r.func_74762_e("Magnet");
        descending=r.func_74767_n("Desc");match=r.func_74767_n("Match");restock=!r.func_74767_n("NoRestock");craft=r.func_74767_n("Craft");
    }
}
