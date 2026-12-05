// SPDX-License-Identifier: MPL-2.0
package ltd.mc233.storage164.asm;
import java.util.Map;
import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
@IFMLLoadingPlugin.MCVersion("1.6.4")
@IFMLLoadingPlugin.TransformerExclusions({"ltd.mc233.storage164.asm."})
public final class TradePlugin implements IFMLLoadingPlugin {
    public String[] getLibraryRequestClass(){return null;}
    public String[] getASMTransformerClass(){return new String[]{"ltd.mc233.storage164.asm.TradeTransformer"};}
    public String getModContainerClass(){return null;}
    public String getSetupClass(){return null;}
    public String getAccessTransformerClass(){return null;}
    public void injectData(Map<String,Object> data){}
}
