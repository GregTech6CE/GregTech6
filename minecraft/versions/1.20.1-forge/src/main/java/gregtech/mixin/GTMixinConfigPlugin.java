package gregtech.mixin;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select optional mixins before applying them, without loading optional mod or game classes. */
public final class GTMixinConfigPlugin implements IMixinConfigPlugin {
    private static final String STATE_TRANSITIONS_MIXIN = "gregtech.mixin.GTStateTransitionsMixin";
    private static final String SUFFIX_ARRAY_MIXIN = "gregtech.mixin.SuffixArrayMixin";
    private static final String EMI_FOCUS_MIXIN = "gregtech.mixin.EmiFocusHookMixin";
    private static final String JADE_HARVEST_TOOL_MIXIN = "gregtech.mixin.JadeOreHarvestToolMixin";
    private static final String POLYMORPH_TOOL_RESULT_MIXIN = "gregtech.mixin.PolymorphToolResultMixin";
    private static final Set<String> NETWORK_LIMIT_MIXINS = Set.of(
            "gregtech.mixin.LoginQueryPayloadMixin",
            "gregtech.mixin.PacketFrameEncoderMixin",
            "gregtech.mixin.PacketFrameDecoderMixin");

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        var mods = LoadingModList.get();
        return shouldApply(mixinClassName, mods != null, id -> mods != null && mods.getModFileById(id) != null);
    }

    static boolean shouldApply(String mixinClassName, boolean hasModList, Predicate<String> hasMod) {
        if (STATE_TRANSITIONS_MIXIN.equals(mixinClassName)) {
            // FerriteCore replaces both initialization and state lookup. Cancelling its initializer
            // leaves its lookup uninitialized; adjusting injection priority cannot make them coexist.
            return hasModList && !hasMod.test("ferritecore");
        }
        if (SUFFIX_ARRAY_MIXIN.equals(mixinClassName)) {
            // Yield to search-tree replacement/Pinyin mods so their SuffixArray hooks remain intact.
            return !hasModList || (!hasMod.test("jecharacters") && !hasMod.test("modernfix"));
        }
        if (EMI_FOCUS_MIXIN.equals(mixinClassName)) {
            return hasModList && hasMod.test("emi");
        }
        if (JADE_HARVEST_TOOL_MIXIN.equals(mixinClassName)) {
            return hasModList && hasMod.test("jade");
        }
        if (POLYMORPH_TOOL_RESULT_MIXIN.equals(mixinClassName)) {
            return hasModList && hasMod.test("polymorph");
        }
        if (NETWORK_LIMIT_MIXINS.contains(mixinClassName)) {
            // Defer to dedicated packet-limit mods so they own Varint21 / login payload ceilings.
            return !hasModList || (!hasMod.test("packetfixer") && !hasMod.test("xlpackets"));
        }
        return true;
    }

    @Override
    public void onLoad(String mixinPackage) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (EMI_FOCUS_MIXIN.equals(mixinClassName)) {
            gregtech.compat.emi.EmiFocusHook.markHookInstalled();
        }
    }
}
