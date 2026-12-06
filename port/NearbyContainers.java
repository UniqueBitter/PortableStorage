// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.Locale;
import net.minecraft.block.Block;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.EntityList;
import net.minecraft.entity.item.EntityMinecartContainer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;

public final class NearbyContainers {
    public static int collect(EntityPlayerMP p, String[] args) {
        if (!LocalFlight.isOwner(p)) throw new WrongUsageException("仅单人存档房主可收取周围容器");
        int radius = 32;
        try {
            if (args.length != 0) radius = Integer.parseInt(args[0]);
        } catch (NumberFormatException e) { throw usage(); }
        if (radius < 1 || radius > 256 || args.length > 2) throw usage();
        String filter = args.length == 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        int moved = 0;
        for (Object obj : p.field_70170_p.field_73009_h.toArray()) {
            if (!(obj instanceof IInventory)) continue;
            TileEntity tile = (TileEntity)obj;
            if (tile.func_70320_p() || p.func_70092_e(tile.field_70329_l + .5, tile.field_70330_m + .5, tile.field_70327_n + .5) > radius * radius) continue;
            String id = tile.func_70311_o().func_71917_a() + " " + tile.getClass().getSimpleName();
            if (id.toLowerCase(Locale.ROOT).contains(filter))
                moved += drain(p, (IInventory)obj);
        }
        for (Object obj : p.field_70170_p.field_72996_f.toArray()) {
            if (!(obj instanceof EntityMinecartContainer)) continue;
            EntityMinecartContainer cart = (EntityMinecartContainer)obj;
            String id = EntityList.func_75621_b(cart);
            if (!cart.field_70128_L && p.func_70068_e(cart) <= radius * radius
                    && (filter.isEmpty() || id != null && id.toLowerCase(Locale.ROOT).contains(filter)))
                moved += drain(p, cart);
        }
        return moved;
    }

    private static WrongUsageException usage() { return new WrongUsageException("/vacuum [1–256] [容器类型]"); }

    private static int drain(EntityPlayerMP p, IInventory inv) {
        int moved = 0;
        for (int slot = 0; slot < inv.func_70302_i_(); slot++) {
            ItemStack stack = inv.func_70301_a(slot);
            if (stack == null || !accessible(inv, slot, stack)) continue;
            if (Store.of(p).add(stack, 0) != null) {
                inv.func_70299_a(slot, null);
                moved++;
            }
        }
        if (moved > 0) inv.func_70296_d();
        return moved;
    }

    private static boolean accessible(IInventory inv, int slot, ItemStack stack) {
        if (!(inv instanceof ISidedInventory)) return true;
        ISidedInventory sided = (ISidedInventory)inv;
        for (int side = 0; side < 6; side++) {
            for (int exposed : sided.func_94128_d(side))
                if (slot == exposed && sided.func_102008_b(slot, stack, side)) return true;
        }
        return false;
    }
}
