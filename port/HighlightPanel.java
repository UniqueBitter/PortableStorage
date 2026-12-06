// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.*;
import net.minecraft.block.Block;
import net.minecraft.client.gui.*;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

public final class HighlightPanel extends GuiScreen {
    private final List<Block> catalog = BlockHighlights.catalog(), matches = new ArrayList<Block>();
    private GuiTextField search;
    private int x, y, rows, page;
    private boolean all, dragging;
    private String editing, status = "";
    private static final int W = 216;

    public void func_73866_w_() {
        rows=Math.max(1,Math.min(7,(field_73881_g-120)/20));
        x=(field_73880_f-W)/2; y=(field_73881_g-rows*20-123)/2;
        search=new GuiTextField(field_73886_k,x,y+2,W,16);
        Keyboard.enableRepeatEvents(true);
        Collections.sort(catalog,new Comparator<Block>() {
            public int compare(Block a,Block b){return BlockHighlights.id(a).compareTo(BlockHighlights.id(b));}
        });
        rebuild();
    }
    public void func_73874_b(){Keyboard.enableRepeatEvents(false); if (dragging) BlockHighlights.save();}
    public boolean func_73868_f(){return false;}
    private void rebuild() {
        matches.clear();field_73887_h.clear();
        if (editing != null) {
            button(12,x,y+25,104,"保存颜色");button(13,x+110,y+25,106,"返回");return;
        }
        String q=search.func_73781_b().toLowerCase(Locale.ROOT);
        for (Block b:catalog) {
            String id=BlockHighlights.id(b);
            if (all || BlockHighlights.colors.containsKey(id)) {
                if (id.toLowerCase(Locale.ROOT).contains(q) || b.func_71931_t().toLowerCase(Locale.ROOT).contains(q))
                    matches.add(b);
            }
        }
        int capacity=2*rows;
        page=Math.max(0,Math.min(page,Math.max(0,(matches.size()-1)/capacity)));
        for (int i=0;i<capacity && page*capacity+i<matches.size();i++) {
            Block b=matches.get(page*capacity+i);
            button(100+i,x+(i/rows)*110,y+22+(i%rows)*20,106,
                (BlockHighlights.selected.contains(BlockHighlights.id(b))?"§a✓ ":"")+b.func_71931_t());
        }
        int foot=y+24+rows*20;
        button(1,x,foot,24,"<");button(2,x+27,foot,78,all?"已追踪":"选择方块");
        button(3,x+108,foot,81,"仅非空箱 "+state(BlockHighlights.nonEmpty)).field_73742_g=field_73882_e.func_71401_C()!=null;
        button(4,x+192,foot,24,">");
        button(5,x,foot+44,67,"透视 "+state(BlockHighlights.enabled));
        button(6,x+70,foot+44,70,"夜视 "+state(BlockHighlights.night));
        button(7,x+143,foot+44,73,"完成");
        button(8,x,foot+65,W,"选择准星方块").field_73742_g=target()!=null;
    }
    private Block target() {
        net.minecraft.util.MovingObjectPosition hit=field_73882_e.field_71476_x;
        if (hit==null || hit.field_72308_g!=null || hit.field_72313_a != net.minecraft.util.EnumMovingObjectType.TILE || field_73882_e.field_71441_e==null) return null;
        Block block=BlockHighlights.block(field_73882_e.field_71441_e,hit.field_72311_b,hit.field_72312_c,hit.field_72309_d);
        return block==null || block.field_71990_ca==0 ? null : block;
    }
    private GuiButton button(int id,int x,int y,int w,String label){
        GuiButton b=new GuiButton(id,x,y,w,19,label);field_73887_h.add(b);return b;
    }
    private static String state(boolean on){return on?"开":"关";}
    protected void func_73875_a(GuiButton b) {
        int id=b.field_73741_f;
        if(id==7){field_73882_e.func_71373_a(null);return;}
        if(id==12){
            try {
                String hex=search.func_73781_b().trim();
                if (!hex.matches("[0-9A-Fa-f]{6}")) throw new NumberFormatException();
                if (!BlockHighlights.colors.containsKey(editing)) BlockHighlights.selected.add(editing);
                BlockHighlights.colors.put(editing,Integer.parseInt(hex,16));BlockHighlights.save();
            } catch(NumberFormatException e){status="请输入 6 位十六进制颜色";return;}
        }
        if(id==12 || id==13){editing=null;status="";search.func_73782_a("");}
        if (id==8 && target()!=null) {
            String key=BlockHighlights.id(target());
            if (!BlockHighlights.colors.containsKey(key)) BlockHighlights.colors.put(key,0x26f2ff);
            if (!BlockHighlights.selected.add(key)) BlockHighlights.selected.remove(key);
            all=false;page=0;BlockHighlights.save();
        }
        if(id==1)page--;
        if(id==4)page++;
        if(id==2){all=!all;page=0;}
        if(id==3)BlockHighlights.nonEmpty=!BlockHighlights.nonEmpty;
        if(id==5)BlockHighlights.enabled=!BlockHighlights.enabled;
        if(id==6)BlockHighlights.night=!BlockHighlights.night;
        if(id>=100){
            String key=BlockHighlights.id(matches.get(page*rows*2+id-100));
            if(!BlockHighlights.selected.add(key))BlockHighlights.selected.remove(key);
            if(!BlockHighlights.colors.containsKey(key))BlockHighlights.colors.put(key,0x26f2ff);
        }
        if(id==3||id==5||id==6||id>=100)BlockHighlights.save();
        rebuild();
    }
    protected void func_73864_a(int mx,int my,int key) {
        int slider=y+46+rows*20;
        if(editing==null && key==0 && mx>=x && mx<x+W && my>=slider && my<slider+18){
            dragging=true;moveSlider(mx);return;
        }
        if(editing==null && key==1 && mx>=x && mx<x+W && my>=y+22 && my<y+22+rows*20) {
            int at=page*2*rows+(mx-x)/110*rows+(my-y-22)/20;
            if(at<matches.size()){
                String keyId=BlockHighlights.id(matches.get(at));
                if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL)) {
                    BlockHighlights.selected.remove(keyId);BlockHighlights.colors.remove(keyId);
                    BlockHighlights.save();rebuild();return;
                }
                editing=keyId;
                Integer rgb=BlockHighlights.colors.get(editing);
                search.func_73782_a(String.format("%06X",rgb==null?0x26f2ff:rgb));
                search.func_73796_b(true); status="颜色 RGB（十六进制）";rebuild();
            }
            return;
        }
        search.func_73793_a(mx,my,key);super.func_73864_a(mx,my,key);
    }
    private void moveSlider(int mx){BlockHighlights.radius=8+Math.round(120F*Math.max(0,Math.min(W-1,mx-x))/(W-1));}
    protected void func_73869_a(char ch,int key){
        if(search.func_73802_a(ch,key)){
            if(editing==null){page=0;rebuild();}return;
        }
        super.func_73869_a(ch,key);
    }
    public void func_73863_a(int mx,int my,float partial){
        func_73873_v_();
        if(dragging){
            moveSlider(mx);
            if(!Mouse.isButtonDown(0)){dragging=false;BlockHighlights.save();}
        }
        func_73732_a(field_73886_k,editing==null?"方块透视 · 右键调色 · Ctrl+右键移除":status,field_73880_f/2,y-12,0xffffff);
        search.func_73795_f();
        if(editing==null){
            int sy=y+46+rows*20,knob=x+(W-5)*(BlockHighlights.radius-8)/120;
            func_73734_a(x,sy,x+W,sy+18,0xff363636);func_73734_a(knob,sy,knob+5,sy+18,0xff6da9b2);
            func_73732_a(field_73886_k,"范围 "+BlockHighlights.radius+" 格",field_73880_f/2,sy+5,0xffffff);
        }
        super.func_73863_a(mx,my,partial);
    }
}
