// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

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
        for (Object obj : p.worldObj.loadedTileEntityList.toArray()) {
            if (!(obj instanceof IInventory)) continue;
            TileEntity tile = (TileEntity)obj;
            if (tile.isInvalid() || p.getDistanceSq(tile.xCoord + .5, tile.yCoord + .5, tile.zCoord + .5) > radius * radius) continue;
            String id = String.valueOf(Block.blockRegistry.getNameForObject(tile.getBlockType()));
            if (id.toLowerCase(Locale.ROOT).contains(filter))
                moved += drain(p, (IInventory)obj);
        }
        for (Object obj : p.worldObj.loadedEntityList.toArray()) {
            if (!(obj instanceof EntityMinecartContainer)) continue;
            EntityMinecartContainer cart = (EntityMinecartContainer)obj;
            String id = EntityList.getEntityString(cart);
            if (!cart.isDead && p.getDistanceSqToEntity(cart) <= radius * radius
                    && (filter.isEmpty() || id != null && id.toLowerCase(Locale.ROOT).contains(filter)))
                moved += drain(p, cart);
        }
        return moved;
    }

    private static WrongUsageException usage() { return new WrongUsageException("/vacuum [1–256] [容器类型]"); }

    private static int drain(EntityPlayerMP p, IInventory inv) {
        int moved = 0;
        for (int slot = 0; slot < inv.getSizeInventory(); slot++) {
            ItemStack stack = inv.getStackInSlot(slot);
            if (stack == null || !accessible(inv, slot, stack)) continue;
            if (StorageService.deposit(p, StorageProvider.dao(), StorageProvider.keyFor(p), ltd.mc233.item.ItemStackCodec.encode(stack, p))) {
                inv.setInventorySlotContents(slot, null);
                moved++;
            }
        }
        if (moved > 0) inv.markDirty();
        return moved;
    }

    private static boolean accessible(IInventory inv, int slot, ItemStack stack) {
        if (!(inv instanceof ISidedInventory)) return true;
        ISidedInventory sided = (ISidedInventory)inv;
        for (int side = 0; side < 6; side++) {
            for (int exposed : sided.getAccessibleSlotsFromSide(side))
                if (slot == exposed && sided.canExtractItem(slot, stack, side)) return true;
        }
        return false;
    }
}
