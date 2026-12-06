// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.resources.ResourceLocation;

import ltd.mc233.PortableStorage;

public final class ItemNbtGuiPackets {
    public static final ResourceLocation OPEN = new ResourceLocation(PortableStorage.MODID, "item_nbt_open");
    public static final ResourceLocation SAVE = new ResourceLocation(PortableStorage.MODID, "item_nbt_save");
    public static final ResourceLocation RESULT = new ResourceLocation(PortableStorage.MODID, "item_nbt_result");
    // 给 1.20.2 的客户端自定义数据包留出 UTF-8 编码与包头空间。
    public static final int MAX_TEXT = 8_000;

    private ItemNbtGuiPackets() {}

    public static boolean canParse(String text) {
        if (text.length() > MAX_TEXT) return false;
        // 在递归的原版 SNBT 解析器之前检查嵌套深度。引号中的括号只是文字。
        int depth = 0;
        char quote = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '{' || c == '[') {
                if (++depth > 128) return false;
            } else if (c == '}' || c == ']') {
                depth--;
            }
        }
        return true;
    }
}
