// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

@EventBusSubscriber(modid = "portablestorage", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class HighlightKeys {
    @SubscribeEvent
    public static void register(RegisterKeyMappingsEvent event) { event.register(BlockHighlights.MENU); }
}
