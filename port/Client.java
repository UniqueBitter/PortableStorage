// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.util.*;
import java.io.*;
import cpw.mods.fml.client.registry.KeyBindingRegistry;
import cpw.mods.fml.common.*;
import cpw.mods.fml.common.registry.*;
import cpw.mods.fml.relauncher.Side;
import net.minecraft.client.Minecraft;
import net.minecraft.client.settings.KeyBinding;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.util.MovingObjectPosition;
import net.minecraft.world.World;
import org.lwjgl.input.*;

public final class Client extends Warehouse.Gui {
    static final String[] LABELS={"打开随身仓库","一键收纳","切换仓库磁铁","方块透视设置"};
    @Override public void init(){
        Glow.init();
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(new BlockHighlights());
        for(int i=0;i<LABELS.length;i++){
            String k=i==0?"key.portablewarehouse164":"key.portablewarehouse164."+i;
            LanguageRegistry.instance().addStringLocalization(k,"zh_CN",LABELS[i]);LanguageRegistry.instance().addStringLocalization(k,"en_US",LABELS[i]);
        }
        KeyBindingRegistry.registerKeyBinding(new Keys());
        TickRegistry.registerTickHandler(new ExtraInput(),Side.CLIENT);
    }
    public Object getClientGuiElement(int id,EntityPlayer p,World w,int craft,int y,int z){return id==0?new WarehouseScreen(new Terminal(p,craft!=0)):null;}
    public void receive(int op,DataInputStream in)throws IOException{
        if(op==Wire.MINING){Abilities.clientMining=in.readUnsignedShort();return;}
        Minecraft mc=Minecraft.func_71410_x();if(op==Wire.TRADE){TradeHud.receive(in);return;}
        int win=in.readInt();if(!(mc.field_71462_r instanceof WarehouseScreen))return;
        WarehouseScreen screen=(WarehouseScreen)mc.field_71462_r;if(screen.t.field_75152_c==win)screen.sync(in);
    }
    static void global(int op){Wire.action(op,0,0,0,"");}
    static class Keys extends KeyBindingRegistry.KeyHandler{
        static KeyBinding open;
        static KeyBinding[] bindings(){
            int[] codes={46,33,37,24};KeyBinding[] keys=new KeyBinding[codes.length];
            for(int i=0;i<keys.length;i++)keys[i]=new KeyBinding(i==0?"key.portablewarehouse164":"key.portablewarehouse164."+i,codes[i]);
            open=keys[0];return keys;
        }
        Keys(){super(bindings(),new boolean[LABELS.length]);}
        public EnumSet<TickType> ticks(){return EnumSet.of(TickType.CLIENT);}
        public String getLabel(){return "WarehouseKeys";}
        public void keyDown(EnumSet<TickType> type,KeyBinding key,boolean end,boolean first){
            Minecraft m=Minecraft.func_71410_x();if(!end||m.field_71439_g==null||m.field_71462_r!=null)return;
            if(key==keyBindings[0])global(Wire.OPEN);else if(key==keyBindings[1])global(Wire.QUICK);else if(key==keyBindings[2])global(Wire.MAGNET);
            else if(key==keyBindings[3])m.func_71373_a(new HighlightPanel());
        }
        public void keyUp(EnumSet<TickType> t,KeyBinding k,boolean e){}
    }
    static class ExtraInput implements ITickHandler {
        boolean wasPick;
        public EnumSet<TickType> ticks(){return EnumSet.of(TickType.CLIENT,TickType.RENDER);}
        public String getLabel(){return "WarehousePickAndTrade";}
        public void tickStart(EnumSet<TickType> t,Object...d){if(t.contains(TickType.RENDER))BlockHighlights.gamma(true);}
        public void tickEnd(EnumSet<TickType> t,Object...d){
            Minecraft m=Minecraft.func_71410_x();
            if(m.field_71439_g==null)Abilities.clientMining=0;
            if(t.contains(TickType.RENDER)){BlockHighlights.gamma(false);TradeHud.draw(m);return;}
            BlockHighlights.tick();
            int code=m.field_71474_y.field_74322_I.field_74512_d;
            boolean pick=code<0?Mouse.isButtonDown(code+100):code>0&&Keyboard.isKeyDown(code);
            if(pick&&!wasPick&&m.field_71439_g!=null&&m.field_71462_r==null){
                MovingObjectPosition hit=m.field_71476_x;
                if(hit!=null && hit.field_72308_g==null)Wire.action(Wire.PICK,0,((long)hit.field_72311_b<<32)|(hit.field_72309_d&0xffffffffL),hit.field_72312_c,"");
            }
            wasPick=pick;
        }
    }
}
