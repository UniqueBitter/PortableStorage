// SPDX-License-Identifier: MPL-2.0
package ltd.mc233;

import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.ChatComponentText;

import ltd.mc233.command.Cmd;
import ltd.mc233.core.StoredItem;
import ltd.mc233.db.StorageDao;
import ltd.mc233.item.ItemStackCodec;

// 所有斜杠命令 = 一个带 @Cmd 的方法。serverStarting 里 AnnotatedCommand.registerAll(event, new ModCommands()) 一次注册全部。
public class ModCommands {

    private static void msg(ICommandSender s, String text) {
        s.addChatMessage(new ChatComponentText(text));
    }

    @Cmd(name = "fly", level = 0, usage = "/fly [noclip [on|off]]", tab = {"noclip"})
    public void fly(EntityPlayerMP p, String[] a) {
        if (a.length > 0 && "noclip".equalsIgnoreCase(a[0])) {
            noclip(p, java.util.Arrays.copyOfRange(a, 1, a.length));
            return;
        }
        boolean on = !p.capabilities.allowFlying;
        p.capabilities.allowFlying = on;
        if (!on) p.capabilities.isFlying = false;
        p.sendPlayerAbilities();
        msg(p, "飞行: " + (on ? "§a开" : "§c关"));
    }

    @Cmd(name = "noclip", level = 0, usage = "/fly noclip [on|off]", tab = {"on", "off"})
    public void noclip(EntityPlayerMP p, String[] args) {
        msg(p, "飞行穿墙" + (LocalFlight.toggle(p, args) ? "已开启" : "已关闭"));
    }

    @Cmd(name = "vacuum", aliases = "sweep", level = 0, usage = "/vacuum [1–256] [容器类型]")
    public void vacuum(EntityPlayerMP p, String[] args) {
        msg(p, "已收取 " + NearbyContainers.collect(p, args) + " 组物品到随身仓库");
    }

    @Cmd(name = "flyspeed", level = 0, usage = "/flyspeed <倍数> - 飞行速度倍数(1=默认, 最大50)")
    public void flySpeed(EntityPlayerMP p, String[] a) {
        if (a.length < 1) throw new WrongUsageException("/flyspeed <倍数>");
        float mult;
        try {
            mult = Float.parseFloat(a[0]);
        } catch (NumberFormatException e) {
            throw new WrongUsageException("请输入一个数字, 例如 /flyspeed 5");
        }
        mult = Math.max(0.1F, Math.min(50F, mult));
        p.capabilities.setFlySpeed(0.05F * mult);
        p.sendPlayerAbilities();
        msg(p, "§a飞行速度: §e" + mult + "§a 倍");
    }

    @Cmd(name = "setcount", level = 0, aliases = "count", usage = "/setcount <数量> - 把手中物品数量改为该值(1-1000000)")
    public void setCount(EntityPlayerMP p, String[] a) {
        if (a.length < 1) throw new WrongUsageException("/setcount <数量>");
        int n;
        try {
            n = Integer.parseInt(a[0]);
        } catch (NumberFormatException e) {
            throw new WrongUsageException("请输入一个数字, 例如 /setcount 64");
        }
        n = Math.max(1, Math.min(1000000, n));
        ItemStack held = p.inventory.getCurrentItem();
        if (held == null) {
            msg(p, "§c手里没有拿物品");
            return;
        }
        held.stackSize = n;
        p.inventory.setInventorySlotContents(p.inventory.currentItem, held);
        p.inventoryContainer.detectAndSendChanges();
        msg(p, "§a已把手中物品数量改为 §e" + n);
    }

    @Cmd(name = "repair", level = 0, usage = "/repair [all|eternal] - 修复手中物品(all=全部, eternal=不可破坏)", tab = { "all", "eternal" })
    public void repair(EntityPlayerMP p, String[] a) {
        if (a.length >= 1 && a[0].equalsIgnoreCase("eternal")) {
            ItemStack held = p.inventory.getCurrentItem();
            if (held == null) {
                msg(p, "§c手里没拿物品");
                return;
            }
            NBTTagCompound tag = held.getTagCompound();
            if (tag == null) {
                tag = new NBTTagCompound();
                held.setTagCompound(tag);
            }
            if (tag.getBoolean("Unbreakable")) {
                tag.removeTag("Unbreakable");
                msg(p, "§e已取消不可破坏");
            } else {
                tag.setBoolean("Unbreakable", true);
                held.setItemDamage(0);
                msg(p, "§b已设为不可破坏(永久耐久)");
            }
            p.inventoryContainer.detectAndSendChanges();
            return;
        }
        if (a.length >= 1 && a[0].equalsIgnoreCase("all")) {
            int c = repairArray(p.inventory.mainInventory) + repairArray(p.inventory.armorInventory);
            p.inventoryContainer.detectAndSendChanges();
            msg(p, "§a已修复 §e" + c + " §a件装备");
            return;
        }
        ItemStack held = p.inventory.getCurrentItem();
        if (held == null) {
            msg(p, "§c手里没拿物品");
            return;
        }
        if (!held.isItemStackDamageable()) {
            msg(p, "§7该物品没有耐久, 无需修复");
            return;
        }
        if (held.getItemDamage() == 0) {
            msg(p, "§7手中物品耐久已满");
            return;
        }
        held.setItemDamage(0);
        p.inventoryContainer.detectAndSendChanges();
        msg(p, "§a已修复手中物品");
    }

