// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.util.Arrays;
import net.minecraft.command.ICommandSender;
import net.minecraft.client.Minecraft;

public final class ClientUbCommand extends Warehouse.Command {
    ClientUbCommand(){super("ub");}
    public String func_71517_b() { return "ub"; }
    public String func_71518_a(ICommandSender s) { return "/ub help"; }
    public boolean func_71519_b(ICommandSender s) { return true; }
    public void func_71515_b(ICommandSender s, String[] args) {
        if (args.length > 0 && ("glow".equals(args[0]) || "itemglow".equals(args[0]) || "loot".equals(args[0]))) {
            new Glow().func_71515_b(s,Arrays.copyOfRange(args,1,args.length));return;
        }
        StringBuilder message = new StringBuilder("/ub");
        for (String arg : args) message.append(' ').append(arg);
        Minecraft.func_71410_x().field_71439_g.func_71165_d(message.toString());
    }
}
