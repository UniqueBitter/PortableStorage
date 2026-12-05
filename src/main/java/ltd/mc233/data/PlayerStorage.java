// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.data;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import ltd.mc233.core.PinInUtil;

/**
 * 一个玩家的整座随身仓库: 物品行 + 标签 + 一堆随存档记住的个人偏好。
 * <p>
 * 容量不设上限 —— 能存多少种物品完全不受限制, 所以这里没有任何"放不下"的分支。
 */
public final class PlayerStorage {

    public static final int MAX_TABS = 15;

    /** 全部/未分类不是真标签: -1=全部(不过滤), 0=未分类。>=1 才是玩家建的标签。 */
    public static final int TAB_ALL = -1;
    public static final int TAB_NONE = 0;

    public record Tab(int id, String name) {}

    // 按"物品种类"索引, 存入时靠它 O(1) 找到已有行合并
    private final Map<StackKey, StorageEntry> byKey = new LinkedHashMap<>();
    // 按稳定 id 索引, 界面点某一行取出时靠它定位
    private final Map<Long, StorageEntry> byId = new HashMap<>();

    private long nextId = 1;
    private long nextSeq = 1;

    private final List<Tab> tabs = new ArrayList<>();
    private int nextTabId = 1;

    // ===== 随存档记住的个人偏好 =====
    /** 位掩码, bit i = 背包第 i 格被锁定(不参与一键收纳, 且享受自动补货)。 */
    private long lockedSlots;
    /** 存"关"而不是"开", 这样默认值(false)就等于开着。 */
    private boolean restockOff;
    /** 收纳模式: false=全部收纳, true=只补充仓库已有种类。 */
    private boolean stackMatch;
    /** 上次看的标签, 重开界面/重连都回到这里。 */
    private int lastTab = TAB_ALL;
    /** 排序编码: by=sort/2 (0名字 1数量 2类型 3时间), 降序=(sort%2==1)。 */
    private int sortMode;
    /** 磁铁档位: 0=关 1=优先进背包 2=直接进仓库。 */
    private int magnetMode;
    /** /god 无敌。 */
    public static final int GOD_DAMAGE = 0;
    public static final int GOD_KILL = 1;
    public static final int GOD_FOOD = 2;
    public static final int GOD_CLEAN = 3;
    public static final int GOD_LUCK = 4;
    public static final int GOD_AURA = 5;

    private boolean godDamage; // 免伤
    private boolean godKill; // 攻击必杀
    private boolean godFood; // 常驻饱食
    private boolean godClean; // 自动清负面效果
    private boolean godLuck; // 幸运拉满

    /** /minespeed 挖掘加速开关。 */
    private boolean mineSpeedOn;
    /** /minespeed 倍数。和开关分开存, 关掉再开还是上次那个倍数。 */
    private int mineSpeed = 5;
    /**
     * 界面模式: false=普通终端, true=合成终端(多一个 3×3 + 结果格)。
     * 由 /psgrid 切换, 下次开界面生效。
     */
    private boolean craftMode;
    /** /aura 杀怪光环开关。 */
    private boolean auraOn;
    /**
     * /aura 半径(格)。和开关分开存, 所以关掉再开还是上次那个半径, 不会被重置回默认值。
     * 上限 128: 再大也没意义 —— 超出模拟距离的实体压根没加载, 查了也是空。
     */
    private int auraRadius = 10;

    // ===== 物品 =====

    public int typeCount() {
        return byKey.size();
    }

    public StorageEntry byId(long id) {
        return byId.get(id);
    }

    public StorageEntry byKey(StackKey key) {
        return byKey.get(key);
    }

    public boolean has(StackKey key) {
        return byKey.containsKey(key);
    }

    /**
     * 存入。已有同种就直接累加(标签保持原样), 新种类就开一行。永远成功 —— 没有容量上限。
     *
     * @return 这次存入落到的那一行
     */
    public StorageEntry deposit(ItemStack stack, String name, String lore) {
        StackKey key = StackKey.of(stack);
        StorageEntry e = byKey.get(key);
        if (e != null) {
            e.add(stack.getCount());
            return e;
        }
        e = new StorageEntry(nextId++, nextSeq++, stack, stack.getCount(), TAB_NONE, name, lore);
        byKey.put(e.key(), e);
        byId.put(e.id(), e);
        return e;
    }

