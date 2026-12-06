// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import java.util.*;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tileentity.*;

public final class ChestSnapshot {
    private static volatile MinecraftServer requested;
    private static volatile int radius;
    private static volatile Set<Long> items = Collections.emptySet();
    private static volatile int dimension;
    public static void request(MinecraftServer server, int range) {
        if (requested != server) items = Collections.emptySet();
        radius = range;
        requested = server;
    }
    public static long key(int x, int y, int z) {
        return ((long)(x & 0x3ffffff) << 38) | ((long)(z & 0x3ffffff) << 12) | (y & 4095);
    }
    public static boolean contains(int dim, int x, int y, int z) {
        return dim == dimension && items.contains(key(x, y, z));
    }
    public static boolean filled(IInventory inv) {
        for (int i=0; i<inv.getSizeInventory(); i++) if (inv.getStackInSlot(i) != null) return true;
        return false;
    }
    public static void tick(EntityPlayerMP p) {
        if (requested == null || requested != p.mcServer || !LocalFlight.isOwner(p) || p.ticksExisted % 5 != 0) return;
        Set<Long> found = new HashSet<Long>();
        boolean ender = filled(p.getInventoryEnderChest());
        int range = radius + 2;
        for (Object o : p.worldObj.loadedTileEntityList) {
            if (!(o instanceof TileEntityChest) && !(o instanceof TileEntityEnderChest)) continue;
            TileEntity t = (TileEntity)o;
            if (!t.isInvalid() && p.getDistanceSq(t.xCoord+.5,t.yCoord+.5,t.zCoord+.5) <= range*range
                    && (o instanceof TileEntityEnderChest ? ender : filled((IInventory)o)))
                found.add(key(t.xCoord,t.yCoord,t.zCoord));
        }
        dimension = p.dimension;
        items = found;
    }
}
