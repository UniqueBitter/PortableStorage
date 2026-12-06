// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;
import java.util.Arrays;
import net.minecraft.command.ICommandSender;
import net.minecraft.client.Minecraft;

public final class ClientUbCommand extends net.minecraft.command.CommandBase {

    public String getCommandName() { return "ub"; }
    public String getCommandUsage(ICommandSender s) { return "/ub help"; }
    public boolean canCommandSenderUseCommand(ICommandSender s) { return true; }
    public void processCommand(ICommandSender s, String[] args) {
        if (args.length > 0 && ("glow".equals(args[0]) || "itemglow".equals(args[0]) || "loot".equals(args[0]))) {
            new ItemGlowCommand().processCommand(s,Arrays.copyOfRange(args,1,args.length));return;
        }
        StringBuilder message = new StringBuilder("/ub");
        for (String arg : args) message.append(' ').append(arg);
        Minecraft.getMinecraft().thePlayer.sendChatMessage(message.toString());
    }
}
