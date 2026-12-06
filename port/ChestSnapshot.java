// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.*;

public final class ChestSnapshot {
    private static volatile MinecraftServer requested;
    private static volatile int radius;
    private static volatile Set<Long> items = Collections.emptySet();
    private static volatile int field_71093_bK;
    public static void request(MinecraftServer server, int range) {
        if (requested != server) items = Collections.emptySet();
        radius = range;
        requested = server;
    }
    public static long key(int x, int y, int z) {
        return ((long)(x & 0x3ffffff) << 38) | ((long)(z & 0x3ffffff) << 12) | (y & 4095);
    }
    public static boolean contains(int dim, int x, int y, int z) {
        return dim == field_71093_bK && items.contains(key(x, y, z));
    }
    public static boolean filled(IInventory inv) {
        for (int i=0; i<inv.func_70302_i_(); i++) if (inv.func_70301_a(i) != null) return true;
        return false;
    }
    public static void tick(EntityPlayerMP p) {
        if (requested == null || requested != p.field_71133_b || !LocalFlight.isOwner(p) || p.field_70173_aa % 5 != 0) return;
        Set<Long> found = new HashSet<Long>();
        boolean ender = filled(p.func_71005_bN());
        int range = radius + 2;
        for (Object o : p.field_70170_p.field_73009_h) {
            if (!(o instanceof TileEntityChest) && !(o instanceof TileEntityEnderChest)) continue;
            TileEntity t = (TileEntity)o;
            if (!t.func_70320_p() && p.func_70092_e(t.field_70329_l+.5,t.field_70330_m+.5,t.field_70327_n+.5) <= range*range
                    && (o instanceof TileEntityEnderChest ? ender : filled((IInventory)o)))
                found.add(key(t.field_70329_l,t.field_70330_m,t.field_70327_n));
        }
        field_71093_bK = p.field_71093_bK;
        items = found;
    }
}
