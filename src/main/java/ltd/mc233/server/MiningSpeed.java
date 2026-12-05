// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import ltd.mc233.core.StorageService;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

public final class MiningSpeed {
    private MiningSpeed() {}

    public static int clientMultiplier;

    public static int multiplier(Player player) {
        if (player instanceof ServerPlayer sp) {
            var storage = StorageService.storage(sp);
            return storage.mineSpeedOn() ? storage.mineSpeed() : 0;
        }
        return player.level().isClientSide ? clientMultiplier : 0;
    }
}
