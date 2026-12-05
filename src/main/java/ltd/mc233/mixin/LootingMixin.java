// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.GodHandler;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnchantmentHelper.class)
public abstract class LootingMixin {
    @Inject(method = "getLootingModifier", at = @At("RETURN"), cancellable = true)
    private static void addLuck(EntityLivingBase killer, CallbackInfoReturnable<Integer> result) {
        if (killer instanceof EntityPlayer && !killer.worldObj.isRemote && GodHandler.lucky((EntityPlayer) killer)) {
            result.setReturnValue(result.getReturnValue() + 1);
        }
    }
}
