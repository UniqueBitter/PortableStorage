package ltd.mc233;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import ltd.mc233.menu.PortableStorageMenu;
import ltd.mc233.net.PsNetwork;
import ltd.mc233.server.AuraHandler;
import ltd.mc233.server.GodHandler;
import ltd.mc233.server.InstaBreakHandler;
import ltd.mc233.server.MagnetHandler;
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
        .register("storage", () -> new MenuType<>(PortableStorageMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static Component title() {
        return Component.translatable("container.portablestorage.storage");
    }

    public PortableStorage() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        MENUS.register(modBus);
        modBus.addListener(PsNetwork::onCommonSetup);

        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, PsConfig.COMMON_SPEC);
        ModLoadingContext.get().registerConfig(ModConfig.Type.CLIENT, PsConfig.CLIENT_SPEC);

        IEventBus forgeBus = MinecraftForge.EVENT_BUS;
        forgeBus.register(PsCommands.class);
        forgeBus.register(GodHandler.class);
        forgeBus.register(MagnetHandler.class);
        forgeBus.register(RestockHandler.class);
        forgeBus.register(InstaBreakHandler.class); // 两端都要挂: 挖掘速度客户端也得算
        forgeBus.register(AuraHandler.class);
    }
}
