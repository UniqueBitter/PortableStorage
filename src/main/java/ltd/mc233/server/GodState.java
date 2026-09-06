package ltd.mc233.server;

import net.minecraft.server.level.ServerPlayer;

import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.net.GodStateMsg;
import ltd.mc233.net.PsNetwork;

/** 把 /god 六项的开关状态推给客户端, 给左下角那条提示用。 */
public final class GodState {

    private GodState() {}

    /** 位数 = /god 的模式数。加模式时这里跟着改。 */
    private static final int MODES = 6;

    /** 改完开关、以及玩家上线时各调一次。 */
    public static void sync(ServerPlayer player) {
        PlayerStorage s = StorageService.storage(player);
        int mask = 0;
        for (int mode = 0; mode < MODES; mode++) {
            if (s.god(mode)) mask |= 1 << mode;
        }
        PsNetwork.toPlayer(player, new GodStateMsg(mask, s.auraRadius()));
    }
}
