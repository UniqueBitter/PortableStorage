// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.*;
import net.minecraft.command.*;
import cpw.mods.fml.common.event.FMLServerStartingEvent;

public final class UbCommand extends Warehouse.Command {
    private final Map<String, ICommand> children = new TreeMap<String, ICommand>();
    UbCommand() { super("ub"); }
    public void add(FMLServerStartingEvent event, ICommand cmd) {
        event.registerServerCommand(cmd);
        children.put(cmd.func_71517_b(), cmd);
        for (Object alias : cmd.func_71514_a()) children.put(alias.toString(), cmd);
    }
    public String func_71517_b() { return "ub"; }
    public String func_71518_a(ICommandSender sender) { return "/ub help"; }
    public int func_82362_a() { return 0; }
    public boolean func_71519_b(ICommandSender sender) { return true; }
    private List<String> available(ICommandSender sender) {
        List<String> names = new ArrayList<String>();
        names.add("help");
        for (Map.Entry<String,ICommand> e : children.entrySet())
            if (e.getValue().func_71519_b(sender)) names.add(e.getKey());
        return names;
    }
    public void func_71515_b(ICommandSender sender, String[] args) {
        if (args.length == 0 || "help".equalsIgnoreCase(args[0])) {
            String text = "随身仓库 /ub <指令>   " + available(sender)
                + "\n/ub fly noclip [on|off]  飞行穿墙\n/ub vacuum [范围] [容器类型]  范围收取\n/ub glow [半径]  掉落物名牌";
            sender.func_70006_a(net.minecraft.util.ChatMessageComponent.func_111066_d(text));
            return;
        }
        ICommand cmd = children.get(args[0].toLowerCase(Locale.ROOT));
        if (cmd == null || !cmd.func_71519_b(sender)) throw new WrongUsageException("/ub help");
        cmd.func_71515_b(sender, Arrays.copyOfRange(args, 1, args.length));
    }
    public List func_71516_a(ICommandSender sender, String[] args) {
        if (args.length == 1) return func_71530_a(args, available(sender).toArray(new String[0]));
        ICommand cmd = children.get(args[0]);
        return cmd == null || !cmd.func_71519_b(sender) ? null
            : cmd.func_71516_a(sender, Arrays.copyOfRange(args, 1, args.length));
    }
}
