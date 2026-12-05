// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.npcdrop.mixin;

import java.util.ArrayList;
import java.util.concurrent.ThreadLocalRandom;
import ltd.mc233.npcdrop.NpcDropCommand;
import noppes.npcs.EventHooks;
import noppes.npcs.api.entity.IPlayer;
import noppes.npcs.api.event.NpcEvent.DiedEvent;
import noppes.npcs.api.item.IItemStack;
import noppes.npcs.entity.EntityNPCInterface;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = EventHooks.class, remap = false)
public abstract class NpcDeathMixin {
    @Inject(method = "onNPCDied", at = @At("HEAD"), require = 1)
    private static void psnpcdrop$roll(EntityNPCInterface npc, DiedEvent event, CallbackInfo callback) {
        if (!(event.damageSource.getTrueSource() instanceof IPlayer<?> player)) return;
        Object setting = player.getStoreddata().get(NpcDropCommand.KEY);
        if (!(setting instanceof Number number)) return;

        int percent = number.intValue();
        var items = new ArrayList<IItemStack>();
        for (var entry : npc.inventory.drops.entrySet()) {
            IItemStack stack = entry.getValue();
            if (stack == null || stack.isEmpty()) continue;
            // CustomNPCs rolls an integer from 0 to 99 and adds the configured chance.
            // Only include slots that can reach 100 on at least one original roll.
            float chance = npc.inventory.dropchance.getOrDefault(entry.getKey(), 100.0f);
            if (!(99.0f + chance >= 100.0f)) continue;
            if (percent >= 100 || (percent > 0 && ThreadLocalRandom.current().nextInt(100) < percent)) {
                items.add(stack);
            }
        }
        event.droppedItems = items.toArray(IItemStack[]::new);
    }
}
