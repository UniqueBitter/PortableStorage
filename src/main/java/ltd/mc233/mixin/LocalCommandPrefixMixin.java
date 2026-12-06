// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(ChatScreen.class)
abstract class LocalCommandPrefixMixin {
    @ModifyVariable(method = {"handleChatInput", "m_241797_"}, remap = false, at = @At("HEAD"), argsOnly = true)
    private String portablestorage$clientCommand(String message) {
        if (!message.startsWith("/ub ")) return message;
        String command = message.substring(4).trim();
        String name = command.split(" ", 2)[0];
        return name.equals("glow") || name.equals("itemglow") || name.equals("portablestorage:loot")
            ? "/" + command : message;
    }
}
