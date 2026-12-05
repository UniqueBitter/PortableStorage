// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.io.*;
import cpw.mods.fml.common.network.*;
import net.minecraft.entity.player.*;
import net.minecraft.item.ItemStack;
import net.minecraft.network.INetworkManager;
import net.minecraft.network.packet.*;

public final class Wire implements IPacketHandler {
    static final String CHANNEL="PSWarehouse164";
    static final int OPEN=1,QUICK=2,MAGNET=3,PICK=4,TAKE=5,ONE=6,BAG_TAKE=7,SEARCH=8,PAGE=9,SORT=10,REVERSE=11,
        TAB=12,NEW=13,RENAME=14,DELETE=15,ORDER=16,LOCK=17,RESTOCK=18,MATCH=19,CRAFT=20,FILL=22,BAG_PUT=23,
        DRAG_TAKE_BEGIN=24,DRAG_TAKE_END=25,SYNC=90,TRADE=91,MINING=92;
    static void action(int op,int win,long a,int b,String text){
        try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);
            out.writeByte(op);out.writeInt(win);out.writeLong(a);out.writeInt(b);out.writeUTF(text);
            PacketDispatcher.sendPacketToServer(PacketDispatcher.getPacket(CHANNEL,bytes.toByteArray()));
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    static void sync(EntityPlayerMP p,Terminal t){
        try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);Store s=t.store;
            out.writeByte(SYNC);out.writeInt(t.field_75152_c);out.writeInt(t.rowOffset);out.writeInt(t.total);out.writeUTF(t.query);out.writeInt(s.tab);
            out.writeByte(s.sort);out.writeBoolean(s.descending);out.writeByte(s.magnet);out.writeBoolean(s.match);out.writeBoolean(s.restock);
            out.writeLong(s.locked);out.writeByte(s.tabs.size());
            for(Store.Tab group:s.tabs){out.writeInt(group.id);out.writeUTF(group.name);}
            for(int i=0;i<Terminal.ROWS;i++){out.writeLong(t.ids[i]);out.writeLong(t.counts[i]);}
            PacketDispatcher.sendPacketToPlayer(PacketDispatcher.getPacket(CHANNEL,bytes.toByteArray()),(Player)p);
        }catch(IOException e){throw new IllegalStateException(e);}
    }
    public void onPacketData(INetworkManager mgr,Packet250CustomPayload packet,Player peer){
        if(!CHANNEL.equals(packet.field_73630_a)||packet.field_73629_c==null)return;
        try{DataInputStream in=new DataInputStream(new ByteArrayInputStream(packet.field_73629_c));int op=in.readUnsignedByte();
            if(!(peer instanceof EntityPlayerMP)){if(op==SYNC||op==TRADE||op==MINING)Warehouse.gui.receive(op,in);return;}
            if(packet.field_73629_c.length>480)return;
            EntityPlayerMP p=(EntityPlayerMP)peer;if(p.field_70128_L)return;
            int win=in.readInt();long a=in.readLong();int b=in.readInt();String text=in.readUTF();if(text.length()>96||in.available()!=0)return;
            Store s=Store.of(p);
            if(op==OPEN){if(p.field_71070_bA==p.field_71069_bz)Warehouse.open(p);return;}
            if(op==MAGNET){s.magnet=(s.magnet+1)%3;s.dirty();Warehouse.say(p,"仓库磁铁："+new String[]{"关","优先进背包","直接进仓库"}[s.magnet]);return;}
            if(op==QUICK){if(p.field_71070_bA instanceof Terminal||p.field_71070_bA==p.field_71069_bz)s.depositBag(p);return;}
            if(op==PICK){if(p.field_71070_bA==p.field_71069_bz)InventoryOps.pick(p,(int)(a>>32),b,(int)a);return;}
            if(!(p.field_71070_bA instanceof Terminal)||p.field_71070_bA.field_75152_c!=win)return;
            Terminal t=(Terminal)p.field_71070_bA;
            switch(op){
                case BAG_PUT:
                    if (p.field_71071_by.func_70445_o() != null) return;
                    s.depositInventorySlot(p, b, s.tab);
                    break;
                case DRAG_TAKE_BEGIN:
                    t.dragRows=t.ids.clone();t.select(a,BAG_TAKE);break;
                case DRAG_TAKE_END:t.dragRows=null;break;
                case TAKE:case ONE:case BAG_TAKE:t.select(a,op);break;
                case SEARCH:t.query=text;t.rowOffset=0;break;
                case PAGE:t.rowOffset=Math.max(0,Math.min(t.maxRow(),b));break;
                case SORT:t.rowOffset=0;s.sort=(s.sort+1)%4;s.dirty();break;
                case REVERSE:t.rowOffset=0;s.descending=!s.descending;s.dirty();break;
                case TAB:if(s.tabExists(b)){
                    ItemStack cursor=p.field_71071_by.func_70445_o();Store.Entry entry=s.get(cursor);
                    if(cursor!=null){if(entry!=null)entry.tab=Math.max(0,b);}
                    else{s.tab=b;t.rowOffset=0;}s.dirty();
                }break;
                case NEW:case RENAME:case DELETE:case ORDER:s.editTab(b,text.substring(0,Math.min(24,text.length())).trim(),op-NEW);break;
                case LOCK:if(b>=0&&b<36)s.lock(b,p.field_71071_by.field_70462_a[b]);break;
                case RESTOCK:s.restock=!s.restock;s.dirty();break;
                case MATCH:s.match=!s.match;s.dirty();break;
                case CRAFT:if(p.field_71071_by.func_70445_o()==null){s.craft=!s.craft;s.dirty();Warehouse.open(p);}return;
                case FILL:Recipes.fill(t,b!=0);break;
                default:return;
            }
            t.seen=-1;t.func_75142_b();
        }catch(IOException ignored){}
    }
}
