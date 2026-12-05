// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import net.minecraft.util.DamageSource;

public final class NpcDrops {
    public interface Inventory {
        void dropStuff(boolean playerHit);
    }

    private static final ThreadLocal<Inventory> luckyInventory=new ThreadLocal<Inventory>();

    // Scope the bonus to this death, including when a scripted drop triggers a second death.
    public static void drop(Inventory inventory,boolean playerHit,Object source){
        Inventory previous=luckyInventory.get();
        try{
            if(source instanceof DamageSource && Abilities.luckyKill((DamageSource)source))luckyInventory.set(inventory);
            else luckyInventory.remove();
            inventory.dropStuff(playerHit);
        }finally{
            if(previous==null)luckyInventory.remove();
            else luckyInventory.set(previous);
        }
    }

    public static int chance(int original,Inventory inventory){
        return original>0 && luckyInventory.get()==inventory ? 100 : original;
    }
}
