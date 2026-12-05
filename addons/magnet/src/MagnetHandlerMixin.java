// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.magnetfix.mixin;

import java.util.UUID;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraftforge.event.TickEvent.PlayerTickEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "ltd.mc233.server.MagnetHandler", remap = false)
public abstract class MagnetHandlerMixin {
    // The original loop already checks whether the entity is alive and its pickup delay has elapsed.
    // Damage immunity is common on hand-placed adventure loot. Only the pickup owner restricts it here.
    @Redirect(method = "doTick", require = 1, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/item/ItemEntity;m_20147_()Z"))
    private static boolean psmagnetfix$blockedForPlayer(ItemEntity item, PlayerTickEvent tick) {
        UUID recipient = ((ItemPickupTarget) item).psmagnetfix$getPickupTarget();
        return recipient != null && !recipient.equals(tick.player.m_20148_());
    }
}
