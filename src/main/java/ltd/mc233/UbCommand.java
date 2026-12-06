// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import java.util.*;
import net.minecraft.command.*;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

public final class UbCommand extends CommandBase {
    private final Map<String, ICommand> children = new TreeMap<String, ICommand>();

    public void add(FMLServerStartingEvent event, ICommand cmd) {
        event.registerServerCommand(cmd);
        children.put(cmd.getCommandName(), cmd);
        for (Object alias : cmd.getCommandAliases()) children.put(alias.toString(), cmd);
    }
    public String getCommandName() { return "ub"; }
    public String getCommandUsage(ICommandSender sender) { return "/ub help"; }
    public int getRequiredPermissionLevel() { return 0; }
    public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }
    private List<String> available(ICommandSender sender) {
        List<String> names = new ArrayList<String>();
        names.add("help");
        for (Map.Entry<String,ICommand> e : children.entrySet())
            if (e.getValue().canCommandSenderUseCommand(sender)) names.add(e.getKey());
        return names;
    }
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            String text = "随身仓库 /ub <指令>   " + available(sender)
                + "\n/ub fly noclip [on|off]  飞行穿墙\n/ub vacuum [范围] [容器类型]  范围收取\n/ub glow [半径]  掉落物名牌";
            sender.addChatMessage(new net.minecraft.util.ChatComponentText(text));
            return;
        }
        ICommand cmd = children.get(args[0].toLowerCase(Locale.ROOT));
        if (cmd == null || !cmd.canCommandSenderUseCommand(sender)) throw new WrongUsageException("/ub help");
        cmd.processCommand(sender, Arrays.copyOfRange(args, 1, args.length));
    }
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        if (args.length == 1) return getListOfStringsMatchingLastWord(args, available(sender).toArray(new String[0]));
        ICommand cmd = children.get(args[0]);
        return cmd == null || !cmd.canCommandSenderUseCommand(sender) ? null
            : cmd.addTabCompletionOptions(sender, Arrays.copyOfRange(args, 1, args.length));
    }
}
