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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

import ltd.mc233.core.StorageService;
import ltd.mc233.data.PlayerStorage;

/** 服务端指令。/glow 是纯客户端显示, 注册在客户端那边(见 PsClientEvents)。 */
public final class PsCommands {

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
    private static boolean isLocalOwner(CommandSourceStack src) {
        return src.getEntity() instanceof ServerPlayer player && FlightNoClip.isLocalOwner(player);
    }

    private static int setNoClip(CommandSourceStack src, Boolean enabled) throws CommandSyntaxException {
        ServerPlayer player = src.getPlayerOrException();
        boolean on = enabled == null ? !FlightNoClip.enabled(player) : enabled;
        FlightNoClip.setEnabled(player, on);
        String text = on ? "飞行穿墙已开启" : "飞行穿墙已关闭";
        if (on && !player.getAbilities().flying) text += player.getAbilities().mayfly ? "，开始飞行后生效" : "，请先用 /fly 并开始飞行";
        msg(src, text, on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return 1;
    }



    /**
     * 所有指令都是权限等级 0 —— 谁都能用, 且不要求存档开作弊。
     * <p>
     * 这是个自用 mod, 指令只作用于使用者本人(飞行/无敌/光环/挖掘都是每玩家独立的),
     * 卡权限只会在单人没开作弊时把自己挡在外面。要收紧的话把这个数改成 2 就行。
     */
    private static final int LEVEL = 0;

    @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
    public static void optionalCommands(RegisterCommandsEvent event) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("psnpcdrop")) return;
        var root = event.getDispatcher().getRoot();
        var npcDrop = root.getChild("npcdrop");
        if (npcDrop != null) root.getChild("ub").addChild(npcDrop);
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();

        // ===== 仓库维护 =====
        d.register(Commands.literal("psreload").executes(PsCommands::reindex));
        d.register(Commands.literal("psreindex").executes(PsCommands::reindex));

