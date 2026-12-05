// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import ltd.mc233.PortableStorage;

/**
 * 客户端 → 服务端: 要一页仓库内容。
 *
 * @param sort -1 = 用服务端记住的排序; 0..7 = 显式指定并记住
 * @param tab  -2 = 用服务端记住的标签; -1 = 全部; 0 = 未分类; >=1 = 自定义标签
 */
public record QueryPagePayload(String keyword, int offset, int limit, int sort, int tab)
    implements CustomPacketPayload {

    public static final Type<QueryPagePayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath(PortableStorage.MODID, "query_page"));

    public static final StreamCodec<FriendlyByteBuf, QueryPagePayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.stringUtf8(256),
        QueryPagePayload::keyword,
        ByteBufCodecs.VAR_INT,
        QueryPagePayload::offset,
        ByteBufCodecs.VAR_INT,
        QueryPagePayload::limit,
        ByteBufCodecs.VAR_INT,
        QueryPagePayload::sort,
        ByteBufCodecs.VAR_INT,
        QueryPagePayload::tab,
        QueryPagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
