// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import java.util.List;
import ltd.mc233.PortableStorage;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record StoragePagePayload(int menuId, int total, int offset, List<Row> rows) implements CustomPacketPayload {
    public record Row(long id, ItemStack stack, long count) {}

    public static final Type<StoragePagePayload> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath(PortableStorage.MODID, "storage_page"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Row> ROW = StreamCodec.composite(
        ByteBufCodecs.VAR_LONG, Row::id, ItemStack.STREAM_CODEC, Row::stack,
        ByteBufCodecs.VAR_LONG, Row::count, Row::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, StoragePagePayload> CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT, StoragePagePayload::menuId, ByteBufCodecs.VAR_INT, StoragePagePayload::total,
        ByteBufCodecs.VAR_INT, StoragePagePayload::offset, ROW.apply(ByteBufCodecs.list(54)), StoragePagePayload::rows,
        StoragePagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
