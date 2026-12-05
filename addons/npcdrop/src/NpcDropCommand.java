// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.npcdrop;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.fml.common.Mod;
import noppes.npcs.api.NpcAPI;
import noppes.npcs.api.entity.IPlayer;

@Mod("psnpcdrop")
public final class NpcDropCommand {
    public static final String KEY = "portablestorage.npcDropPercent";

    public NpcDropCommand() {
        MinecraftForge.EVENT_BUS.addListener(this::register);
    }

    private void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.m_82127_("npcdrop")
            .executes(ctx -> show(player(ctx.getSource())))
            .then(Commands.m_82127_("off").executes(ctx -> {
                IPlayer<?> player = player(ctx.getSource());
                player.getStoreddata().remove(KEY);
                return show(player);
            }))
            .then(Commands.m_82129_("percent", IntegerArgumentType.integer(0, 100)).executes(ctx -> {
                IPlayer<?> player = player(ctx.getSource());
                player.getStoreddata().put(KEY, IntegerArgumentType.getInteger(ctx, "percent"));
                return show(player);
            })));
    }

    private static IPlayer<?> player(CommandSourceStack source) throws CommandSyntaxException {
        return (IPlayer<?>) NpcAPI.Instance().getIEntity(source.m_81375_());
    }

    private static int show(IPlayer<?> player) {
        Object setting = player.getStoreddata().get(KEY);
        player.message(setting instanceof Number number
            ? "你的 NPC 掉落概率：" + number.intValue() + "%（每项单独判定）"
            : "你的 NPC 掉落概率：跟随地图设置");
        return 1;
    }
}
