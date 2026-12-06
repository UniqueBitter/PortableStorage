// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.item.EntityItem;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.ForgeSubscribe;
import org.lwjgl.opengl.GL11;

public final class Glow extends Warehouse.Command {
    static boolean enabled,focus;
    static int radius;
    Glow(){super("glow");}
    @Override public java.util.List<String> func_71514_a(){
        return java.util.Arrays.asList("itemglow","loot");
    }
    static void init(){
        enabled=Warehouse.config.get("glow","enabled",true).getBoolean(true);
        focus=Warehouse.config.get("client","autoFocusSearch",true).getBoolean(true);
        radius=Math.max(4,Math.min(128,Warehouse.config.get("glow","radius",32).getInt(32)));
        Warehouse.config.save();
        ClientCommandHandler.instance.func_71560_a(new ClientUbCommand());
        Glow feature=new Glow();
        MinecraftForge.EVENT_BUS.register(feature);
        ClientCommandHandler.instance.func_71560_a(feature);
    }
    static void save(){
        Warehouse.config.get("glow","enabled",true).set(enabled);
        Warehouse.config.get("glow","radius",32).set(radius);
        Warehouse.config.save();
    }
    static void toggle(){enabled=!enabled;save();}
    public void func_71515_b(ICommandSender sender,String[] args){
        if(args.length==0)toggle();
        else{radius=func_71532_a(sender,args[0],4,128);enabled=true;save();}
        Warehouse.say(Minecraft.func_71410_x().field_71439_g,enabled?"已显示附近 "+radius+" 格的掉落物名牌":"已关闭掉落物名牌");
    }
    @ForgeSubscribe public void render(RenderWorldLastEvent event){
        Minecraft mc=Minecraft.func_71410_x();
        EntityPlayer player=mc.field_71439_g;
        if(!enabled||player==null||mc.field_71474_y.field_74319_N)return;
        FontRenderer font=mc.field_71466_p;
        float partial=event.partialTicks;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_COLOR_BUFFER_BIT|GL11.GL_CURRENT_BIT|GL11.GL_DEPTH_BUFFER_BIT);
        try{
            GL11.glDisable(GL11.GL_LIGHTING);
            GL11.glDepthMask(false);
            GL11.glColor4f(1,1,1,1);
            for(Object obj:player.field_70170_p.func_72872_a(EntityItem.class,player.field_70121_D.func_72314_b(radius,radius,radius))){
                EntityItem item=(EntityItem)obj;
                if(item.field_70128_L||player.func_70068_e(item)>radius*radius)continue;
                ItemStack stack=item.func_92059_d();
                if(stack==null||stack.field_77994_a<=0)continue;
                String name=stack.func_82833_r()+(stack.field_77994_a>1?" ×"+stack.field_77994_a:"");
                GL11.glPushMatrix();
                try{
                    GL11.glTranslated(item.field_70142_S+(item.field_70165_t-item.field_70142_S)*partial-RenderManager.field_78725_b,
                        item.field_70137_T+(item.field_70163_u-item.field_70137_T)*partial+.58-RenderManager.field_78726_c,
                        item.field_70136_U+(item.field_70161_v-item.field_70136_U)*partial-RenderManager.field_78723_d);
                    GL11.glRotatef(-RenderManager.field_78727_a.field_78735_i,0,1,0);
                    GL11.glRotatef(RenderManager.field_78727_a.field_78732_j,1,0,0);
                    GL11.glScalef(-.024f,-.024f,.024f);
                    font.func_78261_a(name,-font.func_78256_a(name)/2,0,0xffffff);
                }finally{GL11.glPopMatrix();}
            }
        }finally{GL11.glPopAttrib();}
    }
}