    /** 从某一行取走最多 want 个; 取空则整行删掉。返回实际取到的数量。 */
    public long extract(long id, long want) {
        StorageEntry e = byId.get(id);
        if (e == null) return 0;
        long took = e.take(want);
        if (e.isEmpty()) {
            byId.remove(id);
            byKey.remove(e.key());
        }
        return took;
    }

    public List<StorageEntry> all() {
        return new ArrayList<>(byKey.values());
    }

    /**
     * 合计所有"符合某谓词"的物品数量。
     * <p>
     * 谓词而不是精确键匹配, 是给 CustomNPCs 集成用的 —— CNPC 判"这件物品算不算需要的那件"有它自己的规则
     * (可忽略耐久 / 忽略 NBT), 那边直接把 CNPC 的判定函数包成谓词传进来, 保证与 CNPC 零分歧。
     */
    public long countMatching(Predicate<ItemStack> match) {
        long sum = 0;
        for (StorageEntry e : byKey.values()) {
            if (match.test(e.proto())) sum += e.count();
        }
        return sum;
    }

    /** 从符合谓词的行里(按放入先后)最多扣 need 个, 返回实际扣到的数量。 */
    public long extractMatching(long need, Predicate<ItemStack> match) {
        if (need <= 0) return 0;
        List<StorageEntry> hits = new ArrayList<>();
        for (StorageEntry e : byKey.values()) {
            if (match.test(e.proto())) hits.add(e);
        }
        hits.sort(Comparator.comparingLong(StorageEntry::id)); // 先放进来的先扣, 行为可预期
        long got = 0;
        for (StorageEntry e : hits) {
            if (got >= need) break;
            got += extract(e.id(), need - got);
        }
        return got;
    }

    /**
     * 按标签过滤 + 拼音/中英模糊搜索 + 排序, 返回完整结果(分页由调用方切窗口)。
     *
     * @param tabId -1=全部, 0=未分类, >=1=该标签
     */
    public List<StorageEntry> query(String keyword, int tabId, int sort) {
        List<StorageEntry> out = new ArrayList<>();
        for (StorageEntry e : byKey.values()) {
            if (tabId >= 0 && e.tab() != tabId) continue;
            if (!PinInUtil.matches(e.searchText(), keyword)) continue;
            out.add(e);
        }
        out.sort(comparator(sort));
        return out;
    }

    private static Comparator<StorageEntry> comparator(int sort) {
        int by = Math.max(0, sort) / 2;
        boolean desc = sort > 0 && sort % 2 == 1;
        Comparator<StorageEntry> c = switch (by) {
            case 1 -> Comparator.comparingLong(StorageEntry::count);
            case 2 -> Comparator.comparing(e -> String.valueOf(ForgeRegistries.ITEMS.getKey(e.proto().getItem())));
            case 3 -> Comparator.comparingLong(StorageEntry::seq);
            default -> Comparator.comparing(StorageEntry::name);
        };
        if (desc) c = c.reversed();
        // 次级一律按名字+id 收尾, 保证顺序稳定(否则同名同数量的行每次查询可能抖)
        return c.thenComparing(StorageEntry::name).thenComparingLong(StorageEntry::id);
    }

    // ===== 标签 =====

    public List<Tab> tabs() {
        return tabs;
    }

    public boolean tabExists(int tabId) {
        return tabs.stream().anyMatch(t -> t.id() == tabId);
    }

    public void createTab(String name) {
        if (tabs.size() >= MAX_TABS) return;
        tabs.add(new Tab(nextTabId++, name == null ? "" : name.trim()));
    }

    public void deleteTab(int tabId) {
        if (tabId < 1) return; // 全部/未分类不可删
        tabs.removeIf(t -> t.id() == tabId);
        for (StorageEntry e : byKey.values()) {
            if (e.tab() == tabId) e.setTab(TAB_NONE); // 里面的物品移回未分类, 不丢
        }
        if (lastTab == tabId) lastTab = TAB_ALL;
    }

