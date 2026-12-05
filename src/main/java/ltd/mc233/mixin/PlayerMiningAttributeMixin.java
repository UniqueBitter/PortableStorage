// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.GodHandler;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityPlayer.class)
public abstract class PlayerMiningAttributeMixin {
    @Inject(method = "applyEntityAttributes", at = @At("RETURN"))
    private void registerMiningAttribute(CallbackInfo ci) {
        ((EntityPlayer) (Object) this).getAttributeMap().registerAttribute(GodHandler.MINING);
    }
}
