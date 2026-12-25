package gregtech.compat.jade;

import static gregtech.compat.jade.JadeCompatIds.CORE_OBJECT_NAME;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreDisplayNames;
import gregtech.content.block.OreHostStone;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * Replaces Jade's default ore title with the host-aware ore name from {@link OreBlock#STONE}.
 * Runs before {@link PyriteOreJadeProvider} and yields when pyrite disguise applies.
 */
public enum OreNameJadeProvider implements IBlockComponentProvider {
    INSTANCE;

    static final ResourceLocation TITLE_KEY = CORE_OBJECT_NAME;

    @Nullable
    public static Component displayName(@Nullable BlockState state) {
        return displayName(state, true);
    }

    @Nullable
    public static Component displayName(@Nullable BlockState state, boolean pyriteDisguiseEnabled) {
        if (state == null || !(state.getBlock() instanceof OreBlock ore)) return null;
        boolean pyriteDisguiseApplies = PyriteOreJadeProvider.displayName(state) != null;
        if (pyriteDisguiseApplies) {
            return pyriteDisguiseEnabled
                    ? null
                    : OreDisplayNames.undisguisedOreName(ore.material(), ore.isSmall(), OreBlock.stoneOf(state));
        }
        return OreDisplayNames.blockName(ore, state);
    }

    @Nullable
    static Component titleFor(
            GTMaterial material, boolean small, OreHostStone host, boolean gtOwned, boolean pyriteDisguiseEnabled) {
        boolean pyriteDisguiseApplies = PyriteOreJadeProvider.disguiseName(material, small, host, gtOwned) != null;
        return titleFor(
                pyriteDisguiseApplies,
                pyriteDisguiseEnabled,
                () -> pyriteDisguiseApplies
                        ? OreDisplayNames.undisguisedOreName(material, small, host)
                        : OreDisplayNames.oreName(material, small, host));
    }

    @Nullable
    static Component titleFor(
            boolean pyriteDisguiseApplies, boolean pyriteDisguiseEnabled, Supplier<Component> oreName) {
        if (pyriteDisguiseEnabled && pyriteDisguiseApplies) return null;
        return oreName.get();
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        boolean pyriteDisguise = config.get(PyriteOreJadeProvider.INSTANCE.getUid());
        appendTitle(tooltip, displayName(accessor.getBlockState(), pyriteDisguise));
    }

    static void appendTitle(ITooltip tooltip, @Nullable Component name) {
        if (name == null) return;
        tooltip.remove(CORE_OBJECT_NAME);
        tooltip.add(0, name.copy().withStyle(ChatFormatting.WHITE), CORE_OBJECT_NAME);
    }

    @Override
    public int getDefaultPriority() {
        return 900;
    }

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "ore_name");
    }
}
