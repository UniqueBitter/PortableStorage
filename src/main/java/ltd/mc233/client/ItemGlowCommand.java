// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import java.util.Arrays;
import java.util.List;
import ltd.mc233.ItemGlowState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.util.ChatComponentText;

public final class ItemGlowCommand extends CommandBase {
    @Override public String getCommandName() { return "glow"; }
    @Override public List<String> getCommandAliases() { return Arrays.asList("itemglow", "loot"); }
    @Override public String getCommandUsage(ICommandSender sender) { return "/glow [4–128]"; }
    @Override public boolean canCommandSenderUseCommand(ICommandSender sender) { return true; }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length > 1) throw new WrongUsageException(getCommandUsage(sender));
        if (args.length == 0) {
            ItemGlowState.enabled = !ItemGlowState.enabled;
        } else {
            ItemGlowState.radius = parseIntBounded(sender, args[0], 4, 128);
            ItemGlowState.enabled = true;
        }
        sender.addChatMessage(new ChatComponentText(ItemGlowState.enabled
            ? "已显示附近 " + ItemGlowState.radius + " 格的掉落物名牌" : "已关闭掉落物名牌"));
    }
}
