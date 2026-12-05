// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.npcdrop.mixin;

import ltd.mc233.npcdrop.NpcDropCommand;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.entity.living.LivingDropsEvent;
import noppes.npcs.api.NpcAPI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "power.editmobdrops.handlers.LivingDropsEventHandler", remap = false)
public abstract class EditMobDropsMixin {
    // All five calls unbox a configured percentage, after any applicable mob/group check.
    // Item creation, clearing default loot and stack-size rolls stay with Edit Mob Drops.
    @Redirect(method = "onMobDrops", require = 5, allow = 5,
        at = @At(value = "INVOKE", target = "Ljava/lang/Double;doubleValue()D"))
    private static double psnpcdrop$editMobChance(Double configured, LivingDropsEvent event) {
        double original = configured.doubleValue();
        if (!(original > 0 && original < 100)) return original;
        if (!(event.getSource().m_7639_() instanceof ServerPlayer player)) return original;
        Object setting = NpcAPI.Instance().getIEntity(player).getStoreddata().get(NpcDropCommand.KEY);
        return setting instanceof Number number ? number.intValue() : original;
    }
}
