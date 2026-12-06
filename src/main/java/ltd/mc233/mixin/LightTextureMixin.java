// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.PsConfig;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(LightTexture.class)
abstract class LightTextureMixin {
    // 1.16.5 的亮度混合系数在第 5 个槽位。三个原版分支在创建颜色向量前汇合。
    @ModifyVariable(method = "updateLightTexture(F)V",
        at = @At(value = "NEW", target = "(FFF)Lcom/mojang/math/Vector3f;", ordinal = 0), index = 5)
    private float portablestorage$applyNightVision(float strength) {
        return PsConfig.nightVisionOverride() ? 1.0F : strength;
    }
}