    public void renameTab(int tabId, String name) {
        if (tabId < 1 || name == null || name.trim().isEmpty()) return;
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).id() == tabId) {
                tabs.set(i, new Tab(tabId, name.trim()));
                return;
            }
        }
    }

    /** 把某标签挪到第 pos 个位置(1-based, 只在自定义标签之间排序)。 */
    public void reorderTab(int tabId, int pos) {
        if (tabId < 1 || pos < 1) return;
        int from = -1;
        for (int i = 0; i < tabs.size(); i++) {
            if (tabs.get(i).id() == tabId) {
                from = i;
                break;
            }
        }
        if (from < 0) return;
        Tab moving = tabs.remove(from);
        tabs.add(Math.max(0, Math.min(tabs.size(), pos - 1)), moving);
    }

    // ===== 偏好 =====

    public long lockedSlots() {
        return lockedSlots;
    }

    public void toggleLock(int slot) {
        if (slot < 0 || slot > 63) return;
        lockedSlots ^= 1L << slot;
    }

    public boolean isLocked(int slot) {
        return slot >= 0 && slot < 64 && (lockedSlots & (1L << slot)) != 0;
    }

    public boolean restockOn() {
        return !restockOff;
    }

    public void toggleRestock() {
        restockOff = !restockOff;
    }

    public boolean stackMatch() {
        return stackMatch;
    }

    public void toggleStackMatch() {
        stackMatch = !stackMatch;
    }

    /** 当前标签; 记忆的标签若已被删则退回"全部"。 */
    public int currentTab() {
        if (lastTab >= 1 && !tabExists(lastTab)) lastTab = TAB_ALL;
        return lastTab;
    }

    public void setCurrentTab(int tab) {
        lastTab = tab;
    }

    public int sortMode() {
        return sortMode;
    }

    public void setSortMode(int sort) {
        sortMode = (sort < 0 || sort > 7) ? 0 : sort;
    }

    public int magnetMode() {
        return magnetMode;
    }

    public void cycleMagnet() {
        magnetMode = (magnetMode + 1) % 3;
    }

    /** 兼容旧版仅查询免伤状态的调用。 */
    public boolean god() {
        return godDamage;
    }

    /** 旧接口管理原有的四项能力。 */
    public void setGod(boolean on) {
        godDamage = on;
        godKill = on;
        godFood = on;
        godClean = on;
    }

    public boolean god(int mode) {
        return switch (mode) {
            case GOD_KILL -> godKill;
            case GOD_FOOD -> godFood;
            case GOD_CLEAN -> godClean;
            case GOD_LUCK -> godLuck;
            case GOD_AURA -> auraOn;
            default -> godDamage;
        };
    }

    public void setGod(int mode, boolean on) {
        switch (mode) {
            case GOD_KILL -> godKill = on;
            case GOD_FOOD -> godFood = on;
            case GOD_CLEAN -> godClean = on;
            case GOD_LUCK -> godLuck = on;
            case GOD_AURA -> auraOn = on;
            default -> godDamage = on;
        }
    }

    public boolean anyGod() {
        return godDamage || godKill || godFood || godClean || godLuck || auraOn;
    }

    /** 六项一起设。用于 /god 无参那一下: 全关则全开, 否则全关。 */
    public void setAllGod(boolean on) {
        setGod(on);
        godLuck = on;
        auraOn = on;
    }

    public boolean mineSpeedOn() {
        return mineSpeedOn;
    }

    public void setMineSpeedOn(boolean on) {
        mineSpeedOn = on;
    }

    public int mineSpeed() {
        return mineSpeed;
    }

    public void setMineSpeed(int multiplier) {
        // 上不封顶到 10000 纯粹是防手滑输个天文数字; 实际效果早就被
        // MineSpeedHandler 的单 tick 进度上限截住了, 再大也只是"顶到最快"。
        mineSpeed = Math.max(1, Math.min(10000, multiplier));
    }

    public boolean craftMode() {
        return craftMode;
    }

    public void setCraftMode(boolean v) {
        craftMode = v;
    }

    public boolean auraOn() {
        return auraOn;
    }

    public void setAuraOn(boolean on) {
        auraOn = on;
    }

    public int auraRadius() {
        return auraRadius;
    }

    public void setAuraRadius(int radius) {
        auraRadius = Math.max(1, Math.min(128, radius));
    }

    // ===== 存档 =====

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putLong("NextId", nextId);
        tag.putLong("NextSeq", nextSeq);
        tag.putInt("NextTabId", nextTabId);
        tag.putLong("LockedSlots", lockedSlots);
        tag.putBoolean("RestockOff", restockOff);
        tag.putBoolean("StackMatch", stackMatch);
        tag.putInt("LastTab", lastTab);
        tag.putInt("SortMode", sortMode);
        tag.putInt("MagnetMode", magnetMode);
        tag.putBoolean("GodDamage", godDamage);
        tag.putBoolean("GodKill", godKill);
        tag.putBoolean("GodFood", godFood);
        tag.putBoolean("GodClean", godClean);
        tag.putBoolean("GodLuck", godLuck);
        tag.putBoolean("MineSpeedOn", mineSpeedOn);
        tag.putInt("MineSpeed", mineSpeed);
        tag.putBoolean("AuraOn", auraOn);
        tag.putInt("AuraRadius", auraRadius);
        tag.putBoolean("CraftMode", craftMode);

        ListTag tabList = new ListTag();
        for (Tab t : tabs) {
            CompoundTag tt = new CompoundTag();
            tt.putInt("Id", t.id());
            tt.putString("Name", t.name());
            tabList.add(tt);
        }
        tag.put("Tabs", tabList);

        ListTag entryList = new ListTag();
        for (StorageEntry e : byKey.values()) entryList.add(e.save());
        tag.put("Entries", entryList);
        return tag;
    }

    public static PlayerStorage load(CompoundTag tag) {
        PlayerStorage s = new PlayerStorage();
        s.nextId = Math.max(1, tag.getLong("NextId"));
        s.nextSeq = Math.max(1, tag.getLong("NextSeq"));
        s.nextTabId = Math.max(1, tag.getInt("NextTabId"));
        s.lockedSlots = tag.getLong("LockedSlots");
        s.restockOff = tag.getBoolean("RestockOff");
        s.stackMatch = tag.getBoolean("StackMatch");
        s.lastTab = tag.contains("LastTab") ? tag.getInt("LastTab") : TAB_ALL;
        s.sortMode = tag.getInt("SortMode");
        s.magnetMode = tag.getInt("MagnetMode");
        boolean legacyGod = tag.getBoolean("God");
        s.godDamage = tag.contains("GodDamage") ? tag.getBoolean("GodDamage") : legacyGod;
        s.godKill = tag.contains("GodKill") ? tag.getBoolean("GodKill") : legacyGod;
        s.godFood = tag.contains("GodFood") ? tag.getBoolean("GodFood") : legacyGod;
        s.godClean = tag.contains("GodClean") ? tag.getBoolean("GodClean") : legacyGod;
        s.godLuck = tag.getBoolean("GodLuck"); // 老存档里没有这一项, 默认关
        // 早先是个 boolean(只有开/关), 老存档读成"快速"档
        // 早先存的是"挖掘档位"(0关/1快/2瞬破), 现在换成倍速。老存档只取"开着没"这一位。
        s.mineSpeedOn = tag.contains("MineSpeedOn") ? tag.getBoolean("MineSpeedOn")
            : (tag.getInt("BreakMode") > 0 || tag.getBoolean("InstaBreak"));
        if (tag.contains("MineSpeed")) s.setMineSpeed(tag.getInt("MineSpeed"));
        // 早先半径为 0 就代表关; 现在开关单独存, 老存档按"半径>0 即开着"读
        int savedRadius = tag.getInt("AuraRadius");
        s.auraOn = tag.contains("AuraOn") ? tag.getBoolean("AuraOn") : savedRadius > 0;
        s.craftMode = tag.getBoolean("CraftMode");
        if (savedRadius > 0) s.setAuraRadius(savedRadius);

        ListTag tabList = tag.getList("Tabs", Tag.TAG_COMPOUND);
        for (int i = 0; i < tabList.size(); i++) {
            CompoundTag tt = tabList.getCompound(i);
            s.tabs.add(new Tab(tt.getInt("Id"), tt.getString("Name")));
        }

        ListTag entryList = tag.getList("Entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < entryList.size(); i++) {
            StorageEntry e = StorageEntry.load(entryList.getCompound(i));
            if (e == null) continue; // 物品所属 mod 没了 → 跳过该行, 其余照常读出来
            s.byKey.put(e.key(), e);
            s.byId.put(e.id(), e);
            s.nextId = Math.max(s.nextId, e.id() + 1);
            s.nextSeq = Math.max(s.nextSeq, e.seq() + 1);
        }
        return s;
    }
}
