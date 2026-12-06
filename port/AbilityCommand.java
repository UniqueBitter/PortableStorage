// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import net.minecraft.command.ICommandSender;
import net.minecraft.command.WrongUsageException;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.entity.player.PlayerCapabilities;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

public final class AbilityCommand extends Warehouse.Command {
    static final String[] NAMES={"noclip","vacuum","sweep","fly","flyspeed","god","aura","repair","setcount","count","minespeed","insta","instabreak"};
    private static final String[] MODES={"damage","kill","luck","aura","food","clean"};
    private static final String[] LABELS={"免伤","攻击必杀","幸运","范围击杀","饱食","清负面"};

    AbilityCommand(String name){super(name);}
    @Override public java.util.List<String> func_71516_a(ICommandSender sender,String[] args){
        if ("fly".equals(name) && args.length == 1) return func_71530_a(args, "noclip");
        if (("noclip".equals(name) && args.length == 1) || ("fly".equals(name) && args.length == 2 && "noclip".equals(args[0])))
            return func_71530_a(args, "on", "off");
        if("god".equals(name)&&func_71519_b(sender)){
            if(args.length==1)return func_71530_a(args,MODES);
            if(args.length==2){
                for(String mode:MODES)if(mode.equalsIgnoreCase(args[0])){
                    if("aura".equals(mode))return func_71530_a(args,"on","off","10");
                    return func_71530_a(args,"on","off");
                }
            }
        }
        return java.util.Collections.emptyList();
    }
    @Override public String func_71518_a(ICommandSender sender){
        if("fly".equals(name))return "/fly [noclip [on|off]]";
        if("noclip".equals(name))return "/noclip [on|off]";
        if("vacuum".equals(name)||"sweep".equals(name))return "/"+name+" [1–256] [容器类型]";
        if("god".equals(name))return "/god [damage|kill|luck|aura|food|clean] [on|off] 或 /god aura <1–128>";
        if("aura".equals(name))return "/aura [on|off|1–128]";
        if("flyspeed".equals(name))return "/flyspeed <0.1–50>";
        if("repair".equals(name))return "/repair [all|eternal]";
        if("count".equals(name)||"setcount".equals(name))return "/"+name+" <1–127>";
        return "fly".equals(name)?"/fly":"/"+name+" [on|off|1–10000]";
    }
    private WrongUsageException usage(){return new WrongUsageException(func_71518_a(null));}
    private boolean switchValue(String arg){
        if("on".equalsIgnoreCase(arg))return true;
        if("off".equalsIgnoreCase(arg))return false;
        throw usage();
    }
    private static String state(boolean on){return on?"开":"关";}
    @Override public void func_71515_b(ICommandSender sender,String[] args){
        EntityPlayerMP p=func_71521_c(sender);
        PlayerCapabilities caps=p.field_71075_bZ;
        if ("vacuum".equals(name) || "sweep".equals(name)) {
            Warehouse.say(p, "已收取 " + NearbyContainers.collect(p, args) + " 组物品到随身仓库");
            return;
        }
        if ("noclip".equals(name) || ("fly".equals(name) && args.length > 0 && "noclip".equals(args[0]))) {
            String[] options = "fly".equals(name) ? java.util.Arrays.copyOfRange(args, 1, args.length) : args;
            Warehouse.say(p, "飞行穿墙" + (LocalFlight.toggle(p, options) ? "已开启" : "已关闭"));
            return;
        }
        if("fly".equals(name)){
            if(args.length!=0)throw usage();
            caps.field_75101_c=!caps.field_75101_c;
            if(!caps.field_75101_c){caps.field_75100_b=false;p.field_70143_R=0;}
            p.func_71016_p();
            Warehouse.say(p,"飞行："+state(caps.field_75101_c));return;
        }
        if("flyspeed".equals(name)){
            if(args.length!=1)throw usage();
            double mult=func_110661_a(sender,args[0],0.1,50);
            if(Double.isNaN(mult)||Double.isInfinite(mult))throw usage();
            caps.func_75092_a((float)(0.05*mult));p.func_71016_p();
            Warehouse.say(p,"飞行速度："+mult+" 倍");return;
        }
        if("god".equals(name)||"aura".equals(name)){
            if("aura".equals(name)){
                if(args.length>1)throw usage();
                god(p,args.length==0?new String[]{"aura"}:new String[]{"aura",args[0]});
            }else god(p,args);
            return;
        }
        if("repair".equals(name)){repair(p,args);return;}
        if("setcount".equals(name)||"count".equals(name)){
            if(args.length!=1)throw usage();
            int amount=func_71532_a(sender,args[0],1,127);
            ItemStack held=p.func_70694_bm();
            if(held==null){Warehouse.say(p,"请先手持要改数量的物品");return;}
            held.field_77994_a=amount;
            Store.of(p).recordCountCommand(p.field_71071_by.field_70461_c, held);
            refresh(p);
            Warehouse.say(p,"手中物品数量："+amount);return;
        }
        if(args.length>1)throw usage();
        Store s=Store.of(p);
        if(args.length==0)s.miningEnabled=!s.miningEnabled;
        else if("on".equalsIgnoreCase(args[0])||"off".equalsIgnoreCase(args[0]))s.miningEnabled=switchValue(args[0]);
        else{s.miningMultiplier=func_71532_a(sender,args[0],1,10000);s.miningEnabled=true;}
        s.dirty();Abilities.syncMining(p,s);
        Warehouse.say(p,"挖掘加速："+(s.miningEnabled?s.miningMultiplier+" 倍":"关"));
    }
    private void god(EntityPlayerMP p,String[] args){
        if(args.length>2)throw usage();
        Store s=Store.of(p);
        if(args.length==0){
            boolean on=s.godModes==0;
            s.godModes=on?Abilities.ALL:0;s.dirty();Abilities.syncLuck(p,s);
            Warehouse.say(p,on?"神模式已开启，范围击杀半径 "+s.auraRadius+" 格":"神模式已全部关闭");return;
        }
        for(int i=0;i<MODES.length;i++){
            if(!MODES[i].equalsIgnoreCase(args[0]))continue;
            int mask=1<<i;
            boolean on=(s.godModes&mask)==0;
            if(args.length==2){
                if(mask==Abilities.AURA&&!"on".equalsIgnoreCase(args[1])&&!"off".equalsIgnoreCase(args[1])){
                    s.auraRadius=func_71532_a(p,args[1],1,128);on=true;
                }else on=switchValue(args[1]);
            }
            s.godModes=on?s.godModes|mask:s.godModes&~mask;s.dirty();
            if(mask==Abilities.LUCK){
                Abilities.syncLuck(p,s);
                Warehouse.say(p,"幸运："+state(on)+(on?"（击杀 CustomNPCs 时，正概率掉落必出）":""));return;
            }
            Warehouse.say(p,LABELS[i]+"："+state(on)+(on&&mask==Abilities.AURA?"（"+s.auraRadius+" 格）":""));return;
        }
        throw usage();
    }
    private void repair(EntityPlayerMP p,String[] args){
        if(args.length>1)throw usage();
        if(args.length==1&&"all".equalsIgnoreCase(args[0])){
            int fixed=0;
            for(int i=0;i<p.field_71071_by.func_70302_i_();i++)if(repairOne(p.field_71071_by.func_70301_a(i)))fixed++;
            refresh(p);Warehouse.say(p,"已修复 "+fixed+" 件装备");return;
        }
        boolean eternal=args.length==1;
        if(eternal&&!"eternal".equalsIgnoreCase(args[0]))throw usage();
        ItemStack held=p.func_70694_bm();
        if(held==null||!held.func_77984_f()){Warehouse.say(p,"请先手持有耐久的物品");return;}
        if(eternal){
            NBTTagCompound tag=held.func_77978_p();
            if(tag==null){tag=new NBTTagCompound();held.func_77982_d(tag);}
            boolean enable=!tag.func_74767_n(Abilities.ETERNAL);
            if(enable){tag.func_74757_a(Abilities.ETERNAL,true);held.func_77964_b(0);}
            else{tag.func_82580_o(Abilities.ETERNAL);}
            Warehouse.say(p,"永久耐久："+state(enable));
        }else Warehouse.say(p,repairOne(held)?"已修复手中物品":"手中物品耐久已满");
        refresh(p);
    }
    private static boolean repairOne(ItemStack item){
        if(item==null||!item.func_77984_f()||item.func_77960_j()==0)return false;
        item.func_77964_b(0);return true;
    }
    private static void refresh(EntityPlayerMP p){
        p.field_71071_by.func_70296_d();p.field_71070_bA.func_75142_b();
    }
}
