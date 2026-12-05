// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.mixin;

import java.util.function.Consumer;
import ltd.mc233.server.Att2MobDrops;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LootPool.class)
abstract class Att2LootPoolMixin {
    @Inject(method = "addRandomItems", at = @At("HEAD"), cancellable = true)
    private void portablestorage$rollMobDrop(Consumer<ItemStack> output, LootContext context, CallbackInfo callback) {
        if (Att2MobDrops.tryDrop((LootPool) (Object) this, output, context)) callback.cancel();
    }
}
