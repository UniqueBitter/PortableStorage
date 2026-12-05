// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.server;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import ltd.mc233.core.StorageService;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.SetNbtFunction;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

public final class Att2MobDrops {
    private static final Set<String> EQUIPMENT = Set.of("armor", "meleeWeapon", "rangeWeapon");
    private static final Set<String> RARITIES = Set.of("rar", "epi", "epi_set", "leg", "leg_armset", "myt", "ult");
    private static final Map<LootPool, Optional<LootPool>> VARIANTS = Collections.synchronizedMap(new WeakHashMap<>());

    private Att2MobDrops() {}

    public static boolean tryDrop(LootPool pool, Consumer<ItemStack> output, LootContext context) {
        if (!(context.getParamOrNull(LootContextParams.THIS_ENTITY) instanceof Mob mob)
            || !(context.getParamOrNull(LootContextParams.KILLER_ENTITY) instanceof ServerPlayer killer)) return false;
        ResourceLocation id = mob.getLootTable();
        if (!id.getNamespace().equals("att2") || !id.getPath().startsWith("entities/")) return false;
        LootTable table = context.getResolver().getLootTable(id);
        if (!context.hasVisitedElement(LootContext.createVisitedEntry(table)) || !table.pools.contains(pool)
            || !StorageService.storage(killer).godLuck()) return false;

        Optional<LootPool> variant = VARIANTS.computeIfAbsent(pool, Att2MobDrops::variant);
        if (variant.isEmpty()) return false;
        // 副本不在原表的 pools 中，直接走原版的 rolls、空抽、权重选择和物品生成。
        variant.get().addRandomItems(output, context);
        return true;
    }

    private static Optional<LootPool> variant(LootPool pool) {
        List<LootPoolEntryContainer> entries = new ArrayList<>(pool.entries);
        boolean changed = false;
        for (int i = 0; i < entries.size(); i++) {
            if (!(entries.get(i) instanceof LootItem item) || !isRareEquipment(item.functions)) continue;
            for (int j = 0; j < item.conditions.size(); j++) {
                if (!(item.conditions.get(j) instanceof LootItemRandomChanceCondition chance)) continue;
                float p = chance.probability();
                if (!(p > 0 && p < 1)) continue;
                // 小概率最多相对增加 25%。越接近必掉，加成越小。
                float boosted = Math.min(Math.nextDown(1.0f), p + 0.25f * p * (1 - p));
                List<LootItemCondition> conditions = new ArrayList<>(item.conditions);
                conditions.set(j, new LootItemRandomChanceCondition(boosted));
                entries.set(i, new LootItem(item.item, item.weight, item.quality, conditions, item.functions));
                changed = true;
                break;
            }
        }
        return changed ? Optional.of(new LootPool(entries, pool.conditions, pool.functions, pool.rolls, pool.bonusRolls))
            : Optional.empty();
    }

    private static boolean isRareEquipment(List<LootItemFunction> functions) {
        for (LootItemFunction function : functions) {
            if (function instanceof SetNbtFunction set && set.predicates.isEmpty()) {
                CompoundTag tag = set.tag;
                if (EQUIPMENT.contains(tag.getString("EquipmentType")) && RARITIES.contains(tag.getString("Rarity"))) {
                    return true;
                }
            }
        }
        return false;
    }
}
