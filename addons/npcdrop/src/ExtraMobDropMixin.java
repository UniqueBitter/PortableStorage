// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.npcdrop.mixin;

import ltd.mc233.npcdrop.NpcDropCommand;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import noppes.npcs.api.NpcAPI;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "com.natamus.configurableextramobdrops_common_forge.events.MobDropEvent", remap = false)
public abstract class ExtraMobDropMixin {
    // The map's extra-drop mod reads this value once per configured item.
    @Redirect(method = "mobItemDrop", require = 1, at = @At(value = "INVOKE",
        target = "Lnet/minecraft/nbt/CompoundTag;m_128459_(Ljava/lang/String;)D"))
    private static double psnpcdrop$chance(CompoundTag tag, String key,
            Level level, Entity victim, DamageSource source) {
        double original = tag.m_128459_(key);
        if (!(source.m_7639_() instanceof ServerPlayer player)) return original;
        if (!(original >= 0 && original < 1)) return original;
        Object setting = NpcAPI.Instance().getIEntity(player).getStoreddata().get(NpcDropCommand.KEY);
        if (!(setting instanceof Number number)) return original;
        // Upstream uses roll <= chance. A negative threshold also excludes an exact zero roll.
        if (original == 0 || number.intValue() <= 0) return -1;
        return number.intValue() / 100.0;
    }
}
