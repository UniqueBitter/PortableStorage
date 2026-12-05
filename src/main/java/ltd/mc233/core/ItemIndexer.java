// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.core;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 给一件物品算出搜索索引: 显示名 + 完整提示框文字, 都转小写、去掉颜色码。
 * <p>
 * 用整个 tooltip 而不只是 display.Lore, 是为了让附魔、属性、耐久等由 mod 动态加的行也能被搜到。
 */
public final class ItemIndexer {

    private ItemIndexer() {}

    public record Index(String name, String lore) {}

    public static Index index(ItemStack stack, Player player) {
        String name = clean(stack.getHoverName().getString());

        String lore;
        try {
            List<Component> lines = stack
                .getTooltipLines(Item.TooltipContext.of(player.level()), player, TooltipFlag.NORMAL);
            StringBuilder sb = new StringBuilder();
            for (int i = 1; i < lines.size(); i++) { // 第 0 行是名字, 已单独索引
                sb.append(lines.get(i).getString()).append(' ');
            }
            lore = clean(sb.toString());
        } catch (Throwable t) {
            // 某些 mod 的 tooltip 会摸客户端字段, 在服务端算会炸 —— 炸了就只索引名字, 不影响仓库可用
            lore = "";
        }
        return new Index(name, lore);
    }

    private static String clean(String s) {
        if (s == null) return "";
        String stripped = ChatFormatting.stripFormatting(s);
        return stripped == null ? "" : stripped.toLowerCase();
    }
}
