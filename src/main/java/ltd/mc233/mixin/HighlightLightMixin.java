// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.client.HighlightSettings;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LightTexture.class)
abstract class HighlightLightMixin {
    @Inject(method = {"getBrightness", "m_234316_"}, remap = false, at = @At("HEAD"), cancellable = true)
    private static void portablestorage$bright(DimensionType dimension, int light, CallbackInfoReturnable<Float> ci) {
        if (HighlightSettings.nightVisionOverride()) ci.setReturnValue(1F);
    }
}
