// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.data;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * 仓库里的一行: 一种物品 + 它的总数。
 * <p>
 * proto 永远是数量为 1 的样板栈, 只用来表示"是什么物品"; 真正的数量在 count 里, 用 long 存,
 * 所以单种物品可以堆到远超 Integer.MAX_VALUE 也不会溢出。
 */
public final class StorageEntry {

    /** 稳定 id: 界面拿它来指认某一行(取出/改标签), 存档期间不变。 */
    private final long id;
    /** 放入的先后顺序, 供"按时间排序"用。 */
    private final long seq;
    private final ItemStack proto;
    private long count;
    /** 所属标签: 0=未分类, >=1=自定义标签。 */
    private int tab;
    /** 搜索索引(都是小写): 显示名 与 完整 tooltip 文本。 */
    private String name;
    private String lore;

    public StorageEntry(long id, long seq, ItemStack proto, long count, int tab, String name, String lore) {
        this.id = id;
        this.seq = seq;
        this.proto = proto.copyWithCount(1);
        this.count = count;
        this.tab = tab;
        this.name = name == null ? "" : name;
        this.lore = lore == null ? "" : lore;
    }

    public long id() {
        return id;
    }

    public long seq() {
        return seq;
    }

    /** 只读样板栈(数量恒为 1)。要给玩家实物请用 {@link #stackOf(int)}。 */
    public ItemStack proto() {
        return proto;
    }

    public ItemStack stackOf(int amount) {
        return proto.copyWithCount(amount);
    }

    public StackKey key() {
        return StackKey.of(proto);
    }

    public long count() {
        return count;
    }

    public void add(long delta) {
        count += delta;
    }

    /** 扣除最多 want 个, 返回实际扣到的数量。 */
    public long take(long want) {
        long took = Math.min(want, count);
        if (took <= 0) return 0;
        count -= took;
        return took;
    }

    public boolean isEmpty() {
        return count <= 0;
    }

    public int tab() {
        return tab;
    }

    public void setTab(int tab) {
        this.tab = Math.max(0, tab);
    }

    public String name() {
        return name;
    }

    public String lore() {
        return lore;
    }

    public void setIndex(String name, String lore) {
        this.name = name == null ? "" : name;
        this.lore = lore == null ? "" : lore;
    }

    /** 搜索匹配的目标文本: 名字 + 词条。 */
    public String searchText() {
        return name + " " + lore;
    }

    // ===== 存档 =====

    public CompoundTag save(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putLong("Id", id);
        tag.putLong("Seq", seq);
        tag.putLong("Count", count);
        tag.putInt("Tab", tab);
        tag.putString("Name", name);
        tag.putString("Lore", lore);
        // SINGLE_ITEM_CODEC 只写"是什么物品"(数量固定 1), 数量单独用 long 存, 不受 99/上限约束。
        ItemStack.SINGLE_ITEM_CODEC
            .encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), proto)
            .resultOrPartial(err -> ltd.mc233.PortableStorage.LOG.warn("保存仓库条目失败: {}", err))
            .ifPresent(t -> tag.put("Item", t));
        return tag;
    }

    /** 读不出来(物品所属 mod 被移除)就返回 null, 由调用方跳过该行。 */
    public static StorageEntry load(CompoundTag tag, HolderLookup.Provider registries) {
        Tag itemTag = tag.get("Item");
        if (itemTag == null) return null;
        ItemStack proto = ItemStack.SINGLE_ITEM_CODEC
            .parse(registries.createSerializationContext(NbtOps.INSTANCE), itemTag)
            .result()
            .orElse(null);
        if (proto == null || proto.isEmpty()) return null;
        return new StorageEntry(
            tag.getLong("Id"),
            tag.getLong("Seq"),
            proto,
            tag.getLong("Count"),
            tag.getInt("Tab"),
            tag.getString("Name"),
            tag.getString("Lore"));
    }
}
