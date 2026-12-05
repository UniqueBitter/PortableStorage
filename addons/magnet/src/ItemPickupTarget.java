// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.magnetfix.mixin;

import java.util.UUID;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = ItemEntity.class, remap = false)
public interface ItemPickupTarget {
    @Accessor("f_265881_")
    UUID psmagnetfix$getPickupTarget();
}
