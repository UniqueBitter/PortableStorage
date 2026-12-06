// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import java.lang.ref.WeakReference;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

public final class LocalFlight {
    private static volatile WeakReference<EntityPlayerMP> owner = new WeakReference<EntityPlayerMP>(null);
    private static EntityPlayerMP passing;
    private static int dimension;
    private static double x, y, z;
    private static boolean safe;

    public static boolean isOwner(EntityPlayer player) {
        MinecraftServer server = MinecraftServer.getServer();
        return server != null && server.isSinglePlayer() && player.getCommandSenderName().equals(server.getServerOwner());
    }

    public static boolean toggle(EntityPlayerMP player, String[] args) {
        if (!isOwner(player)) throw new WrongUsageException("仅单人存档房主可使用飞行穿墙");
        boolean on = owner.get() != player;
        if (args.length == 1 && "on".equalsIgnoreCase(args[0])) on = true;
        else if (args.length == 1 && "off".equalsIgnoreCase(args[0])) on = false;
        else if (args.length > 0) throw new WrongUsageException("/fly noclip [on|off]");
        owner = new WeakReference<EntityPlayerMP>(on ? player : null);
        update(player);
        return on;
    }

    private static boolean flying(EntityPlayer p) {
        return p.capabilities.allowFlying && p.capabilities.isFlying && p.isEntityAlive()
            && p.ridingEntity == null && !p.isPlayerSleeping();
    }

    public static boolean clientActive(MinecraftServer localServer, EntityPlayer p) {
        EntityPlayerMP serverPlayer = owner.get();
        return localServer != null && serverPlayer != null && serverPlayer.mcServer == localServer
            && p.getCommandSenderName().equals(serverPlayer.getCommandSenderName()) && flying(p);
    }

    public static void update(EntityPlayerMP p) {
        if (owner.get() == p && flying(p)) {
            if (passing != p || dimension != p.dimension) safe = false;
            dimension = p.dimension;
            passing = p;
            if (p.worldObj.getCollidingBoundingBoxes(p, p.boundingBox).isEmpty()) {
                x = p.posX; y = p.posY; z = p.posZ; safe = true;
            }
            p.noClip = true;
        } else if (passing == p) {
            p.noClip = false;
            if (safe && dimension == p.dimension && p.isEntityAlive()
                    && !p.worldObj.getCollidingBoundingBoxes(p, p.boundingBox).isEmpty())
                p.setPositionAndUpdate(x, y, z);
            passing = null;
            safe = false;
        }
    }
    public static void clear() {
        owner = new WeakReference<EntityPlayerMP>(null);
        passing = null;
        safe = false;
    }
}
