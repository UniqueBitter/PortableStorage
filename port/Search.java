// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164;
import java.io.*;
import java.util.*;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.*;
public final class Search {
    static final Map<Character,String[]> syllables=new HashMap<Character,String[]>();
    static {
        try {
            BufferedReader r=new BufferedReader(new InputStreamReader(Search.class.getResourceAsStream("/warehouse-pinyin.txt"),"UTF-8"));
            try{String line;while((line=r.readLine())!=null){int i=line.indexOf(": ");if(i==1)syllables.put(line.charAt(0),line.substring(3).replaceAll("[0-9]","").trim().split("[ ,]+"));}}finally{r.close();}
        }catch(IOException ex){throw new ExceptionInInitializerError(ex);}
    }
    static boolean matches(ItemStack s,String q){
        if(q.isEmpty())return true;
        if(matchText(s.func_82833_r(),q)||matchText(s.func_77977_a(),q)||Integer.toString(s.field_77993_c).equals(q))return true;
        if(s.func_77942_o()){
            NBTTagList lore=s.func_77978_p().func_74775_l("display").func_74761_m("Lore");
            for(int i=0;i<lore.func_74745_c();i++)if(matchText(lore.func_74743_b(i).toString(),q))return true;
        }
        return false;
    }
    static boolean matchText(String s,String q){
        s=s.toLowerCase(Locale.ROOT);q=q.toLowerCase(Locale.ROOT);
        if(s.contains(q))return true;
        boolean[] prev=new boolean[q.length()+1];prev[0]=true;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);String[] ps=syllables.get(c);boolean[] next=new boolean[prev.length];next[0]=true;
            for(int j=0;j<q.length();j++)if(prev[j]){
                if(q.charAt(j)==c)next[j+1]=true;
                if(ps!=null)for(String p:ps)if(!p.isEmpty()){
                    if(q.charAt(j)==p.charAt(0))next[j+1]=true;
                    if(q.startsWith(p,j))next[j+p.length()]=true;
                }
            }
            if(next[q.length()])return true;prev=next;
        }
        return false;
    }
}
