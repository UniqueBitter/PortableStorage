// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.client;

import org.lwjgl.glfw.GLFW;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import ltd.mc233.PortableStorage;

/** 客户端的启动期注册: 快捷键 + 界面。 */
@Mod.EventBusSubscriber(modid = PortableStorage.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class PsClient {

    private PsClient() {}

    private static final String CATEGORY = "key.categories.portablestorage";

    public static final KeyMapping OPEN = key("key.portablestorage.open", GLFW.GLFW_KEY_B);
    public static final KeyMapping MAGNET = key("key.portablestorage.magnet", GLFW.GLFW_KEY_K);
    public static final KeyMapping DEPOSIT_ALL = key("key.portablestorage.depositall", GLFW.GLFW_KEY_F);
    /**
     * 收取附近容器。默认<b>不绑定</b> —— 这一下会掏空加载范围内的所有容器, 威力太大,
     * 不该让人误触; 想用的自己去控制设置里挑个键。
     */
    public static final KeyMapping VACUUM = key("key.portablestorage.vacuum", GLFW.GLFW_KEY_UNKNOWN);

    private static KeyMapping key(String name, int defaultKey) {
        return new KeyMapping(name, KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, defaultKey, CATEGORY);
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        // 注册后会出现在"控制"设置里, 玩家可自行改键(所以默认 B/K/F 不写死)
        event.register(OPEN);
        event.register(BlockHighlights.MENU);
        event.register(MAGNET);
        event.register(DEPOSIT_ALL);
        event.register(VACUUM);
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(
            () -> MenuScreens.register(PortableStorage.STORAGE_MENU.get(), PortableStorageScreen::new));
    }
}
