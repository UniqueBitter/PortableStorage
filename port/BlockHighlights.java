// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;

import java.util.*;
import java.io.*;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.RenderManager;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.*;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import org.lwjgl.opengl.GL11;
import ltd.mc233.storage164.ChestSnapshot;
import ltd.mc233.storage164.LocalFlight;

public final class BlockHighlights {
    static final Set<String> selected = new LinkedHashSet<String>();
    static final Map<String,Integer> colors = new LinkedHashMap<String,Integer>();
    static int radius = 32;
    static boolean enabled = true, night, nonEmpty;
    private static final File file = new File(Minecraft.func_71410_x().field_71412_D, "config/portablestorage-highlights.properties");
    private static final Map<Block,Integer> targets = new IdentityHashMap<Block,Integer>();
    private static boolean needsScan, stale = true;
    private static final List<Box> boxes = new ArrayList<Box>(), scanning = new ArrayList<Box>();
    private static final List<int[]> columns = new ArrayList<int[]>();
    private static World world;
    private static int column, tick, cx, cy, cz;
    private static EntityPlayer passing;
    private static boolean gammaChanged;
    private static float gamma;
    static {
        selected.add("54"); colors.put("54", 0x26f2ff);
        if (file.isFile()) {
            Properties props = new Properties();
            try (InputStream input = new FileInputStream(file)) {
                props.load(input);
                radius = Math.max(8, Math.min(128, Integer.parseInt(props.getProperty("range","32"))));
                enabled = Boolean.parseBoolean(props.getProperty("enabled","true"));
                night = Boolean.parseBoolean(props.getProperty("night","false"));
                nonEmpty = Boolean.parseBoolean(props.getProperty("nonEmpty","false"));
                selected.clear(); colors.clear();
                for (String k : props.stringPropertyNames()) if (k.startsWith("color.")) {
                    String id = k.substring(6);
                    colors.put(id, Integer.parseInt(props.getProperty(k),16) & 0xffffff);
                    if (Boolean.parseBoolean(props.getProperty("show."+id))) selected.add(id);
                }
            } catch (IOException | NumberFormatException e) { e.printStackTrace(); }
        }
    }

    static void save() {
        Properties p = new Properties();
        p.setProperty("range", Integer.toString(radius));
        p.setProperty("enabled", Boolean.toString(enabled));
        p.setProperty("night", Boolean.toString(night));
        p.setProperty("nonEmpty", Boolean.toString(nonEmpty));
        for (Map.Entry<String,Integer> e : colors.entrySet()) {
            p.setProperty("color."+e.getKey(),Integer.toHexString(e.getValue()));
            p.setProperty("show."+e.getKey(),Boolean.toString(selected.contains(e.getKey())));
        }
        file.getParentFile().mkdirs();
        try (OutputStream out = new FileOutputStream(file)) { p.store(out,"PortableStorage"); }
        catch (IOException e) { e.printStackTrace(); }
        reset();
    }
    static String id(Block block) { return Integer.toString(block.field_71990_ca); }
    static Block block(World w, int x, int y, int z) { return Block.field_71973_m[w.func_72798_a(x,y,z)]; }
    static List<Block> catalog() {
        List<Block> all = new ArrayList<Block>();
        for (Block b : Block.field_71973_m) if (b != null && b.field_71990_ca != 0) all.add(b);
        return all;
    }

