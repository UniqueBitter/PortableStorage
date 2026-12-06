// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import net.minecraft.network.chat.TextComponent;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.CompoundTagArgument;
import net.minecraft.commands.arguments.NbtPathArgument;
import net.minecraft.commands.arguments.NbtPathArgument.NbtPath;
import net.minecraft.commands.arguments.NbtTagArgument;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** 在服务端查看和编辑执行者主手物品的标签。 */
public final class ItemNbtCommand implements ModInitializer {

    private static final SimpleCommandExceptionType EMPTY_HAND =
        new SimpleCommandExceptionType(new TextComponent("请先在主手拿一件物品。"));

    @Override
    public void onInitialize() {
        ItemNbtGuiServer.register();
        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) ->
            dispatcher.register(Commands.literal("ub").then(dispatcher.register(Commands.literal("itemnbt")
                .requires(source -> source.getEntity() instanceof ServerPlayer)
                .executes(ctx -> get(ctx.getSource(), null))
                .then(Commands.literal("gui")
                    .executes(ctx -> ItemNbtGuiServer.open(ctx.getSource().getPlayerOrException())))
                .then(Commands.literal("get")
                    .executes(ctx -> get(ctx.getSource(), null))
                    .then(Commands.argument("path", NbtPathArgument.nbtPath())
                        .executes(ctx -> get(ctx.getSource(), NbtPathArgument.getPath(ctx, "path")))))
                .then(Commands.literal("set")
                    .then(Commands.argument("path", NbtPathArgument.nbtPath())
                        .then(Commands.argument("value", NbtTagArgument.nbtTag())
                            .executes(ctx -> set(ctx.getSource(), NbtPathArgument.getPath(ctx, "path"),
                                NbtTagArgument.getNbtTag(ctx, "value"))))))
                .then(Commands.literal("remove")
                    .then(Commands.argument("path", NbtPathArgument.nbtPath())
                        .executes(ctx -> remove(ctx.getSource(), NbtPathArgument.getPath(ctx, "path")))))
                .then(Commands.literal("merge")
                    .then(Commands.argument("nbt", CompoundTagArgument.compoundTag())
                        .executes(ctx -> merge(ctx.getSource(), CompoundTagArgument.getCompoundTag(ctx, "nbt")))))))));
    }

    private static int get(CommandSourceStack source, NbtPath path) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        CompoundTag tag = heldItem(player).getTag();
        if (tag == null) tag = new CompoundTag();
        if (path == null) {
            player.displayClientMessage(new TextComponent(tag.toString()), false);
            return 1;
        }
        var matches = path.get(tag);
        player.displayClientMessage(new TextComponent(matches.size() == 1 ? matches.get(0).toString() : matches.toString()), false);
        return matches.size();
    }

    private static int set(CommandSourceStack source, NbtPath path, Tag value) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack held = heldItem(player);
        CompoundTag updated = copyTag(held);
        if (path.set(updated, value::copy) == 0) return noChange(player);
        return apply(player, held, updated);
    }

    private static int remove(CommandSourceStack source, NbtPath path) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack held = heldItem(player);
        CompoundTag updated = copyTag(held);
        if (path.remove(updated) == 0) {
            throw NbtPathArgument.ERROR_NOTHING_FOUND.create(path.toString());
        }
        return apply(player, held, updated);
    }

    private static int merge(CommandSourceStack source, CompoundTag value) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ItemStack held = heldItem(player);
        return apply(player, held, copyTag(held).merge(value));
    }

    static ItemStack heldItem(ServerPlayer player) throws CommandSyntaxException {
        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) throw EMPTY_HAND.create();
        return held;
    }

    private static CompoundTag copyTag(ItemStack held) {
        CompoundTag tag = held.getTag();
        return tag == null ? new CompoundTag() : tag.copy();
    }

    static int apply(ServerPlayer player, ItemStack held, CompoundTag updated) throws CommandSyntaxException {
        if (tooDeep(updated, 0)) throw new SimpleCommandExceptionType(new TextComponent("NBT 嵌套过深。")).create();
        CompoundTag previous = held.getTag();
        if (previous == null ? updated.isEmpty() : previous.equals(updated)) {
            return noChange(player);
        }

        held.setTag(updated.isEmpty() ? null : updated);
        player.inventory.setChanged();
        player.containerMenu.broadcastChanges();
        player.displayClientMessage(new TextComponent("已更新主手物品的 NBT。"), false);
        return 1;
    }

    private static boolean tooDeep(Tag tag, int depth) {
        if (depth >= 512) return true;
        if (tag instanceof CompoundTag compound) {
            for (String key : compound.getAllKeys()) if (tooDeep(compound.get(key), depth + 1)) return true;
        } else if (tag instanceof net.minecraft.nbt.ListTag list) {
            for (Tag entry : list) if (tooDeep(entry, depth + 1)) return true;
        }
        return false;
    }

    private static int noChange(ServerPlayer player) {
        player.displayClientMessage(new TextComponent("主手物品的 NBT 没有变化。"), false);
        return 0;
    }
}
