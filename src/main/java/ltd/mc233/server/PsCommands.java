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

/** 服务端指令。/glow 是纯客户端显示, 注册在客户端那边(见 PsClientEvents)。 */
public final class PsCommands {

    private PsCommands() {}

    /**
     * 所有指令都是权限等级 0 —— 谁都能用, 且不要求存档开作弊。
     * <p>
     * 这是个自用 mod, 指令只作用于使用者本人(飞行/无敌/光环/挖掘都是每玩家独立的),
     * 卡权限只会在单人没开作弊时把自己挡在外面。要收紧的话把这个数改成 2 就行。
     */
    private static final int LEVEL = 0;

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> d = event.getDispatcher();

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
        d.register(Commands.literal("fly").requires(s -> s.hasPermission(LEVEL)).executes(PsCommands::fly));

        d.register(
            Commands.literal("flyspeed")
                .requires(s -> s.hasPermission(LEVEL))
                .then(
                    Commands.argument("倍数", FloatArgumentType.floatArg(0.1F, 50F))
                        .executes(ctx -> flySpeed(ctx.getSource(), FloatArgumentType.getFloat(ctx, "倍数")))));

        d.register(Commands.literal("god").requires(s -> s.hasPermission(LEVEL)).executes(PsCommands::god));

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

        // 无参 = 开关切换(半径保持上次设的); 带数字 = 设半径并开启。
        d.register(
            Commands.literal("aura")
                .requires(s -> s.hasPermission(LEVEL))
                .executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    return setAura(ctx.getSource(), !StorageService.storage(p).auraOn(), -1);
                })
                .then(Commands.literal("off").executes(ctx -> setAura(ctx.getSource(), false, -1)))
                .then(Commands.literal("on").executes(ctx -> setAura(ctx.getSource(), true, -1)))
                .then(
                    Commands.argument("半径", IntegerArgumentType.integer(1, 128))
                        .executes(
                            ctx -> setAura(ctx.getSource(), true, IntegerArgumentType.getInteger(ctx, "半径")))));

        d.register(
            Commands.literal("repair")
                .requires(s -> s.hasPermission(LEVEL))
                .executes(ctx -> repairHeld(ctx.getSource()))
                .then(Commands.literal("all").executes(ctx -> repairAll(ctx.getSource())))
                .then(Commands.literal("eternal").executes(ctx -> toggleUnbreakable(ctx.getSource()))));

        d.register(
            Commands.literal("setcount")
                .requires(s -> s.hasPermission(LEVEL))
                .then(
                    Commands.argument("数量", IntegerArgumentType.integer(1, 127))
                        .executes(ctx -> setCount(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "数量")))));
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

    private static int god(CommandContext<CommandSourceStack> ctx)
        throws CommandSyntaxException {
        ServerPlayer p = ctx.getSource().getPlayerOrException();
        boolean on = !GodHandler.isGod(p);
        GodHandler.setGod(p, on);
        msg(ctx.getSource(), "无敌: " + (on ? "开" : "关"), on ? ChatFormatting.GREEN : ChatFormatting.RED);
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

    /** radius 传 -1 表示"沿用上次设的半径"。 */
    private static int setAura(CommandSourceStack src, boolean on, int radius)
        throws CommandSyntaxException {
        ServerPlayer p = src.getPlayerOrException();
        if (radius > 0) StorageService.storage(p).setAuraRadius(radius);
        StorageService.storage(p).setAuraOn(on);
        StorageService.data(p).setDirty();
        msg(src, on ? "光环: " + StorageService.storage(p).auraRadius() + " 格" : "光环: 关",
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
