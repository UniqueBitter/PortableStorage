// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import ltd.mc233.PortableStorage;

/** 客户端 → 服务端的无参动作(开界面 / 一键收纳 / 切磁铁 / 切自动补货)。 */
public record PsActionPayload(int op) implements CustomPacketPayload {

    public static final int OPEN = 0;
    public static final int DEPOSIT_ALL = 1;
    public static final int CYCLE_MAGNET = 2;
    public static final int TOGGLE_RESTOCK = 3;

    public static final Type<PsActionPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath(PortableStorage.MODID, "action"));

    public static final StreamCodec<FriendlyByteBuf, PsActionPayload> STREAM_CODEC = StreamCodec
        .composite(ByteBufCodecs.VAR_INT, PsActionPayload::op, PsActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
