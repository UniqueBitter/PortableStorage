// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import ltd.mc233.server.FlightNoClip;
import net.minecraft.network.protocol.game.ServerboundPlayerAbilitiesPacket;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class FlightNoClipConnectionMixin {
    @Inject(method = {"handlePlayerAbilities", "m_6828_"}, remap = false, at = @At("RETURN"))
    private void portablestorage$syncFlightCollision(ServerboundPlayerAbilitiesPacket packet, CallbackInfo ci) {
        FlightNoClip.update(((ServerGamePacketListenerImpl)(Object)this).player);
    }
}
