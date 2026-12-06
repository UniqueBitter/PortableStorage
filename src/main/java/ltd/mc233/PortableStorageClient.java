// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.screenhandler.v1.ScreenRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;

import ltd.mc233.client.BlockHighlights;
import ltd.mc233.client.PortableStorageScreen;
import ltd.mc233.client.PsClientNetwork;
import ltd.mc233.net.PickFromStorageMsg;
import ltd.mc233.net.PsActionMsg;

/** 客户端入口: 快捷键、界面、以及每 tick 的按键检测。 */
public final class PortableStorageClient implements ClientModInitializer {

    private static final String CATEGORY = "key.categories.portablestorage";

    public static final KeyMapping OPEN = key("key.portablestorage.open", GLFW.GLFW_KEY_B);
    public static final KeyMapping MAGNET = key("key.portablestorage.magnet", GLFW.GLFW_KEY_K);
    public static final KeyMapping DEPOSIT_ALL = key("key.portablestorage.depositall", GLFW.GLFW_KEY_F);

    public static final KeyMapping HIGHLIGHT_MENU = key("key.portablestorage.highlightmenu", GLFW.GLFW_KEY_O);
    public static final KeyMapping PICK_HIGHLIGHT = key("key.portablestorage.pickhighlight", GLFW.GLFW_KEY_V);

    private static KeyMapping key(String name, int defaultKey) {
        return new KeyMapping(name, InputConstants.Type.KEYSYM, defaultKey, CATEGORY);
    }

    /** 中键的上升沿检测状态, 见 {@link #tryPickFromStorage}。 */
    private static boolean pickWasDown;

    @Override
    public void onInitializeClient() {
        // 注册后会出现在"控制"设置里, 玩家可自行改键(所以默认 B/K/F 不写死)
        KeyBindingHelper.registerKeyBinding(HIGHLIGHT_MENU);
        KeyBindingHelper.registerKeyBinding(PICK_HIGHLIGHT);
        KeyBindingHelper.registerKeyBinding(OPEN);
        KeyBindingHelper.registerKeyBinding(MAGNET);
        KeyBindingHelper.registerKeyBinding(DEPOSIT_ALL);

        ScreenRegistry.register(PortableStorage.STORAGE_MENU, PortableStorageScreen::new);
        PsClientNetwork.registerReceivers();
        ltd.mc233.client.ItemGlowRenderer.register();
        ltd.mc233.client.ContainerGlowRenderer.register();
        BlockHighlights.register();

        ClientTickEvents.END_CLIENT_TICK.register(PortableStorageClient::onClientTick);
    }

    /**
     * 键盘只有客户端有, 所以按键检测只能在这; 检测到就发个包让服务端去干活。
     * 用每 tick 轮询 consumeClick 而不是按键事件: 这样长按/连点的判定跟原版一致。
     */
    private static void onClientTick(Minecraft mc) {
        if (mc.player == null || mc.screen != null) return;

        while (OPEN.consumeClick()) PsClientNetwork.toServer(new PsActionMsg(PsActionMsg.OPEN));
        while (MAGNET.consumeClick()) PsClientNetwork.toServer(new PsActionMsg(PsActionMsg.CYCLE_MAGNET));
        while (DEPOSIT_ALL.consumeClick()) PsClientNetwork.toServer(new PsActionMsg(PsActionMsg.DEPOSIT_ALL));

        // 中键取方块。这里用 isDown() 自己判上升沿, 而不是 consumeClick() ——
        // consumeClick 会把这一下吃掉, 原版就收不到、"背包里有就换到快捷栏"那套逻辑会失效。
        boolean pickDown = mc.options.keyPickItem.isDown();
        if (pickDown && !pickWasDown) tryPickFromStorage(mc);
        pickWasDown = pickDown;
    }

    /**
     * 中键指着一个方块时: 背包里没有, 就从随身仓库掏一组出来。
     * <p>
     * 背包里<b>有</b>的情况不插手 —— 那是原版自己的活(把它换到快捷栏), 我们再掺一脚只会打架。
     * 创造模式也不插手, 原版本来就直接给。
     */
    private static void tryPickFromStorage(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (mc.player.isCreative()) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || mc.hitResult.getType() != HitResult.Type.BLOCK) return;

        BlockPos pos = hit.getBlockPos();
        BlockState state = mc.level.getBlockState(pos);
        if (state.isAir()) return;

        // 用原版那套"这个方块对应哪件物品"的规则, 台阶/作物/含水方块之类的特例才不会取错。
        // Forge 那边是 BlockState 上带 HitResult 的四参重载(能区分双台阶点上/下半), 原版只有
        // Block 上这个三参的 —— 差别仅在极个别方块上, 不值得为它写一套自己的判定。
        ItemStack wanted = state.getBlock().getCloneItemStack(mc.level, pos, state);
        if (wanted.isEmpty()) return;
        if (mc.player.inventory.findSlotMatchingItem(wanted) != -1) return; // 背包里有 → 交给原版

        PsClientNetwork.toServer(new PickFromStorageMsg(wanted));
    }
}
