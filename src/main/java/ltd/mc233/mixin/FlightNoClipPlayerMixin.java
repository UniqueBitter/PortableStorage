// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.server.FlightNoClip;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
abstract class FlightNoClipPlayerMixin {
    @Inject(method = {"aiStep()V", "m_8107_()V"}, at = @At("HEAD"), remap = false)
    private void portablestorage$applyFlightCollision(CallbackInfo ci) {
        Player player = (Player) (Object) this;
        if (player instanceof ServerPlayer serverPlayer) FlightNoClip.update(serverPlayer);
        else if (player.level().isClientSide && FlightNoClip.activeOnClient(player)) player.noPhysics = true;
    }
}
