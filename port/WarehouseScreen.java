// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.*;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

final class WarehouseScreen extends GuiContainer {
    private static final int WIDTH=195, HEIGHT=222, GRID=18, BAR=175;
    private static final int FACE=0xffc6c6c6, LIGHT=0xffffffff, SHADOW=0xff555555;
    private static final int DARK=0xff373737, FILL=0xff8b8b8b, LABEL=0x404040;
    private static final ResourceLocation ICONS=new ResourceLocation("portablewarehouse164","textures/gui/icons.png");
    private static final int[] SORT_ICONS={1,2,3,10};
    private static final String[] SORT_NAMES={"名字","数量","类型","时间"};
    final Terminal t;
    private final List<Store.Tab> tabs=new ArrayList<Store.Tab>();
    private final String[] counts=new String[54];
    private final long[] dragIds=new long[54];
    private final Set<Long> taken=new HashSet<Long>();
    private GuiTextField search,editor;
    private int tab,allView,sort,magnet,editId,editOp,editX,editY,wantedRow;
    private long locks;
    private boolean descending,match,restock,sliding,withdrawing,depositing,customPress,receivedState;
    private long visitedBag;
    private String query="";

    WarehouseScreen(Terminal terminal){
        super(terminal);t=terminal;field_74194_b=t.crafting?254:WIDTH;field_74195_c=HEIGHT;
    }
    public void func_73866_w_(){
        super.func_73866_w_();
        search=new GuiTextField(field_73886_k,field_74198_m+99,field_74197_n+7,87,10);
        search.func_73786_a(false);search.func_73804_f(64);search.func_73782_a(query);search.func_73796_b(Glow.focus);
        editor=null;
    }
    public void func_73876_c(){
        super.func_73876_c();search.func_73780_a();if(editor!=null)editor.func_73780_a();
    }
    void sync(DataInputStream in)throws IOException{
        t.rowOffset=in.readInt();t.total=in.readInt();
        if(!sliding)wantedRow=t.rowOffset;
        String serverQuery=in.readUTF();
        if(!search.func_73806_l()||!receivedState&&query.isEmpty()){
            search.func_73782_a(serverQuery);query=serverQuery;
        }
        receivedState=true;
        tab=in.readInt();if(tab<=0)allView=tab;
        sort=in.readUnsignedByte();descending=in.readBoolean();magnet=in.readUnsignedByte();
        match=in.readBoolean();restock=in.readBoolean();locks=in.readLong();
        tabs.clear();int size=in.readUnsignedByte();
        for(int i=0;i<size;i++)tabs.add(new Store.Tab(in.readInt(),in.readUTF()));
        for(int i=0;i<54;i++){
            t.ids[i]=in.readLong();t.counts[i]=in.readLong();
            counts[i]=compact(t.counts[i]);
        }
    }
    private static String compact(long n){
        if(n>=1000000)return String.format(Locale.ROOT,"%.1fM",n/1000000.0);
        if(n>=1000)return String.format(Locale.ROOT,"%.1fK",n/1000.0);
        return Long.toString(n);
    }
    private void send(int op,long a,int b,String value){Wire.action(op,t.field_75152_c,a,b,value);}
    private void send(int op){send(op,0,0,"");}
    private void rect(int x,int y,int w,int h,int color){
        func_73734_a(field_74198_m+x,field_74197_n+y,field_74198_m+x+w,field_74197_n+y+h,color);
    }
    private void text(int x,int y,String value,int color){
        field_73886_k.func_78276_b(value,field_74198_m+x,field_74197_n+y,color);
    }
    private void raised(int x,int y,int w,int h,int fill,int light,int dark){
        rect(x,y,w,h,fill);rect(x,y,w,1,light);rect(x,y,1,h,light);
        rect(x+1,y+h-1,w-1,1,dark);rect(x+w-1,y+1,1,h-1,dark);
    }
    private void slot(Slot s){
        int x=s.field_75223_e,y=s.field_75221_f;
        rect(x-1,y-1,18,18,DARK);rect(x,y,17,17,LIGHT);rect(x,y,16,16,FILL);
    }
    private void icon(int x,int y,int tile,boolean green){
        field_73882_e.func_110434_K().func_110577_a(ICONS);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA,GL11.GL_ONE_MINUS_SRC_ALPHA);
        if(green)GL11.glColor4f(.118f,.49f,.196f,1);else GL11.glColor4f(.216f,.216f,.216f,1);
        GL11.glPushMatrix();
        GL11.glTranslatef(field_74198_m+x+1,field_74197_n+y+1,0);
        GL11.glScalef(9f/16,9f/16,1);
        func_73729_b(0,0,tile*16,0,16,16);
        GL11.glPopMatrix();GL11.glColor4f(1,1,1,1);
    }
    private int stripHit(int x,int y,int left,int size){
        int dy=y-4;
        if(x<left||x>=left+11||dy<0||dy%13>=11||dy/13>=size)return -1;
        return dy/13;
    }
    private int tabsShown(){return tabs.size()+1+(tabs.size()<15?1:0);}
    private boolean in(int x,int y,int left,int top,int w,int h){
        return x>=left&&x<left+w&&y>=top&&y<top+h;
    }
    private String tabName(int i){String s=tabs.get(i-1).name;return s.isEmpty()?Integer.toString(i):s;}
    protected void func_74185_a(float partial,int mx,int my){
        int x=mx-field_74198_m,y=my-field_74197_n;
        GL11.glColor4f(1,1,1,1);
        raised(0,0,field_74194_b,HEIGHT,FACE,LIGHT,SHADOW);
        for(Object item:t.field_75151_b)slot((Slot)item);
        text(8,6,t.crafting?"随身仓库 · 合成":"随身仓库",LABEL);
        text(8,128,"共 "+t.total+" 种",LABEL);
        rect(96,4,92,13,DARK);rect(97,5,90,11,0xff000000);search.func_73795_f();
        rect(BAR-1,GRID-1,12,108,DARK);rect(BAR,GRID,11,107,LIGHT);rect(BAR,GRID,10,106,DARK);
        int offset=t.maxRow()==0?0:(int)(91L*(sliding?wantedRow:t.rowOffset)/t.maxRow());
        raised(BAR,GRID+offset,10,15,FACE,LIGHT,SHADOW);
        int button=stripHit(x,y,-13,5);
        int[] tiles={0,SORT_ICONS[sort],descending?5:4,Glow.focus?6:7,restock?8:9};
        for(int i=0;i<tiles.length;i++){
            int top=4+i*13;
            raised(-13,top,11,11,i==button?0xffa7a7a7:FILL,0xffefefef,DARK);
            icon(-13,top,tiles[i],i==0&&match);
        }
        int left=field_74194_b+2;
        for(int i=0;i<tabsShown();i++){
            int top=4+i*13;
            boolean active=i==0?tab<=0:i<=tabs.size()&&tabs.get(i-1).id==tab;
            raised(left,top,11,11,active?LIGHT:FILL,0xffefefef,DARK);
            if(i==0){
                for(int row=0;row<2;row++)for(int col=0;col<2;col++)rect(left+2+col*4,top+2+row*4,3,3,DARK);
            }else{
                String label=i>tabs.size()?"+":tabName(i).substring(0,1);
                text(left+(11-field_73886_k.func_78256_a(label))/2+1,top+2,label,LABEL);
            }
        }
        if(t.crafting){
            text(193,16,"合成",LABEL);text(215,84,"↓",LABEL);
            raised(193,121,53,13,in(x,y,193,121,53,13)?0xffa7a7a7:FILL,0xffefefef,DARK);
            text(197,124,"配方填料",LABEL);
        }
    }
    protected void func_74189_g(int mx,int my){
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_DEPTH_BUFFER_BIT);
        GL11.glDisable(GL11.GL_LIGHTING);GL11.glDisable(GL11.GL_DEPTH_TEST);
        for(int i=0;i<54;i++)if(t.counts[i]>0){
            Slot s=t.func_75139_a(i);String n=counts[i];
            field_73886_k.func_78261_a(n,s.field_75223_e+17-field_73886_k.func_78256_a(n),s.field_75221_f+9,0xffffff);
        }
        for(int i=0;i<36;i++)if((locks&(1L<<Terminal.bagSlot(i)))!=0){
            Slot s=t.func_75139_a(54+i);int x=s.field_75223_e,y=s.field_75221_f;
            func_73734_a(x,y,x+16,y+16,0x33ffd24d);func_73734_a(x+8,y,x+16,y+9,0xc8202020);
            int gold=0xffffd24d;
            func_73734_a(x+10,y+1,x+14,y+2,gold);func_73734_a(x+10,y+2,x+11,y+5,gold);
            func_73734_a(x+13,y+2,x+14,y+5,gold);func_73734_a(x+9,y+4,x+15,y+9,gold);
            func_73734_a(x+11,y+6,x+13,y+8,0xff231a00);
        }
        GL11.glPopAttrib();
    }
    private String tip(int x,int y){
        switch(stripHit(x,y,-13,5)){
            case 0:return (match?"匹配已有物品":"全部收纳")+"\n左键收纳，右键切换模式";
            case 1:return "排序："+SORT_NAMES[sort]+"\n右键切换合成终端";
            case 2:return descending?"降序":"升序";
            case 3:return "自动聚焦："+(Glow.focus?"开":"关")+"\n右键切换掉落物名牌";
            case 4:return "自动补货："+(restock?"开":"关")+"\n右键切换磁铁（"+new String[]{"关","背包","仓库"}[magnet]+"）";
        }
        int i=stripHit(x,y,field_74194_b+2,tabsShown());
        if(i==0)return allView==-1?"未分类 · 右键切回全部":"全部 · 右键看未分类";
        if(i>tabs.size())return "新建标签";
        if(i>0)return tabName(i)+"\n右键改名，中键排序，Shift＋右键删除";
        if(t.crafting&&in(x,y,193,121,53,13))return "根据搜索内容或光标物品填料\nShift＋左键尽量多填";
        return null;
    }
    public void func_73863_a(int mx,int my,float partial){
        super.func_73863_a(mx,my,partial);
        int buttonX=Math.max(-field_74198_m,-27), buttonY=field_74195_c-18;
        rect(buttonX,buttonY,25,15,0xff505050);text(buttonX+2,buttonY+3,"透视",0xffffff);
        if(editor!=null){
            GL11.glDisable(GL11.GL_LIGHTING);GL11.glDisable(GL11.GL_DEPTH_TEST);
            rect(editX-4,editY-15,148,39,0xf01a1a1a);
            text(editX,editY-12,editOp==Wire.ORDER?"输入新序号（1–"+tabs.size()+"）":"重命名标签",0xffffff);
            editor.func_73795_f();GL11.glEnable(GL11.GL_DEPTH_TEST);return;
        }
        String hint=tip(mx-field_74198_m,my-field_74197_n);
        if(hint!=null)super.func_102021_a(Arrays.asList(hint.split("\n")),mx,my);
    }
    protected void func_102021_a(List lines,int mx,int my){
        if(editor!=null)return;
        int i=grid(mx-field_74198_m,my-field_74197_n);
        if(i>=0&&t.counts[i]>0){lines=new ArrayList(lines);lines.add("§7数量："+t.counts[i]);}
        super.func_102021_a(lines,mx,my);
    }
    private int grid(int x,int y){
        return in(x,y,7,17,162,108)?(y-17)/18*9+(x-7)/18:-1;
    }
    private int bag(int x,int y){
        if(in(x,y,7,138,162,54))return 9+(y-138)/18*9+(x-7)/18;
        return in(x,y,7,196,162,18)?(x-7)/18:-1;
    }
    private boolean shift(){return Keyboard.isKeyDown(42)||Keyboard.isKeyDown(54);}
    private void edit(int op,Store.Tab group,int position){
        editId=group.id;editOp=op;editX=(field_74194_b-140)/2;editY=(HEIGHT-20)/2;
        editor=new GuiTextField(field_73886_k,field_74198_m+editX,field_74197_n+editY,140,20);
        editor.func_73804_f(op==Wire.ORDER?2:24);editor.func_73782_a(op==Wire.ORDER?Integer.toString(position):group.name);
        editor.func_73796_b(true);editor.func_73800_i(0);
    }
    private void endEdit(boolean commit){
        if(commit)send(editOp,0,editId,editor.func_73781_b());
        editor=null;
    }
    private void tool(int i,int mouse){
        if(mouse>1)return;
        switch(i){
            case 0:send(mouse==0?Wire.QUICK:Wire.MATCH);break;
            case 1:send(mouse==0?Wire.SORT:Wire.CRAFT);break;
            case 2:if(mouse==0)send(Wire.REVERSE);break;
            case 3:
                if(mouse==1){Glow.toggle();break;}
                Glow.focus=!Glow.focus;
                Warehouse.config.get("client","autoFocusSearch",true).set(Glow.focus);Warehouse.config.save();
                search.func_73796_b(Glow.focus);break;
            case 4:send(mouse==0?Wire.RESTOCK:Wire.MAGNET);break;
        }
    }
    private void tabClick(int i,int mouse){
        if(i>tabs.size()){if(mouse==0)send(Wire.NEW);return;}
        if(i==0){
            if(mouse==1&&t.owner.field_71071_by.func_70445_o()==null){allView=allView==0?-1:0;send(Wire.TAB,0,allView,"");}
            else if(mouse==0)send(Wire.TAB,0,allView,"");
            return;
        }
        Store.Tab group=tabs.get(i-1);
        if(mouse==2)edit(Wire.ORDER,group,i);
        else if(mouse==1&&shift())send(Wire.DELETE,0,group.id,"");
        else if(mouse==1)edit(Wire.RENAME,group,i);
        else if(mouse==0)send(Wire.TAB,0,group.id,"");
    }
    protected void func_73864_a(int mx,int my,int mouse){
        if(mouse==0 && in(mx,my,Math.max(0,field_74198_m-27),field_74197_n+field_74195_c-18,25,15)){
            field_73882_e.func_71373_a(new HighlightPanel());return;
        }
        customPress=true;int x=mx-field_74198_m,y=my-field_74197_n;
        if(editor!=null){
            if(in(x,y,editX,editY,140,20))editor.func_73793_a(mx,my,mouse);else endEdit(true);
            return;
        }
        if(in(x,y,96,4,92,13)){
            search.func_73793_a(mx,my,mouse);search.func_73796_b(true);
            if(mouse==1){query="";search.func_73782_a("");send(Wire.SEARCH,0,0,"");}return;
        }
        search.func_73796_b(false);
        int button=stripHit(x,y,-13,5);
        if(button>=0){tool(button,mouse);return;}
        int ti=stripHit(x,y,field_74194_b+2,tabsShown());
        if(ti>=0){tabClick(ti,mouse);return;}
        if(in(x,y,BAR-1,GRID-1,12,108)){if(mouse==0){sliding=true;scrollTo(y);}return;}
        if(t.crafting&&in(x,y,193,121,53,13)){if(mouse==0)send(Wire.FILL,0,shift()?1:0,"");return;}
        int i=grid(x,y);
        if(i>=0){
            if(mouse<=1){
                withdrawing=mouse==0&&shift();taken.clear();
                if(withdrawing){System.arraycopy(t.ids,0,dragIds,0,54);taken.add(t.ids[i]);}
                send(withdrawing?Wire.DRAG_TAKE_BEGIN:mouse==1?Wire.ONE:Wire.TAKE,t.ids[i],0,"");
            }
            return;
        }
        int k=bag(x,y);
        if(mouse==0&&shift()&&k>=0&&t.owner.field_71071_by.func_70445_o()==null){
            depositing=true;visitedBag=0;deposit(k);return;
        }
        if(mouse==2&&k>=0){send(Wire.LOCK,0,k,"");return;}
        customPress=false;super.func_73864_a(mx,my,mouse);
    }
    private void deposit(int slot){
        if(slot<0)return;
        long bit=1L<<slot;
        if((visitedBag&bit)!=0)return;
        visitedBag|=bit;
        if((locks&bit)==0&&t.owner.field_71071_by.field_70462_a[slot]!=null)send(Wire.BAG_PUT,0,slot,"");
    }
    private void row(int n){
        int dest=Math.max(0,Math.min(t.maxRow(),n));
        if(wantedRow!=dest){wantedRow=dest;send(Wire.PAGE,0,dest,"");}
    }
    private void scrollTo(int y){row((int)Math.round((y-GRID-7)*(double)t.maxRow()/91));}
    protected void func_85041_a(int mx,int my,int b,long time){
        int y=my-field_74197_n;
        if(sliding){scrollTo(y);return;}
        if(depositing){deposit(bag(mx-field_74198_m,y));return;}
        if(withdrawing){
            int i=grid(mx-field_74198_m,y);if(i>=0&&dragIds[i]!=0&&taken.add(dragIds[i]))send(Wire.BAG_TAKE,dragIds[i],0,"");return;
        }
        if(!customPress)super.func_85041_a(mx,my,b,time);
    }
    protected void func_73879_b(int mx,int my,int b){
        if(withdrawing)send(Wire.DRAG_TAKE_END);
        sliding=false;withdrawing=false;depositing=false;taken.clear();
        if(!customPress)super.func_73879_b(mx,my,b);customPress=false;
    }
    public void func_73867_d(){
        super.func_73867_d();int wheel=Mouse.getEventDWheel();if(editor==null&&!withdrawing&&!depositing&&wheel!=0)row(wantedRow+(wheel>0?-1:1));
    }
    protected void func_73869_a(char ch,int key){
        boolean enter=key==28||key==156;
        if(editor!=null){
            if(key==1||enter)endEdit(enter);else editor.func_73802_a(ch,key);return;
        }
        if(!search.func_73806_l()&&key==Client.Keys.open.field_74512_d){super.func_73869_a(ch,1);return;}
        if(key==1){super.func_73869_a(ch,key);return;}
        if(enter){query=search.func_73781_b();send(Wire.SEARCH,0,0,query);return;}
        if(search.func_73806_l()){
            if(query.isEmpty()&&key==field_73882_e.field_71474_y.field_74315_B.field_74512_d){super.func_73869_a(ch,key);return;}
            if(search.func_73802_a(ch,key)){query=search.func_73781_b();send(Wire.SEARCH,0,0,query);}return;
        }
        super.func_73869_a(ch,key);
    }
}
