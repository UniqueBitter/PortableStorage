package ltd.mc233.server;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;

import ltd.mc233.core.StorageService;

/**
 * 服务端指令。
 * <p>
 * 这个分支<b>只有仓库维护这一条</b>: 1.20.1-forge 那边还带着 /fly /god /aura /minespeed /vacuum
 * 之类的便捷指令, 那些是给自用整合包配的, 跟"随身仓库"本身没关系, 移植时一并砍掉了。
 * 仓库的日常操作全在界面和快捷键上, 不需要指令。
 */
public final class PsCommands {

    private PsCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            // 权限等级 0 —— 谁都能用, 且不要求存档开作弊。它只重建自己仓库的搜索索引, 无副作用。
            dispatcher.register(Commands.literal("psreload").executes(PsCommands::reindex));
            dispatcher.register(Commands.literal("psreindex").executes(PsCommands::reindex));
        });
    }

    private static int reindex(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int[] r = StorageService.reindex(p);
        String text = "搜索索引重建完成: " + r[0] + " 项已更新" + (r[1] > 0 ? ", " + r[1] + " 项跳过" : "");
        ctx.getSource().sendSuccess(() -> Component.literal(text).withStyle(ChatFormatting.GREEN), false);
        return 1;
    }
}
