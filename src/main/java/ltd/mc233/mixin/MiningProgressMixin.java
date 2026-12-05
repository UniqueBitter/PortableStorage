// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.server.MiningSpeed;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.class)
abstract class MiningProgressMixin {
    @Inject(method = "getDestroyProgress", at = @At("RETURN"), cancellable = true)
    private void speedUp(BlockState state, Player player, BlockGetter level, BlockPos pos,
            CallbackInfoReturnable<Float> result) {
        int multiplier = MiningSpeed.multiplier(player);
        if (multiplier > 0 && state.getDestroySpeed(level, pos) > 0) {
            result.setReturnValue(Math.min(0.95F, result.getReturnValue() * multiplier));
        }
    }
}
