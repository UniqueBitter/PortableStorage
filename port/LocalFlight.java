// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.lang.ref.WeakReference;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;

public final class LocalFlight {
    private static volatile WeakReference<EntityPlayerMP> owner = new WeakReference<EntityPlayerMP>(null);
    private static EntityPlayerMP passing;
    private static int field_71093_bK;
    private static double x, y, z;
    private static boolean safe;

    public static boolean isOwner(EntityPlayer player) {
        MinecraftServer server = MinecraftServer.func_71276_C();
        return server != null && server.func_71264_H() && player.func_70005_c_().equals(server.func_71214_G());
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
        return p.field_71075_bZ.field_75101_c && p.field_71075_bZ.field_75100_b && p.func_70089_S()
            && p.field_70154_o == null && !p.func_70608_bn();
    }

    public static boolean clientActive(MinecraftServer localServer, EntityPlayer p) {
        EntityPlayerMP serverPlayer = owner.get();
        return localServer != null && serverPlayer != null && serverPlayer.field_71133_b == localServer
            && p.func_70005_c_().equals(serverPlayer.func_70005_c_()) && flying(p);
    }

    public static void update(EntityPlayerMP p) {
        if (owner.get() == p && flying(p)) {
            if (passing != p || field_71093_bK != p.field_71093_bK) safe = false;
            field_71093_bK = p.field_71093_bK;
            passing = p;
            if (p.field_70170_p.func_72945_a(p, p.field_70121_D).isEmpty()) {
                x = p.field_70165_t; y = p.field_70163_u; z = p.field_70161_v; safe = true;
            }
            p.field_70145_X = true;
        } else if (passing == p) {
            p.field_70145_X = false;
            if (safe && field_71093_bK == p.field_71093_bK && p.func_70089_S()
                    && !p.field_70170_p.func_72945_a(p, p.field_70121_D).isEmpty())
                p.func_70634_a(x, y, z);
            passing = null;
            safe = false;
        }
    }
    public static java.util.List movementCollisions(Object world, Object entity, Object box) {
        net.minecraft.entity.Entity mover = (net.minecraft.entity.Entity)entity;
        if (mover instanceof EntityPlayerMP && owner.get() == mover && flying((EntityPlayerMP)mover))
            return java.util.Collections.emptyList();
        return ((net.minecraft.world.World)world).func_72945_a(mover, (net.minecraft.util.AxisAlignedBB)box);
    }

    public static void clear() {
        owner = new WeakReference<EntityPlayerMP>(null);
        passing = null;
        safe = false;
    }
}
