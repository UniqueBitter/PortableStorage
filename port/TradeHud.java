// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.io.*;
import java.lang.reflect.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
public final class TradeHud {
    static int win=-1;
    static final long[] amounts=new long[18];
    static Field hover;
    static void receive(DataInputStream in)throws IOException{win=in.readInt();for(int i=0;i<18;i++)amounts[i]=in.readLong();}
    static void draw(Minecraft m){
        if(!(m.field_71462_r instanceof GuiContainer)||m.field_71439_g==null)return;
        GuiContainer g=(GuiContainer)m.field_71462_r;
        if(!Trade.TYPE.equals(g.field_74193_d.getClass().getName())||g.field_74193_d.field_75152_c!=win)return;
        try{if(hover==null){hover=GuiContainer.class.getDeclaredField("field_82320_o");hover.setAccessible(true);}
            Slot s=(Slot)hover.get(g);if(s!=null&&s.field_75222_d>=0&&s.field_75222_d<18&&s.func_75216_d())
                m.field_71466_p.func_78261_a("背包＋仓库货币："+amounts[s.field_75222_d],6,6,0xffffff);
        }catch(ReflectiveOperationException ignored){}
    }
}
