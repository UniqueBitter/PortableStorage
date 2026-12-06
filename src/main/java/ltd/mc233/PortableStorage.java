// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeModificationEvent;
import ltd.mc233.server.GodHandler;
import ltd.mc233.server.PsCommands;
import ltd.mc233.net.QueryPagePayload;
import ltd.mc233.net.StoragePagePayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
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

    private static final DeferredRegister<Attribute> ATTRIBUTES = DeferredRegister.create(Registries.ATTRIBUTE, MODID);
    public static final DeferredHolder<Attribute, Attribute> MINING_SPEED = ATTRIBUTES.register(
        "mining_speed", () -> new RangedAttribute("attribute.portablestorage.mining_speed", 0, 0, 10000).setSyncable(true));

    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<PortableStorageMenu>> STORAGE_MENU = MENUS
        .register("storage", () -> new MenuType<>(PortableStorageMenu::new, FeatureFlags.DEFAULT_FLAGS));

    public static final Component TITLE = Component.translatable("container.portablestorage.storage");

    public PortableStorage(IEventBus modBus, ModContainer container) {
        modBus.addListener(PortableStorage::registerPages);
        ATTRIBUTES.register(modBus);
        modBus.addListener((EntityAttributeModificationEvent event) -> event.add(EntityType.PLAYER, MINING_SPEED));
        NeoForge.EVENT_BUS.addListener(PsCommands::register);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> {
            if (e.getEntity() instanceof ServerPlayer player) ltd.mc233.server.FlightNoClip.forget(player);
        });
        NeoForge.EVENT_BUS.addListener(GodHandler::onIncomingDamage);
        NeoForge.EVENT_BUS.addListener(GodHandler::onDamage);
        NeoForge.EVENT_BUS.addListener(GodHandler::onTick);
        NeoForge.EVENT_BUS.addListener(GodHandler::onBreakSpeed);
        NeoForge.EVENT_BUS.addListener(GodHandler::onHarvest);
        MENUS.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, PsConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, PsConfig.CLIENT_SPEC);
    }

    private static void registerPages(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("1");
        registrar.playToServer(QueryPagePayload.TYPE, QueryPagePayload.STREAM_CODEC, (query, context) -> {
            if (context.player() instanceof ServerPlayer p && p.containerMenu instanceof PortableStorageMenu menu) {
                menu.sendPage(p, query);
            }
        });
        registrar.playToClient(StoragePagePayload.TYPE, StoragePagePayload.CODEC, (page, context) -> {
            if (context.player().containerMenu instanceof PortableStorageMenu menu && menu.containerId == page.menuId()) {
                menu.acceptPage(page);
            }
        });
    }
}
