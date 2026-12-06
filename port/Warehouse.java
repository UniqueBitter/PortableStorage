// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import cpw.mods.fml.common.*;
import cpw.mods.fml.common.event.*;
import cpw.mods.fml.common.network.*;
import cpw.mods.fml.common.registry.TickRegistry;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.entity.player.*;
import net.minecraft.world.World;
import net.minecraft.util.ChatMessageComponent;
import net.minecraft.command.*;
import java.io.*;

@Mod(modid="portablewarehouse164",name="随身仓库",version="2.2.10",acceptedMinecraftVersions="[1.6.4]")
@NetworkMod(clientSideRequired=true,serverSideRequired=true,channels={Wire.CHANNEL},packetHandler=Wire.class)
public class Warehouse {
    static net.minecraftforge.common.Configuration config;
    static int radius;
    static boolean autoRestock;
    @Mod.EventHandler public void preInit(FMLPreInitializationEvent e){
        config=new net.minecraftforge.common.Configuration(e.getSuggestedConfigurationFile());
        config.load();
        radius=Math.max(1,Math.min(128,config.get("magnet","magnetRadius",32).getInt(32)));
        autoRestock=config.get("general","autoRestock",true).getBoolean(true);
        config.save();
    }
    @Mod.Instance("portablewarehouse164") public static Warehouse instance;
    @SidedProxy(clientSide="ltd.mc233.storage164.Client",serverSide="ltd.mc233.storage164.Warehouse$Gui") public static Gui gui;
    @Mod.EventHandler public void init(FMLInitializationEvent e){
        NetworkRegistry.instance().registerGuiHandler(this,gui);TickRegistry.registerTickHandler(new InventoryOps(),Side.SERVER);gui.init();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new Abilities());
    }
    @Mod.EventHandler public void commands(FMLServerStartingEvent e){
        UbCommand ub = new UbCommand();
        e.registerServerCommand(ub);
        for(String n:new String[]{"ps","psgrid","pscraft","psreload","psreindex"})ub.add(e,new Command(n));
        for(String n:AbilityCommand.NAMES)ub.add(e,new AbilityCommand(n));
    }
    @Mod.EventHandler public void stop(FMLServerStoppedEvent e){LocalFlight.clear();}
    static void say(EntityPlayer p,String s){p.func_70006_a(ChatMessageComponent.func_111066_d(s));}
    static void open(EntityPlayerMP p){
        if(p.field_71071_by.func_70445_o()!=null)return;
        if(p.field_71070_bA!=p.field_71069_bz)p.func_71053_j();
        FMLNetworkHandler.openGui(p,instance,0,p.field_70170_p,Store.of(p).craft?1:0,0,0);
    }
    public static class Gui implements IGuiHandler {
        public void init(){}
        public void receive(int op,DataInputStream in)throws IOException{}
        public Object getServerGuiElement(int id,EntityPlayer p,World w,int craft,int y,int z){return id==0?new Terminal(p,Store.of(p).craft):null;}
        public Object getClientGuiElement(int id,EntityPlayer p,World w,int craft,int y,int z){return null;}
    }
    public static class Command extends CommandBase{
        final String name;
        Command(String name){this.name=name;}
        public int compareTo(Object other){return func_71525_a((ICommand)other);}
        public String func_71517_b(){return name;}
        public String func_71518_a(ICommandSender p){return "/"+name;}
        public int func_82362_a(){return 0;}
        @Override public boolean func_71519_b(ICommandSender sender){return sender instanceof EntityPlayer;}
        public void func_71515_b(ICommandSender sender,String[] a){
            EntityPlayerMP p=func_71521_c(sender);Store s=Store.of(p);
            if(name.equals("psgrid")||name.equals("pscraft")){s.craft=a.length==0?!s.craft:"on".equalsIgnoreCase(a[0]);s.dirty();say(p,s.craft?"已启用合成终端":"已启用普通终端");return;}
            if(name.startsWith("psre")){s.dirty();say(p,"已刷新仓库索引");return;}
            if(a.length==1 && a[0].equals("deposit")){s.depositBag(p);return;}
            open(p);
            if(p.field_71070_bA instanceof Terminal){
                Terminal t=(Terminal)p.field_71070_bA;
                if(a.length>1 && a[0].equals("find"))t.query=func_82360_a(sender,a,1);
                else if(a.length==1)t.rowOffset=(int)Math.min(Integer.MAX_VALUE,6L*(func_71528_a(sender,a[0],1)-1));
                t.seen=-1;
            }
        }
    }
}
