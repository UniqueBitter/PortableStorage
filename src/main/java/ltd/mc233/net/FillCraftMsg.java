// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.ChatFormatting;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraftforge.network.NetworkEvent;

import ltd.mc233.menu.PortableStorageMenu;

/**
 * 客户端 → 服务端: 在 JEI 里点了配方的 "+", 请求把料从随身仓库摆进 3×3。
 * <p>
 * 只发一个配方 id, 不发配料清单。配料的匹配全在服务端做 —— 客户端压根不知道仓库里有什么
 * (它只拿到当前那一页), 让它挑料就得先把上万种物品同步过去。服务端手里既有配方表又有仓库,
 * 一步到位。
 */
public record FillCraftMsg(ResourceLocation recipeId, boolean maxTransfer) {

    public static void encode(FillCraftMsg msg, FriendlyByteBuf buf) {
        buf.writeResourceLocation(msg.recipeId);
        buf.writeBoolean(msg.maxTransfer);
    }

    public static FillCraftMsg decode(FriendlyByteBuf buf) {
        return new FillCraftMsg(buf.readResourceLocation(), buf.readBoolean());
    }

    public static void handle(FillCraftMsg msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ServerPlayer player = ctx.get().getSender();
            if (player == null) return;
            if (!(player.containerMenu instanceof PortableStorageMenu menu) || !menu.craftMode()) return;

            Optional<? extends Recipe<?>> found = player.level().getRecipeManager().byKey(msg.recipeId);
            if (found.isEmpty() || !(found.get() instanceof CraftingRecipe recipe)) return;

            if (!menu.fillFromRecipe(player, recipe, msg.maxTransfer)) {
                // 客户端没有仓库数据, 判断不了够不够, JEI 那个 "+" 只能一直是可点的。
                // 所以点不动时得由服务端说一声, 否则表现为"点了没反应"。
                player.sendSystemMessage(Component.literal("仓库和背包里凑不齐这个配方").withStyle(ChatFormatting.YELLOW));
            }
        });
        ctx.get().setPacketHandled(true);
    }
}
