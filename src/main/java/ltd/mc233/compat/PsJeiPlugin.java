// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.compat;

import java.util.Optional;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.crafting.CraftingRecipe;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandler;
import mezz.jei.api.recipe.transfer.IRecipeTransferHandlerHelper;
import mezz.jei.api.registration.IRecipeTransferRegistration;

import ltd.mc233.PortableStorage;
import ltd.mc233.menu.PortableStorageMenu;
import ltd.mc233.net.FillCraftMsg;
import ltd.mc233.net.PsNetwork;

/**
 * JEI 集成: 在合成终端里点配方的 "+", 直接从随身仓库把料摆好。
 * <p>
 * <b>没装 JEI 时这个类根本不会被加载</b> —— 它只被 JEI 自己的 {@code @JeiPlugin} 扫描找到,
 * mod 里没有任何地方引用它。所以 JEI 是纯编译期依赖(compileOnly), 不打进产物, 也不构成运行时依赖。
 */
@JeiPlugin
public class PsJeiPlugin implements IModPlugin {

    private static final ResourceLocation UID = new ResourceLocation(PortableStorage.MODID, "jei");

    @Override
    public ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        registration.addRecipeTransferHandler(new CraftingTransfer(registration.getTransferHelper()),
            RecipeTypes.CRAFTING);
    }

    /**
     * 只负责把"玩家想要这个配方"这件事发给服务端, 自己不搬任何物品。
     * <p>
     * 不能像原版那样让 JEI 自动搬 —— JEI 那套只会在<b>已有的 Slot 之间</b>移动物品,
     * 而料在随身仓库里, 那儿根本没有 Slot。
     */
    private record CraftingTransfer(IRecipeTransferHandlerHelper helper)
        implements IRecipeTransferHandler<PortableStorageMenu, CraftingRecipe> {

        @Override
        public Class<? extends PortableStorageMenu> getContainerClass() {
            return PortableStorageMenu.class;
        }

        @Override
        public Optional<MenuType<PortableStorageMenu>> getMenuType() {
            return Optional.of(PortableStorage.STORAGE_MENU.get());
        }

        @Override
        public RecipeType<CraftingRecipe> getRecipeType() {
            return RecipeTypes.CRAFTING;
        }

        @Override
        public IRecipeTransferError transferRecipe(PortableStorageMenu menu, CraftingRecipe recipe,
            IRecipeSlotsView slots, Player player, boolean maxTransfer, boolean doTransfer) {
            if (!menu.craftMode()) {
                return helper.createUserErrorWithTooltip(Component.literal("先用 /psgrid 切到合成终端"));
            }
            // 返回 null = 没问题, 允许点。客户端没有仓库数据, 判断不了料够不够,
            // 所以只能一律放行, 真凑不齐时由服务端回一句话(见 FillCraftMsg)。
            if (doTransfer) PsNetwork.toServer(new FillCraftMsg(recipe.getId(), maxTransfer));
            return null;
        }
    }
}