        // 把附近容器里的东西一股脑收进仓库。
        // 无参 = 服务端加载范围内的全部容器; 带数字 = 指定半径; 再带一个词 = 只收方块 id 含该词的容器。
        for (String name : new String[] { "vacuum", "sweep" }) {
            d.register(
                Commands.literal(name)
                    .requires(s -> s.hasPermission(LEVEL))
                    .executes(ctx -> vacuum(ctx.getSource(), 0, null))
                    .then(
                        Commands.argument("范围", IntegerArgumentType.integer(1, 256))
                            .executes(
                                ctx -> vacuum(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "范围"), null))
                            .then(
                                Commands.argument("容器类型", StringArgumentType.word())
                                    .suggests(
                                        (ctx, b) -> SharedSuggestionProvider
                                            .suggest(ContainerVacuum.commonFilters(), b))
                                    .executes(
                                        ctx -> vacuum(
                                            ctx.getSource(),
                                            IntegerArgumentType.getInteger(ctx, "范围"),
                                            StringArgumentType.getString(ctx, "容器类型"))))));
        }

        // 界面模式: 普通终端 / 合成终端(多一个 3×3)。下次开界面生效。
        for (String name : new String[] { "psgrid", "pscraft" }) {
            d.register(
                Commands.literal(name)
                    .requires(s -> s.hasPermission(LEVEL))
                    .executes(ctx -> {
                        ServerPlayer p = ctx.getSource().getPlayerOrException();
                        return setCraftMode(ctx.getSource(), !StorageService.storage(p).craftMode());
                    })
                    .then(Commands.literal("on").executes(ctx -> setCraftMode(ctx.getSource(), true)))
                    .then(Commands.literal("off").executes(ctx -> setCraftMode(ctx.getSource(), false))));
        }

        // ===== 便捷指令 =====
        var noclip = Commands.literal("noclip").requires(PsCommands::isLocalOwner)
            .executes(ctx -> setNoClip(ctx.getSource(), null))
            .then(Commands.literal("on").executes(ctx -> setNoClip(ctx.getSource(), true)))
            .then(Commands.literal("off").executes(ctx -> setNoClip(ctx.getSource(), false)));
        d.register(Commands.literal("fly").requires(s -> s.hasPermission(LEVEL)).executes(PsCommands::fly).then(noclip));
        d.register(noclip);

        d.register(
            Commands.literal("flyspeed")
                .requires(s -> s.hasPermission(LEVEL))
                .then(
                    Commands.argument("倍数", FloatArgumentType.floatArg(0.1F, 50F))
                        .executes(ctx -> flySpeed(ctx.getSource(), FloatArgumentType.getFloat(ctx, "倍数")))));

        var god = Commands.literal("god").requires(s -> s.getEntity() instanceof ServerPlayer).executes(ctx -> {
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
                        .executes(ctx -> setGodAura(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "半径"))));
            }
            god = god.then(sub);
        }
        d.register(god);

        // 无参 = 开关切换(倍数保持上次设的); 带数字 = 设倍数并开启。
        // instabreak/insta 是老名字, 留着当别名, 免得改了手感肌肉记忆。
        for (String name : new String[] { "minespeed", "instabreak", "insta" }) {
            d.register(
                Commands.literal(name)
                    .requires(s -> s.hasPermission(LEVEL))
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

        d.register(Commands.literal("aura").requires(s -> s.getEntity() instanceof ServerPlayer)
            .executes(ctx -> setGod(ctx.getSource(), GodMode.AURA, null))
            .then(Commands.literal("on").executes(ctx -> setGod(ctx.getSource(), GodMode.AURA, true)))
            .then(Commands.literal("off").executes(ctx -> setGod(ctx.getSource(), GodMode.AURA, false)))
            .then(Commands.argument("半径", IntegerArgumentType.integer(1, 128))
                .executes(ctx -> setGodAura(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "半径")))));

        d.register(
            Commands.literal("repair")
                .requires(s -> s.hasPermission(LEVEL))
                .executes(ctx -> repairHeld(ctx.getSource()))
                .then(Commands.literal("all").executes(ctx -> repairAll(ctx.getSource())))
                .then(Commands.literal("eternal").executes(ctx -> toggleUnbreakable(ctx.getSource()))));

        for (String name : new String[] { "setcount", "count" }) d.register(
            Commands.literal(name)
                .requires(s -> s.hasPermission(LEVEL))
                .then(
                    Commands.argument("数量", IntegerArgumentType.integer(1, 127))
                        .executes(ctx -> setCount(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "数量")))));
        publish(event.getDispatcher(), d);
    }

    private static void msg(CommandSourceStack src, String text, ChatFormatting color) {
        src.sendSuccess(() -> Component.literal(text).withStyle(color), false);
    }

    // ===== 仓库 =====

    private static int reindex(CommandContext<CommandSourceStack> ctx)
        throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        int[] r = StorageService.reindex(p);
        msg(ctx.getSource(), "搜索索引重建完成: " + r[0] + " 项已更新" + (r[1] > 0 ? ", " + r[1] + " 项跳过" : ""),
            ChatFormatting.GREEN);
        return 1;
    }

    private static int vacuum(CommandSourceStack src, int radius, String filter)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ContainerVacuum.Result r = ContainerVacuum.run(p, radius, filter);
        if (r.stacks() == 0) {
            msg(src, "附近没有可收的容器", ChatFormatting.GRAY);
            return 0;
        }
        StorageService.refresh(p);
        msg(src, "已从 " + r.containers() + " 个容器收走 " + r.stacks() + " 组物品", ChatFormatting.GREEN);
        return r.stacks();
    }

    /** 切界面模式。改的是下次开界面用哪套槽位, 所以只能等下次开 —— 两端槽位数必须一致。 */
    private static int setCraftMode(CommandSourceStack src, boolean on)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        StorageService.storage(p).setCraftMode(on);
        StorageService.data(p).setDirty();
        msg(src, on ? "界面: 合成终端(下次打开生效)" : "界面: 普通终端(下次打开生效)",
            on ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
        return 1;
    }

    // ===== 便捷 =====

    private static int fly(CommandContext<CommandSourceStack> ctx)
        throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        Abilities a = p.getAbilities();
        a.mayfly = !a.mayfly;
        if (!a.mayfly) a.flying = false;
        FlightNoClip.update(p);
        p.onUpdateAbilities();
        msg(ctx.getSource(), "飞行: " + (a.mayfly ? "开" : "关"), a.mayfly ? ChatFormatting.GREEN : ChatFormatting.RED);
        return 1;
    }

    private static int flySpeed(CommandSourceStack src, float mult)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        p.getAbilities().setFlyingSpeed(0.05F * mult); // 0.05 是原版默认飞行速度
        p.onUpdateAbilities();
        msg(src, "飞行速度: " + mult + " 倍", ChatFormatting.GREEN);
        return 1;
    }

    /** /god 的六个子命令。声明顺序就是状态行里的显示顺序。 */
    private enum GodMode {

        DAMAGE("damage", PlayerStorage.GOD_DAMAGE, "免伤"),
        KILL("kill", PlayerStorage.GOD_KILL, "攻击必杀"),
        LUCK("luck", PlayerStorage.GOD_LUCK, "幸运"),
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
    private static int setGodAura(CommandSourceStack src, int radius) throws CommandSyntaxException {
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

        boolean on = changed == null ? s.anyGod() : s.god(changed.id);
        String what = changed == null ? "/god" : changed.label;
        String text = what + (on ? " 开" : " 关");
        // 范围击杀单看开关不够, 半径才是它实际的威力
        if (changed == GodMode.AURA && on) text += " " + s.auraRadius() + " 格";

        msg(src, text, on ? ChatFormatting.GREEN : ChatFormatting.GRAY);
        return 1;
    }

    /** multiplier 传 -1 表示"沿用上次设的倍数"。 */
    private static int setMineSpeed(CommandSourceStack src, boolean on, int multiplier)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (multiplier > 0) StorageService.storage(p).setMineSpeed(multiplier);
        StorageService.storage(p).setMineSpeedOn(on);
        StorageService.data(p).setDirty();
        MineSpeedHandler.sync(p); // 客户端也得知道, 否则两端算的破坏进度对不上
        msg(src, "挖掘: " + MineSpeedHandler.label(on, StorageService.storage(p).mineSpeed()),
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
        for (ItemStack st : p.getInventory().items) count += repairOne(st);
        for (ItemStack st : p.getInventory().armor) count += repairOne(st);
        for (ItemStack st : p.getInventory().offhand) count += repairOne(st);
        p.inventoryMenu.broadcastChanges();
        final int n = count;
        src.sendSuccess(() -> Component.literal("已修复 " + n + " 件装备").withStyle(ChatFormatting.GREEN), false);
        return count;
    }

    private static int repairOne(ItemStack st) {
        if (st.isEmpty() || !st.isDamageableItem() || st.getDamageValue() == 0) return 0;
        st.setDamageValue(0);
        return 1;
    }

    private static int toggleUnbreakable(CommandSourceStack src)
        throws CommandSyntaxException {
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

    private static int setCount(CommandSourceStack src, int n)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        ItemStack held = p.getMainHandItem();
        if (held.isEmpty()) {
            msg(src, "手里没拿物品", ChatFormatting.RED);
            return 0;
        }
        // 上限只能到 127: 1.20.1 的物品栈在网络上把数量写成一个字节, 再大客户端就显示错了
        held.setCount(n);
        p.inventoryMenu.broadcastChanges();
        msg(src, "已把手中物品数量改为 " + n, ChatFormatting.GREEN);
        return 1;
    }
}
