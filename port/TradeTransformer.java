// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164.asm;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
public class TradeTransformer implements IClassTransformer,Opcodes {
    private static final String NPC_INV="noppes/common/entity/data/DataInventory";
    private static final String DROPS="ltd/mc233/storage164/NpcDrops";
    private static final String INV_TYPE="L"+DROPS+"$Inventory;";
    public byte[] transform(String raw,String name,byte[] bytes){
        if (bytes != null && ("net.minecraft.network.NetServerHandler".equals(name) || "ka".equals(raw)))
            return flyingCollisions(bytes);
        if(bytes!=null && ("noppes.common.entity.EntityNPCInterface".equals(name)||
            "noppes.common.entity.data.DataInventory".equals(name)))return npcDrops(bytes);
        if(bytes!=null && ("net.minecraft.item.ItemStack".equals(name)||"ye".equals(raw)))return eternal(bytes);
        if(!"noppes.common.containers.ContainerNPCTrader".equals(name)||bytes==null)return bytes;
        ClassNode c=new ClassNode();new ClassReader(bytes).accept(c,0);
        for(Object entry:c.methods){
            MethodNode m=(MethodNode)entry;
            boolean pay=m.name.equals("canBuy")&&m.desc.endsWith(")Z")&&Type.getArgumentTypes(m.desc).length==2;
            boolean shift=(m.name.equals("b")||m.name.equals("func_82846_b"))&&m.desc.matches("\\(L[^;]+;I\\)L[^;]+;");
            if(!pay&&!shift)continue;
            InsnList head=new InsnList();
            if(pay){head.add(new VarInsnNode(ALOAD,1));head.add(new VarInsnNode(ALOAD,2));}
            else{head.add(new VarInsnNode(ALOAD,0));head.add(new VarInsnNode(ALOAD,1));head.add(new VarInsnNode(ILOAD,2));}
            head.add(new MethodInsnNode(INVOKESTATIC,"ltd/mc233/storage164/Trade",pay?"supplement":"shift",pay?"(Ljava/lang/Object;Ljava/lang/Object;)Z":"(Ljava/lang/Object;Ljava/lang/Object;I)Z"));
            LabelNode original=new LabelNode();head.add(new JumpInsnNode(IFEQ,original));head.add(new InsnNode(pay?ICONST_1:ACONST_NULL));head.add(new InsnNode(pay?IRETURN:ARETURN));head.add(original);
            if(c.version>=V1_6)head.add(new FrameNode(F_SAME,0,null,0,null));
            m.instructions.insert(head);
        }
        ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);return w.toByteArray();
    }
    // 1.6.4 的移动包会额外检查终点方块碰撞，即使玩家已经开启 noClip。
    private byte[] flyingCollisions(byte[] bytes) {
        ClassNode c = new ClassNode();
        new ClassReader(bytes).accept(c, 0);
        for (Object entry : c.methods) {
            MethodNode m = (MethodNode) entry;
            boolean movement = ("a".equals(m.name) && "(Leu;)V".equals(m.desc))
                || ("func_72498_a".equals(m.name) && "(Lnet/minecraft/network/packet/Packet10Flying;)V".equals(m.desc));
            if (!movement) continue;
            for (AbstractInsnNode insn : m.instructions.toArray()) {
                if (!(insn instanceof MethodInsnNode)) continue;
                MethodInsnNode call = (MethodInsnNode) insn;
                boolean query = ("js".equals(call.owner) && "a".equals(call.name) && "(Lnn;Lasx;)Ljava/util/List;".equals(call.desc))
                    || ("net/minecraft/world/WorldServer".equals(call.owner) && "func_72945_a".equals(call.name)
                    && "(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/AxisAlignedBB;)Ljava/util/List;".equals(call.desc));
                if (query) m.instructions.set(call, new MethodInsnNode(INVOKESTATIC, "ltd/mc233/storage164/LocalFlight",
                    "movementCollisions", "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/List;"));
            }
        }
        ClassWriter writer = new ClassWriter(0);
        c.accept(writer);
        return writer.toByteArray();
    }
    private byte[] npcDrops(byte[] bytes){
        ClassNode c=new ClassNode();new ClassReader(bytes).accept(c,0);
        boolean inventory=NPC_INV.equals(c.name);
        if(inventory)c.interfaces.add(DROPS+"$Inventory");
        for(Object method:c.methods){
            MethodNode m=(MethodNode)method;
            if(!inventory&&"dropPlayerItemWithRandomChoice".equals(m.name)){
                for(AbstractInsnNode i=m.instructions.getFirst();i!=null;i=i.getNext()){
                    if(i.getOpcode()!=PUTFIELD)continue;
                    FieldInsnNode field=(FieldInsnNode)i;
                    if(!("ss".equals(field.owner)&&"b".equals(field.name))&&
                       !("net/minecraft/entity/item/EntityItem".equals(field.owner)&&"field_70293_c".equals(field.name)))continue;
                    AbstractInsnNode delay=i.getPrevious();
                    if(!(delay instanceof IntInsnNode)||((IntInsnNode)delay).operand!=40)continue;
                    // Duplicate the spawned item reference before its normal pickup delay is assigned.
                    InsnList mark=new InsnList();mark.add(new InsnNode(DUP));
                    mark.add(new MethodInsnNode(INVOKESTATIC,"ltd/mc233/storage164/InventoryOps","markNpcLoot","(Ljava/lang/Object;)V"));
                    m.instructions.insertBefore(delay,mark);break;
                }
            }
            if(inventory){
                if(!"dropStuff".equals(m.name)||!"(Z)V".equals(m.desc))continue;
            }else if(!"(Lnb;)V".equals(m.desc)&&!"(Lnet/minecraft/util/DamageSource;)V".equals(m.desc))continue;
            for(AbstractInsnNode i=m.instructions.getFirst();i!=null;i=i.getNext()){
                if(!(i instanceof MethodInsnNode))continue;
                MethodInsnNode call=(MethodInsnNode)i;
                if(inventory){
                    // Only the item roll is nextInt(100) + slotChance. Experience uses a separate random bound.
                    AbstractInsnNode bound=call.getPrevious(),chance=call.getNext();
                    if(!"java/util/Random".equals(call.owner)||!"nextInt".equals(call.name)||!"(I)I".equals(call.desc)
                        ||!(bound instanceof IntInsnNode)||((IntInsnNode)bound).operand!=100
                        ||chance==null||chance.getOpcode()!=ILOAD||chance.getNext()==null||chance.getNext().getOpcode()!=IADD)continue;
                    InsnList bonus=new InsnList();bonus.add(new VarInsnNode(ALOAD,0));
                    bonus.add(new MethodInsnNode(INVOKESTATIC,DROPS,"chance","(I"+INV_TYPE+")I"));
                    m.instructions.insert(chance,bonus);
                }else if(NPC_INV.equals(call.owner)&&"dropStuff".equals(call.name)&&"(Z)V".equals(call.desc)){
                    m.instructions.insertBefore(call,new VarInsnNode(ALOAD,1));
                    m.instructions.set(call,new MethodInsnNode(INVOKESTATIC,DROPS,"drop","("+INV_TYPE+"ZLjava/lang/Object;)V"));
                    break;
                }
            }
        }
        ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);return w.toByteArray();
    }
    private byte[] eternal(byte[] bytes){
        ClassNode c=new ClassNode();new ClassReader(bytes).accept(c,0);
        for(Object entry:c.methods){
            MethodNode m=(MethodNode)entry;
            if(!"(ILjava/util/Random;)Z".equals(m.desc)||
                !("func_96631_a".equals(m.name)||"a".equals(m.name)||"attemptDamageItem".equals(m.name)))continue;
            InsnList head=new InsnList();
            head.add(new VarInsnNode(ALOAD,0));
            head.add(new MethodInsnNode(INVOKESTATIC,"ltd/mc233/storage164/Abilities","hasEternal","(Ljava/lang/Object;)Z"));
            LabelNode ordinary=new LabelNode();head.add(new JumpInsnNode(IFEQ,ordinary));
            head.add(new InsnNode(ICONST_0));head.add(new InsnNode(IRETURN));head.add(ordinary);
            if(c.version>=V1_6)head.add(new FrameNode(F_SAME,0,null,0,null));
            m.instructions.insert(head);
            ClassWriter w=new ClassWriter(ClassWriter.COMPUTE_MAXS);c.accept(w);return w.toByteArray();
        }
        return bytes;
    }
}
