// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Screen.class)
abstract class LocalCommandPrefixMixin {
    @ModifyVariable(method = "sendMessage(Ljava/lang/String;Z)V", at = @At("HEAD"), argsOnly = true)
    private String portablestorage$clientCommand(String message) {
        if (!message.startsWith("/ub ")) return message;
        String command = message.substring(4).trim();
        String name = command.split(" ", 2)[0];
        return name.equals("glow") || name.equals("itemglow") || name.equals("portablestorage:loot")
            ? "/" + command : message;
    }
}
