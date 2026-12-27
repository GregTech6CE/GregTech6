package gregtech.mixin;

import java.util.List;
import java.util.Set;
import net.minecraftforge.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select optional mixins before applying them, without loading optional mod or game classes. */
public final class GTOptimizationMixinPlugin implements IMixinConfigPlugin {
    private static final String EMI_FOCUS_MIXIN = "gregtech.mixin.EmiFocusHookMixin";
    private static final Set<String> NETWORK_LIMIT_MIXINS = Set.of(
            "gregtech.mixin.LoginQueryPayloadMixin",
            "gregtech.mixin.PacketFrameEncoderMixin",
            "gregtech.mixin.PacketFrameDecoderMixin");

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        var mods = LoadingModList.get();
        if (mixinClassName.equals("gregtech.mixin.GTStateTransitionsMixin")) {
            // FerriteCore replaces both initialization and state lookup. Cancelling its initializer
            // leaves its lookup uninitialized; adjusting injection priority cannot make them coexist.
            return mods != null && mods.getModFileById("ferritecore") == null;
        }
        if (EMI_FOCUS_MIXIN.equals(mixinClassName)) {
            return mods != null && mods.getModFileById("emi") != null;
        }
        if (NETWORK_LIMIT_MIXINS.contains(mixinClassName)) {
            // Defer to dedicated packet-limit mods so they own Varint21 / login payload ceilings.
            return mods == null
                    || (mods.getModFileById("packetfixer") == null && mods.getModFileById("xlpackets") == null);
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
