// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import ltd.mc233.server.FlightNoClip;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

import ltd.mc233.core.StorageService;
import ltd.mc233.menu.PortableStorageMenu;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.server.GodHandler;
import ltd.mc233.server.MagnetHandler;
import ltd.mc233.server.PsCommands;
import ltd.mc233.server.RestockHandler;

/**
 * 随身仓库 —— 一个纯粹的随身物品存储 mod。
 * <p>
 * 它不注册任何物品或方块: 仓库靠快捷键(默认 B)打开, 没有"终端"道具、也没有扩容券。
 * 容量无上限, 想存多少种物品都行。
 */
public final class PortableStorage implements ModInitializer {

    public static final String MODID = "portablestorage";
    public static final Logger LOG = LoggerFactory.getLogger("PortableStorage");

    /** 本 mod 唯一的注册内容: 打开仓库界面用的 MenuType。 */
    public static final MenuType<PortableStorageMenu> STORAGE_MENU = Registry.register(
        BuiltInRegistries.MENU,
        new ResourceLocation(MODID, "storage"),
        new MenuType<>(PortableStorageMenu::new, FeatureFlags.VANILLA_SET));

    public static Component title() {
        return Component.translatable("container.portablestorage.storage");
    }

    @Override
    public void onInitialize() {
        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
            FlightNoClip.forget(handler.player));
        PsConfig.load();
        PsNetwork.registerServer();
        PsCommands.register();
        GodHandler.register();

        // Fabric 没有"每玩家 tick"事件, 只有整个服务端的, 所以这三个处理器各自遍历在线玩家。
        // 磁铁和补货还各自降频到每 3 tick 才真干活; 遍历一遍在线玩家的开销可以忽略。
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            MagnetHandler.tick(server);
            RestockHandler.tick(server);
            GodHandler.tick(server);
        });
        // 这两处都按 UUID 记着每个玩家的运行时状态(补货的背包快照、界面的搜索词/翻页位置),
        // 不随存档走。公服上人来人往, 下线不清就是纯增长, 所以在这里一并丢掉。
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            RestockHandler.forget(handler.player.getUUID());
            StorageService.forget(handler.player.getUUID());
        });

        preloadHotPathClasses();
    }

    /**
     * 把 tick / 按键路径上会用到的类提前加载好。
     * <p>
     * 类是<b>用到才加载</b>的, 而开发时经常在游戏运行中把 jar 换掉 —— 一换, 所有还没加载过的类
     * 就再也读不出来了(`ClassNotFoundException`), 表现为"某个功能突然失灵"。磁铁就中过两次招:
     * 它的 MagnetRouter 要等玩家第一次按 K 才加载, 正好落在替换之后。
     * <p>
     * 在这里一次性加载完, 这类问题就不会再出现。开销是启动时几毫秒。
     */
    private static void preloadHotPathClasses() {
        String[] classes = { "ltd.mc233.core.MagnetRouter", "ltd.mc233.core.MagnetRouter$Split",
            "ltd.mc233.core.ItemIndexer", "ltd.mc233.core.ItemIndexer$Index", "ltd.mc233.core.StorageService",
            "ltd.mc233.core.PinInUtil", "ltd.mc233.data.StackKey", "ltd.mc233.data.StorageEntry",
            "ltd.mc233.data.PlayerStorage", "ltd.mc233.data.StorageSavedData", "ltd.mc233.server.MagnetHandler",
            "ltd.mc233.server.RestockHandler", "ltd.mc233.server.GodHandler",
            // 拼音引擎: 它在网络线程里首次加载, 是最容易踩到上述问题的地方
            "me.towdium.pinin.PinIn" };
        for (String name : classes) {
            try {
                Class.forName(name, true, PortableStorage.class.getClassLoader());
            } catch (Throwable t) {
                LOG.warn("预加载类失败: {}", name, t);
            }
        }
        // 真跑一次拼音匹配, 把 PinIn 内部那一串惰性初始化的类也一并带起来
        try {
            ltd.mc233.core.PinInUtil.matches("测试", "cs");
        } catch (Throwable ignored) {
            // 预热失败不影响功能, 大不了第一次搜索慢一点
        }
    }
}
