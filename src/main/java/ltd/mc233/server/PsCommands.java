// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.item.ItemStack;

import net.fabricmc.fabric.api.command.v1.CommandRegistrationCallback;

import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;
import ltd.mc233.menu.PortableStorageMenu;

import java.util.List;

/** 玩家辅助指令与仓库维护指令。 */
public final class PsCommands {

    private static final int DEFAULT_VACUUM_RADIUS = 32;
    private static final int MAX_VACUUM_RADIUS = 256;
    private static final List<String> CONTAINER_FILTERS =
        List.of("chest", "barrel", "shulker", "hopper", "furnace", "dispenser", "dropper", "minecart");

    private PsCommands() {}

    private static void publish(CommandDispatcher<CommandSourceStack> dispatcher,
            CommandDispatcher<CommandSourceStack> commands) {
        dispatcher.register(Commands.literal("ub").executes(ctx -> help(dispatcher, ctx.getSource()))
            .then(Commands.literal("help").executes(ctx -> help(dispatcher, ctx.getSource()))));
        var ub = dispatcher.getRoot().getChild("ub");
        for (var command : commands.getRoot().getChildren()) {
            ub.addChild(command);
            dispatcher.getRoot().addChild(command);
        }
    }

    private static int help(CommandDispatcher<CommandSourceStack> dispatcher, CommandSourceStack source) {
        var ub = dispatcher.getRoot().getChild("ub");
        var names = new java.util.TreeSet<String>();
        for (var node : ub.getChildren()) {
            if (node.canUse(source)) names.add(node.getName());
        }
        msg(source, "随身仓库指令  /ub <指令>，也可以直接输入独立指令", ChatFormatting.AQUA);
        msg(source, String.join("、", names), ChatFormatting.GRAY);
        msg(source, "/ub glow [4–128]  客户端掉落物名牌（itemglow、portablestorage:loot）", ChatFormatting.GRAY);
        if (ub.getChild("noclip").canUse(source))
            msg(source, "/ub fly noclip [on|off]  飞行穿墙", ChatFormatting.GRAY);
        if (ub.getChild("vacuum").canUse(source))
            msg(source, "/ub vacuum [范围] [容器类型]  收入仓库，例如 /ub vacuum 16 chest", ChatFormatting.GRAY);
        return 1;
    }


    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, dedicated) -> {
            var commands = new CommandDispatcher<CommandSourceStack>();
            registerStorage(commands);
            registerPlayerCommands(commands);
            publish(dispatcher, commands);
        });
    }

    private static boolean isPlayer(CommandSourceStack src) {
        return src.getEntity() instanceof ServerPlayer;
    }

    private static boolean isLocalOwner(CommandSourceStack src) {
        return src.getEntity() instanceof ServerPlayer player && FlightNoClip.isLocalOwner(player);
    }

    // ===== 仓库维护 =====

    private static void registerStorage(CommandDispatcher<CommandSourceStack> d) {
        // 权限等级 0 —— 谁都能用, 且不要求存档开作弊
        d.register(Commands.literal("psreload").executes(PsCommands::reindex));
        d.register(Commands.literal("psreindex").executes(PsCommands::reindex));
        var vacuum = d.register(Commands.literal("vacuum").requires(PsCommands::isLocalOwner)
            .executes(ctx -> vacuum(ctx.getSource(), DEFAULT_VACUUM_RADIUS, ""))
            .then(Commands.argument("范围", IntegerArgumentType.integer(1, MAX_VACUUM_RADIUS))
                .executes(ctx -> vacuum(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "范围"), ""))
                .then(Commands.argument("容器类型", StringArgumentType.greedyString())
                    .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(CONTAINER_FILTERS, builder))
                    .executes(ctx -> vacuum(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "范围"),
                        StringArgumentType.getString(ctx, "容器类型"))))));
        d.register(Commands.literal("sweep").requires(PsCommands::isLocalOwner)
            .executes(vacuum.getCommand()).redirect(vacuum));
    }

    private static int reindex(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int[] r = StorageService.reindex(p);
        msg(ctx.getSource(), "搜索索引重建完成: " + r[0] + " 项已更新" + (r[1] > 0 ? ", " + r[1] + " 项跳过" : ""),
            ChatFormatting.GREEN);
        return 1;
    }

    private static int vacuum(CommandSourceStack src, int radius, String filter) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        if (player.isSpectator()) {
            msg(src, "请离开旁观模式后再收取容器", ChatFormatting.GRAY);
            return 0;
        }
        ContainerVacuum.Result result = ContainerVacuum.collect(player, radius, filter);
        if (result.stacks() == 0) {
            msg(src, radius + " 格内没有可收取的容器物品", ChatFormatting.GRAY);
            return 0;
        }
        if (player.containerMenu instanceof PortableStorageMenu) StorageService.refresh(player);
        msg(src, "已从 " + result.containers() + " 个容器收取 " + result.stacks() + " 组物品到随身仓库",
            ChatFormatting.GREEN);
        return result.containers();
    }

    // ===== 玩家辅助指令 =====

    private static void registerPlayerCommands(CommandDispatcher<CommandSourceStack> d) {
        // /god —— 六项各自独立。无参 = 全关则全开, 否则全关。
        var god = Commands.literal("god").requires(PsCommands::isPlayer).executes(ctx -> {
            ServerPlayer p = ctx.getSource().getPlayerOrException();
            PlayerStorage s = StorageService.storage(p);
            s.setAllGod(!s.anyGod()); // 只要有一项开着, 这一下就是"全关"
            return afterGodChange(ctx.getSource(), p, null);
        });
        for (GodMode m : GodMode.values()) {
            var sub = Commands.literal(m.literal)
                .executes(ctx -> setGod(ctx.getSource(), m, null))
                .then(Commands.literal("on").executes(ctx -> setGod(ctx.getSource(), m, true)))
                .then(Commands.literal("off").executes(ctx -> setGod(ctx.getSource(), m, false)));
            // 范围击杀多一个半径参数: 带数字 = 设半径并开启(和 1.20.1-forge 的 /aura 用法一致)
            if (m == GodMode.AURA) {
                sub = sub.then(
                    Commands.argument("半径", IntegerArgumentType.integer(1, 128))
                        .executes(ctx -> setAura(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "半径"))));
            }
            if (m == GodMode.LUCK) {
                sub.then(Commands.argument("加成", IntegerArgumentType.integer(-PlayerStorage.MAX_LUCK_BONUS, PlayerStorage.MAX_LUCK_BONUS))
                    .executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        PlayerStorage s = StorageService.storage(p);
                        s.setLuckBonus(IntegerArgumentType.getInteger(ctx, "加成"));
                        s.setGod(PlayerStorage.GOD_LUCK, true);
                        return afterGodChange(ctx.getSource(), p, GodMode.LUCK);
                    }));
            }
            god = god.then(sub);
        }
        d.register(god);
        d.register(Commands.literal("aura").requires(PsCommands::isPlayer)
            .executes(ctx -> setGod(ctx.getSource(), GodMode.AURA, null))
            .then(Commands.literal("on").executes(ctx -> setGod(ctx.getSource(), GodMode.AURA, true)))
            .then(Commands.literal("off").executes(ctx -> setGod(ctx.getSource(), GodMode.AURA, false)))
            .then(Commands.argument("半径", IntegerArgumentType.integer(1, 128))
                .executes(ctx -> setAura(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "半径")))));

        d.register(
            Commands.literal("flyspeed")
                .requires(PsCommands::isPlayer)
                .then(
                    Commands.argument("倍数", FloatArgumentType.floatArg(0.1F, 50F))
                        .executes(ctx -> flySpeed(ctx.getSource(), FloatArgumentType.getFloat(ctx, "倍数")))));

        for (String name : new String[] { "minespeed", "instabreak", "insta" }) {
            d.register(
                Commands.literal(name)
                    .requires(PsCommands::isPlayer)
                    .executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        return setMineSpeed(ctx.getSource(), !StorageService.storage(p).mineSpeedOn(), -1);
                    })
                    .then(Commands.literal("off").executes(ctx -> setMineSpeed(ctx.getSource(), false, -1)))
                    .then(Commands.literal("on").executes(ctx -> setMineSpeed(ctx.getSource(), true, -1)))
                    .then(
                        Commands.argument("倍数", IntegerArgumentType.integer(1, 10000))
                            .executes(
                                ctx -> setMineSpeed(
                                    ctx.getSource(),
                                    true,
                                    IntegerArgumentType.getInteger(ctx, "倍数")))));
        }

        var noclip = Commands.literal("noclip").requires(PsCommands::isLocalOwner)
            .executes(ctx -> setNoClip(ctx.getSource(), null))
            .then(Commands.literal("on").executes(ctx -> setNoClip(ctx.getSource(), true)))
            .then(Commands.literal("off").executes(ctx -> setNoClip(ctx.getSource(), false)));
        d.register(Commands.literal("fly").requires(PsCommands::isPlayer).executes(PsCommands::fly).then(noclip));
        d.register(noclip); // 兼容旧版的 /noclip 写法。

        d.register(
            Commands.literal("repair")
                .requires(PsCommands::isPlayer)
                .executes(ctx -> repairHeld(ctx.getSource()))
                .then(Commands.literal("all").executes(ctx -> repairAll(ctx.getSource())))
                .then(Commands.literal("eternal").executes(ctx -> toggleUnbreakable(ctx.getSource()))));

        // /count 是别名 —— 手上肌肉记忆敲的是这个短的
        for (String name : new String[] { "setcount", "count" }) {
            d.register(
                Commands.literal(name)
                    .requires(PsCommands::isPlayer)
                    .then(
                        Commands.argument("数量", IntegerArgumentType.integer(1, 127))
                            .executes(ctx -> setCount(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "数量")))));
        }
    }

    /** /god 的六个子命令。声明顺序就是状态行里的显示顺序。 */
    private enum GodMode {

        DAMAGE("damage", PlayerStorage.GOD_DAMAGE, "免伤"),
        KILL("kill", PlayerStorage.GOD_KILL, "攻击必杀"),
        LUCK("luck", PlayerStorage.GOD_LUCK, "幸运加成"),
        AURA("aura", PlayerStorage.GOD_AURA, "范围击杀"),
        FOOD("food", PlayerStorage.GOD_FOOD, "常驻饱食"),
        CLEAN("clean", PlayerStorage.GOD_CLEAN, "自动清负面");

        final String literal;
        final int id;
        final String label;

        GodMode(String literal, int id, String label) {
            this.literal = literal;
            this.id = id;
            this.label = label;
        }
    }

    /** @param on null = 切换当前状态 */
    private static int setGod(CommandSourceStack src, GodMode mode, Boolean on) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        PlayerStorage s = StorageService.storage(p);
        s.setGod(mode.id, on == null ? !s.god(mode.id) : on);
        return afterGodChange(src, p, mode);
    }

    /** 设范围击杀的半径, 并顺手开启。 */
    private static int setAura(CommandSourceStack src, int radius) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        PlayerStorage s = StorageService.storage(p);
        s.setAuraRadius(radius);
        s.setGod(PlayerStorage.GOD_AURA, true);
        return afterGodChange(src, p, GodMode.AURA);
    }

    /**
     * 改完落盘, 回一句话 —— 只说改的是哪一项, 不复述其余五项。
     *
     * @param changed 这次动的是哪一项; null = 无参 /god 那种六项一起动
     */
    private static int afterGodChange(CommandSourceStack src, ServerPlayer p, GodMode changed) {
        StorageService.data(p).setDirty();
        PlayerStorage s = StorageService.storage(p);

        if (changed == null || changed == GodMode.LUCK) GodHandler.syncLuck(p, s);
        boolean on = changed == null ? s.anyGod() : s.god(changed.id);
        String what = changed == null ? "/god" : changed.label;
        String text = what + (on ? " 开" : " 关");
        // 范围击杀单看开关不够, 半径才是它实际的威力
        if (changed == GodMode.AURA && on) text += " " + s.auraRadius() + " 格";

        if (changed == GodMode.LUCK && on) text += "（" + (s.luckBonus() > 0 ? "+" : "") + s.luckBonus() + "）";

        msg(src, text, on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return 1;
    }

    /**
     * 切换飞行。
     * <p>
     * 关掉时要顺手把 {@code flying} 也清掉 —— 只清 {@code mayfly} 的话玩家会保持在飞行状态里,
     * 落不下来。改完必须 {@code onUpdateAbilities()} 推给客户端, 否则两端判定不一致。
     */
    private static int fly(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Abilities a = p.abilities;
        a.mayfly = !a.mayfly;
        if (!a.mayfly) a.flying = false;
        FlightNoClip.update(p);
        p.onUpdateAbilities();
        msg(ctx.getSource(), "飞行 " + (a.mayfly ? "开" : "关"), a.mayfly ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return 1;
    }

    private static int setNoClip(CommandSourceStack src, Boolean enabled) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        boolean on = enabled == null ? !FlightNoClip.enabled(player) : enabled;
        FlightNoClip.setEnabled(player, on);
        String text = on ? "飞行穿墙已开启" : "飞行穿墙已关闭";
        if (on && !player.abilities.flying) text += player.abilities.mayfly ? "，开始飞行后生效" : "，请先用 /fly 并开始飞行";
        msg(src, text, on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return 1;
    }

    private static int flySpeed(CommandSourceStack src, float mult)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        p.abilities.setFlyingSpeed(0.05F * mult); // 0.05 是原版默认飞行速度
        p.onUpdateAbilities();
        msg(src, "飞行速度: " + mult + " 倍", ChatFormatting.GREEN);
        return 1;
    }

    private static int setMineSpeed(CommandSourceStack src, boolean on, int multiplier)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (multiplier > 0) StorageService.storage(p).setMineSpeed(multiplier);
        StorageService.storage(p).setMineSpeedOn(on);
        StorageService.data(p).setDirty();
        ltd.mc233.net.PsNetwork.syncMining(p); // 客户端也得知道, 否则两端算的破坏进度对不上
        msg(src, "挖掘: " + (on ? StorageService.storage(p).mineSpeed() + " 倍" : "关"),
            on ? ChatFormatting.GREEN : ChatFormatting.RED);
        return 1;
    }

    private static int repairHeld(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty()) {
            msg(src, "手里没拿物品", ChatFormatting.RED);
            return 0;
        }
        if (!held.isDamageableItem()) {
            msg(src, "该物品没有耐久, 无需修复", ChatFormatting.GRAY);
            return 0;
        }
        if (held.getDamageValue() == 0) {
            msg(src, "手中物品耐久已满", ChatFormatting.GRAY);
            return 0;
        }
        held.setDamageValue(0);
        p.inventoryMenu.broadcastChanges();
        msg(src, "已修复手中物品", ChatFormatting.GREEN);
        return 1;
    }

    private static int repairAll(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        int count = 0;
        for (ItemStack st : p.inventory.items) count += repairOne(st);
        for (ItemStack st : p.inventory.armor) count += repairOne(st);
        for (ItemStack st : p.inventory.offhand) count += repairOne(st);
        p.inventoryMenu.broadcastChanges();
        msg(src, "已修复 " + count + " 件装备", ChatFormatting.GREEN);
        return count;
    }

    private static int repairOne(ItemStack st) {
        if (st.isEmpty() || !st.isDamageableItem() || st.getDamageValue() == 0) return 0;
        st.setDamageValue(0);
        return 1;
    }

    private static int toggleUnbreakable(CommandSourceStack src) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty()) {
            msg(src, "手里没拿物品", ChatFormatting.RED);
            return 0;
        }
        CompoundTag tag = held.getOrCreateTag();
        if (tag.getBoolean("Unbreakable")) {
            tag.remove("Unbreakable");
            msg(src, "已取消不可破坏", ChatFormatting.YELLOW);
        } else {
            tag.putBoolean("Unbreakable", true);
            held.setDamageValue(0);
            msg(src, "已设为不可破坏(永久耐久)", ChatFormatting.AQUA);
        }
        p.inventoryMenu.broadcastChanges();
        return 1;
    }

    private static int setCount(CommandSourceStack src, int n) throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty()) {
            msg(src, "手里没拿物品", ChatFormatting.RED);
            return 0;
        }
        // 上限只能到 127: 物品栈在网络上把数量写成一个字节, 再大客户端就显示错了
        held.setCount(n);
        p.inventoryMenu.broadcastChanges();
        msg(src, "已把手中物品数量改为 " + n, ChatFormatting.GREEN);
        return 1;
    }

    /**
     * 把一句话发给执行者。
     * <p>
     * <b>刻意不用 {@code src.sendSuccess}</b>: 那个受 {@code gamerule sendCommandFeedback} 管,
     * 而冒险地图(ATT2 就是)为了藏掉自己那一大堆命令方块的回显, 基本都会把这条规则关掉 ——
     * 一关, 这里所有的提示就全被吞了, 表现为"敲了指令没反应"。
     * <p>
     * 直接发系统消息不受那条规则影响。玩家自己把聊天设成"隐藏"是另一回事, 那是他自己的选择。
     */
    private static void msg(CommandSourceStack src, String text, ChatFormatting color) {
        Component c = new TextComponent(text).withStyle(color);
        ServerPlayer p = src.getEntity() instanceof ServerPlayer player ? player : null;
        if (p != null) p.displayClientMessage(c, false);
        else src.sendSuccess(c, false); // 兜底: 理论上走不到, 这几条指令都要求有玩家实体
    }
}