    private static int repairArray(ItemStack[] arr) {
        int c = 0;
        for (ItemStack st : arr) {
            if (st != null && st.isItemStackDamageable() && st.getItemDamage() > 0) {
                st.setItemDamage(0);
                c++;
            }
        }
        return c;
    }

    @Cmd(name = "god", level = 0, usage = "/god [damage|kill|luck|aura|food|clean] [on|off]",
        tab = { "damage", "kill", "luck", "aura", "food", "clean" })
    public void god(EntityPlayerMP p, String[] args) {
        if (args.length == 0) {
            boolean enabled = GodHandler.modes(p) == 0;
            GodHandler.data(p).setInteger("psGodModes", enabled ? GodHandler.ALL : 0);
            msg(p, "神模式" + (enabled ? "已全部开启" : "已全部关闭"));
            return;
        }
        if (args.length > 2) throw new WrongUsageException("/god <模式> [on|off]");
        String name = args[0].toLowerCase(java.util.Locale.ROOT);
        int mode = GodHandler.mode(name);
        if (mode == 0) throw new WrongUsageException("/god [damage|kill|luck|aura|food|clean]");
        boolean enabled = !GodHandler.enabled(p, mode);
        if (args.length == 2) {
            if ("on".equalsIgnoreCase(args[1])) enabled = true;
            else if ("off".equalsIgnoreCase(args[1])) enabled = false;
            else if (mode == GodHandler.AURA) {
                GodHandler.data(p).setInteger("psAuraRadius", number(args[1], 128));
                enabled = true;
            } else throw new WrongUsageException("/god " + name + " [on|off]");
        }
        int modes = GodHandler.modes(p);
        GodHandler.data(p).setInteger("psGodModes", enabled ? modes | mode : modes & ~mode);
        msg(p, name + (enabled ? " 开" : " 关") + (enabled && mode == GodHandler.AURA ? " " + GodHandler.radius(p) + " 格" : ""));
    }

    @Cmd(name = "aura", level = 0, usage = "/aura [on|off|半径]", tab = { "on", "off" })
    public void aura(EntityPlayerMP p, String[] args) {
        if (args.length > 1) throw new WrongUsageException("/aura [on|off|半径]");
        god(p, args.length == 0 ? new String[] { "aura" } : new String[] { "aura", args[0] });
    }

    @Cmd(name = "minespeed", aliases = { "insta", "instabreak" }, level = 0,
        usage = "/minespeed [on|off|倍数]", tab = { "on", "off" })
    public void mineSpeed(EntityPlayerMP p, String[] args) {
        if (args.length > 1) throw new WrongUsageException("/minespeed [on|off|倍数]");
        NBTTagCompound data = GodHandler.data(p);
        boolean enabled = !data.getBoolean("psMining");
        if (args.length == 1) {
            if ("on".equalsIgnoreCase(args[0])) enabled = true;
            else if ("off".equalsIgnoreCase(args[0])) enabled = false;
            else {
                data.setInteger("psMineSpeed", number(args[0], 10000));
                enabled = true;
            }
        }
        data.setBoolean("psMining", enabled);
        int speed = GodHandler.syncMining(p);
        msg(p, enabled ? "挖掘速度 " + speed + " 倍" : "挖掘加速已关闭");
    }

    private static int number(String input, int max) {
        try {
            int value = Integer.parseInt(input);
            if (value >= 1 && value <= max) return value;
        } catch (NumberFormatException ignored) {}
        throw new WrongUsageException("请输入 1 到 " + max + " 的整数");
    }

    @Cmd(name = "reload", aliases = { "psreload", "psreindex" }, usage = "/reload - 重建随身仓库搜索索引")
    public void reload(EntityPlayerMP p, String[] a) {
        String uuid = StorageProvider.keyFor(p);
        StorageDao dao = StorageProvider.dao();
        StorageDao.PageResult all = dao.allWithIds(uuid);
        int done = 0, skipped = 0;
        for (int i = 0; i < all.items.size(); i++) {
            StoredItem si = all.items.get(i);
            ItemStack st = ItemStackCodec.decode(si, 1);
            if (st == null) {
                skipped++;
                continue;
            }
            try {
                StoredItem fresh = ItemStackCodec.encode(st, p);
                dao.updateIndex(uuid, all.ids[i], fresh.getName(), fresh.getLore());
                done++;
            } catch (Throwable t) {
                skipped++;
            }
        }
        StorageService.refresh(p);
        msg(p, "§a搜索索引重建完成: §e" + done + " §a项已更新" + (skipped > 0 ? "§7, " + skipped + " 项跳过(物品失效)" : ""));
    }
}
