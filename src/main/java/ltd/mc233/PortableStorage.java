package ltd.mc233;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import ltd.mc233.menu.PortableStorageMenu;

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
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<PortableStorageMenu>> STORAGE_MENU = MENUS
        .register("storage", () -> new MenuType<>(PortableStorageMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final Component TITLE = Component.translatable("container.portablestorage.storage");

    public PortableStorage(IEventBus modBus, ModContainer container) {
        MENUS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, PsConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, PsConfig.CLIENT_SPEC);
    }
}
