// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.data;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * 全服所有玩家的随身仓库, 随存档一起保存。
 * <p>
 * 落盘位置: <存档>/data/portablestorage.dat(主世界的 DimensionDataStorage)。
 * 玩家的个人偏好(锁定格/收纳模式/当前标签/排序/磁铁档位/无敌)也一并放这里 —— 好处是死亡、
 * 换维度、重连都不会丢, 不用去动玩家实体的 persistent NBT。
 */
public final class StorageSavedData extends SavedData {

    private static final String FILE_ID = "portablestorage";

    private final Map<UUID, PlayerStorage> players = new HashMap<>();

    public StorageSavedData() {}

    public static SavedData.Factory<StorageSavedData> factory() {
        return new SavedData.Factory<>(StorageSavedData::new, StorageSavedData::load, null);
    }

    /** 统一挂在主世界上, 这样任何维度里拿到的都是同一份数据。 */
    public static StorageSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(factory(), FILE_ID);
    }

    public static StorageSavedData get(ServerPlayer player) {
        return get(player.server);
    }

    /** 取该玩家的仓库(没有就现开一个)。注意: 调用方改完数据要记得 {@link #setDirty()}。 */
    public PlayerStorage of(UUID uuid) {
        return players.computeIfAbsent(uuid, u -> new PlayerStorage());
    }

    public PlayerStorage of(Player player) {
        return of(player.getUUID());
    }

    // ===== 存档 =====

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Map.Entry<UUID, PlayerStorage> e : players.entrySet()) {
            CompoundTag pt = e.getValue().save(registries);
            pt.putUUID("Player", e.getKey());
            list.add(pt);
        }
        tag.put("Players", list);
        return tag;
    }

    private static StorageSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        StorageSavedData data = new StorageSavedData();
        ListTag list = tag.getList("Players", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CompoundTag pt = list.getCompound(i);
            if (!pt.hasUUID("Player")) continue;
            data.players.put(pt.getUUID("Player"), PlayerStorage.load(pt, registries));
        }
        return data;
    }
}
