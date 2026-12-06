// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import ltd.mc233.menu.PortableStorageMenu;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.server.AuraHandler;
import ltd.mc233.server.GodHandler;
import ltd.mc233.server.MagnetHandler;
import ltd.mc233.server.MineSpeedHandler;
import ltd.mc233.server.PsCommands;
import ltd.mc233.server.RestockHandler;

/**
 * 随身仓库 —— 一个纯粹的随身物品存储 mod。
 * <p>
 * 它不注册任何物品或方块: 仓库靠快捷键(默认 B)打开, 没有"终端"道具、也没有扩容券。
 * 容量无上限, 想存多少种物品都行。
 */
@Mod(PortableStorage.MODID)
public final class PortableStorage {

    public static final String MODID = "portablestorage";
    public static final Logger LOG = LogUtils.getLogger();

    /** 本 mod 唯一的注册内容: 打开仓库界面用的 MenuType。 */
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister
        .create(ForgeRegistries.MENU_TYPES, MODID);

    public static final RegistryObject<MenuType<PortableStorageMenu>> STORAGE_MENU = MENUS
        .register(
            "storage",
            // 用 Forge 那个带附加数据的工厂, 好让"普通/合成"模式跟着开界面的包一起过去。
            // 仍然只有这一个 MenuType —— 合成模式不额外注册东西。
            () -> IForgeMenuType.create((id, inv, buf) -> new PortableStorageMenu(id, inv, buf.readBoolean())));

    public static Component title() {
        return Component.translatable("container.portablestorage.storage");
    }

    public PortableStorage() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        MENUS.register(modBus);
        modBus.addListener(PsNetwork::onCommonSetup);
        modBus.addListener(PortableStorage::onCommonSetup);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, PsConfig.COMMON_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, PsConfig.CLIENT_SPEC);

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.register(PsCommands.class);
        forgeBus.addListener((net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)
                ltd.mc233.server.FlightNoClip.forget(player);
        });
        forgeBus.register(GodHandler.class);
        forgeBus.register(MagnetHandler.class);
        forgeBus.register(RestockHandler.class);
        forgeBus.register(MineSpeedHandler.class); // 两端都要挂: 挖掘速度客户端也得算
        forgeBus.register(AuraHandler.class);
    }

    private static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(PortableStorage::preloadHotPathClasses);
    }

    /**
     * 把 tick / 按键路径上会用到的类提前加载好。
     * <p>
     * Forge 是<b>用到才加载</b>类的, 而开发时经常在游戏运行中把 jar 换掉 —— 一换, 所有还没加载过的类
     * 就再也读不出来了(`ClassNotFoundException`), 表现为"某个功能突然失灵"。磁铁就中过两次招:
     * 它的 MagnetRouter 要等玩家第一次按 K 才加载, 正好落在替换之后。
     * <p>
     * 在这里一次性加载完, 这类问题就不会再出现。开销是启动时几毫秒。
     */
    private static void preloadHotPathClasses() {
        String[] classes = { "ltd.mc233.core.MagnetRouter", "ltd.mc233.core.MagnetRouter$Split",
            "ltd.mc233.core.ItemIndexer", "ltd.mc233.core.ItemIndexer$Index", "ltd.mc233.core.StorageService",
            "ltd.mc233.core.PinInUtil", "ltd.mc233.core.ClientFlags", "ltd.mc233.data.StackKey",
            "ltd.mc233.data.StorageEntry", "ltd.mc233.data.PlayerStorage", "ltd.mc233.data.StorageSavedData",
            "ltd.mc233.server.MagnetHandler", "ltd.mc233.server.RestockHandler", "ltd.mc233.server.AuraHandler",
            "ltd.mc233.server.MineSpeedHandler", "ltd.mc233.server.GodHandler", "ltd.mc233.compat.CnpcCompat",
            "ltd.mc233.compat.CnpcTradeCache", "ltd.mc233.compat.StorageItemSource",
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
