// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import ltd.mc233.PortableStorage;

/**
 * 客户端 → 服务端: 对仓库某一行(或整个背包)的操作。
 * 带上当前搜索词与页偏移, 服务端处理完顺手把同一页刷新回来。
 */
public record StorageActionPayload(int action, long id, String keyword, int offset) implements CustomPacketPayload {

    public static final int TAKE_STACK = 0; // 取一组到光标
    public static final int TAKE_ONE = 1; // 取一个到光标
    public static final int TAKE_TO_INV = 2; // 取一组直接进背包
    public static final int DEPOSIT_CURSOR = 3; // 光标上的整组存入
    public static final int QUICK_DEPOSIT_ALL = 4; // 全部收纳(锁定格除外)
    public static final int QUICK_STACK = 5; // 只补充仓库已有种类
    public static final int TOGGLE_STACK_MODE = 6; // 切换收纳模式(不执行收纳)

    public static final Type<StorageActionPayload> TYPE = new Type<>(
        ResourceLocation.fromNamespaceAndPath(PortableStorage.MODID, "storage_action"));

    public static final StreamCodec<FriendlyByteBuf, StorageActionPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.VAR_INT,
        StorageActionPayload::action,
        ByteBufCodecs.VAR_LONG,
        StorageActionPayload::id,
        ByteBufCodecs.stringUtf8(256),
        StorageActionPayload::keyword,
        ByteBufCodecs.VAR_INT,
        StorageActionPayload::offset,
        StorageActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