    static void reset() { stale=true; boxes.clear(); scanning.clear(); columns.clear(); column = 0; tick = 0; }
    public static void tick() {
        Minecraft field_73882_e = Minecraft.func_71410_x();
        EntityPlayer p = field_73882_e.field_71439_g;
        if (world != field_73882_e.field_71441_e) { reset(); world = field_73882_e.field_71441_e; }
        ChestSnapshot.request(enabled && nonEmpty && p != null ? field_73882_e.func_71401_C() : null, radius);
        if (p == null || world == null) { passing=null; return; }
        if (LocalFlight.clientActive(field_73882_e.func_71401_C(), p)) { p.field_70145_X = true; passing=p; }
        else if (passing == p) { p.field_70145_X=false; passing=null; }
        if (!enabled || selected.isEmpty()) return;
        if (stale) {
            targets.clear(); needsScan=false;
            for (Block b : catalog()) {
                String key=id(b);
                if (!selected.contains(key)) continue;
                targets.put(b, colors.get(key));
                if (!(b instanceof net.minecraft.block.BlockChest || b instanceof net.minecraft.block.BlockEnderChest))
                    needsScan=true;
            }
            stale=false;
        }
        if (tick++ % 3 == 0) refreshChests(p);
        if (!needsScan) return;
        if (column == columns.size()) begin(p);
        long until = System.nanoTime() + 2000000L;
        for (int i=0; i<3 && column < columns.size(); i++) {
            int[] chunk = columns.get(column++);
            scan(chunk[0],chunk[1]);
            if (System.nanoTime() >= until) break;
        }
        if (column == columns.size()) {
            for (Iterator<Box> it = boxes.iterator(); it.hasNext();) if (!it.next().chest) it.remove();
            boxes.addAll(scanning);
        }
    }
    private static void begin(EntityPlayer p) {
        cx=(int)Math.floor(p.field_70165_t); cy=(int)Math.floor(p.field_70163_u); cz=(int)Math.floor(p.field_70161_v);
        scanning.clear(); columns.clear(); column=0;
        int r=(radius+15)/16;
        for (int ring=0;ring<=r;ring++) {
            for (int x=-ring;x<=ring;x++) for (int z=-ring;z<=ring;z++)
                if (Math.max(Math.abs(x),Math.abs(z))==ring) columns.add(new int[]{(cx>>4)+x,(cz>>4)+z});
        }
    }
    private static void scan(int chunkX,int chunkZ) {
        if (!world.func_72863_F().func_73149_a(chunkX,chunkZ) || scanning.size()>=1024) return;
        net.minecraft.world.chunk.Chunk chunk = world.func_72964_e(chunkX,chunkZ);
        for (int y=Math.max(0,cy-radius); y<=Math.min(world.func_72800_K()-1,cy+radius); y++) {
            if (chunk.func_76587_i()[y>>4] == null) { y |= 15; continue; }
            int dy=y-cy;
            for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                int wx=(chunkX<<4)+x,wz=(chunkZ<<4)+z,dx=wx-cx,dz=wz-cz;
                if (dx*dx+dy*dy+dz*dz>radius*radius) continue;
                Block b=Block.field_71973_m[chunk.func_76610_a(x,y,z)];
                if (b==null || b instanceof net.minecraft.block.BlockChest || b instanceof net.minecraft.block.BlockEnderChest) continue;
                Integer rgb=targets.get(b);
                if (rgb!=null) {
                    scanning.add(new Box(wx,y,wz,wx+1,wz+1,rgb,false));
                    if (scanning.size()>=1024) return;
                }
            }
        }
    }
    private static void refreshChests(EntityPlayer p) {
        for (Iterator<Box> it=boxes.iterator();it.hasNext();) if (it.next().chest) it.remove();
        Set<Long> seen=new HashSet<Long>();
        for (Object o : world.field_73009_h) {
            if (!(o instanceof TileEntityChest) && !(o instanceof TileEntityEnderChest)) continue;
            TileEntity t=(TileEntity)o; int x=t.field_70329_l,y=t.field_70330_m,z=t.field_70327_n;
            if (t.func_70320_p() || p.func_70092_e(x+.5,y+.5,z+.5)>radius*radius || !seen.add(ChestSnapshot.key(x,y,z))) continue;
            Block b=t.func_70311_o();
            if (!selected.contains(id(b))) continue;
            int x2=x,z2=z;
            if (o instanceof TileEntityChest) for (int[] off : SIDES) {
                int nx=x+off[0],nz=z+off[1];
                if (world.func_72899_e(nx,y,nz) && block(world,nx,y,nz)==b) {
                    x2=nx; z2=nz; seen.add(ChestSnapshot.key(nx,y,nz)); break;
                }
            }
            if (nonEmpty && Minecraft.func_71410_x().func_71401_C()!=null
                    && !ChestSnapshot.contains(p.field_71093_bK,x,y,z) && !ChestSnapshot.contains(p.field_71093_bK,x2,y,z2)) continue;
            boxes.add(new Box(Math.min(x,x2),y,Math.min(z,z2),Math.max(x,x2)+1,Math.max(z,z2)+1,colors.get(id(b)),true));
        }
    }
    private static final int[][] SIDES={{1,0},{-1,0},{0,1},{0,-1}};
    private static final class Box {
        final int x,y,z,x2,z2,rgb; final boolean chest;
        Box(int x,int y,int z,int x2,int z2,int rgb,boolean chest) {
            this.x=x;this.y=y;this.z=z;this.x2=x2;this.z2=z2;this.rgb=rgb;this.chest=chest;
        }
    }
    public static void gamma(boolean start) {
        Minecraft field_73882_e=Minecraft.func_71410_x();
        if (start && night && field_73882_e.field_71441_e != null && !gammaChanged) {
            gamma=field_73882_e.field_71474_y.field_74333_Y; gammaChanged=true; field_73882_e.field_71474_y.field_74333_Y=16F;
        } else if (!start && gammaChanged) { field_73882_e.field_71474_y.field_74333_Y=gamma; gammaChanged=false; }
    }
    @net.minecraftforge.event.ForgeSubscribe public void render(RenderWorldLastEvent e) {
        if (!enabled || boxes.isEmpty() || world != Minecraft.func_71410_x().field_71441_e) return;
        GL11.glPushAttrib(GL11.GL_ENABLE_BIT|GL11.GL_DEPTH_BUFFER_BIT|GL11.GL_CURRENT_BIT|GL11.GL_LINE_BIT);
        GL11.glPushMatrix();
        try {
            GL11.glTranslated(-RenderManager.field_78725_b,-RenderManager.field_78726_c,-RenderManager.field_78723_d);
            GL11.glDisable(GL11.GL_TEXTURE_2D);GL11.glDisable(GL11.GL_LIGHTING);GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);GL11.glLineWidth(1.5F);
            GL11.glBegin(GL11.GL_LINES);
            for (Box b : boxes) {
                GL11.glColor3f((b.rgb>>16 &255)/255F,(b.rgb>>8 &255)/255F,(b.rgb&255)/255F);
                for (int i=0;i<8;i++) for (int bit=1; bit<=4;bit<<=1) if ((i&bit)==0) {
                    vertex(b,i);vertex(b,i|bit);
                }
            }
            GL11.glEnd();
        } finally { GL11.glPopMatrix(); GL11.glPopAttrib(); }
    }
    private static void vertex(Box b,int i) {
        GL11.glVertex3i((i&1)==0?b.x:b.x2,b.y+((i>>1)&1),(i&4)==0?b.z:b.z2);
    }
}
