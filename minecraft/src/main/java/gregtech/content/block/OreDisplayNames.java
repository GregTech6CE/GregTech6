package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.MaterialPresentation;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Shared ore display-name resolution for {@link MaterialBlockItem} and Jade.
 *
 * <p>Plain {@link OreHostStone#STONE} shows no host prefix. Non-{@code STONE} normal ores prefer
 * existing {@code oredict.ore<Host><Material>} / {@code OriginalMaterialNameRules} names (keeping
 * original GT6 English rock-family prefixes such as {@code Granite}/{@code Schist}/{@code Prismarine},
 * while distinguishing {@code Red Sand} because both sand hosts are visible in the catalog) and fall
 * back to {@code block.gt6ce.ore_hosted}; non-{@code STONE} small ores compose via
 * {@code block.gt6ce.ore_hosted}.</p>
 */
public final class OreDisplayNames {
    private OreDisplayNames() {}

    public static MutableComponent blockName(OreBlock ore, @Nullable BlockState state) {
        return oreName(ore.material(), ore.isSmall(), OreBlock.stoneOf(state));
    }

    public static MutableComponent itemName(OreBlock ore, ItemStack stack) {
        return oreName(ore.material(), ore.isSmall(), OreBlock.stoneOfStack(stack));
    }

    /** Wraps a base ore name with the host rock/sediment prefix unless the host is plain stone. */
    public static MutableComponent withHost(@Nullable OreHostStone host, Component baseName) {
        if (host == null || host == OreHostStone.STONE) return baseName.copy();
        return Component.translatable(
                "block.gt6ce.ore_hosted", Component.translatable(host.hostTranslationKey()), baseName);
    }

    public static MutableComponent oreName(GTMaterial material, boolean small, @Nullable OreHostStone host) {
        return resolve(material, small, host, MaterialPresentation::formName, MaterialPresentation::name);
    }

    static MutableComponent resolve(
            GTMaterial material,
            boolean small,
            @Nullable OreHostStone host,
            FormNameLookup formLookup,
            Function<GTMaterial, Component> materialName) {
        OreHostStone stone = host == null ? OreHostStone.STONE : host;
        String basePrefix = small ? "oreSmall" : "ore";
        String baseKey = small ? "block.gt6ce.ore_small" : "block.gt6ce.ore";
        Component base =
                formLookup.resolve(basePrefix, material, Component.translatable(baseKey, materialName.apply(material)));
        if (stone == OreHostStone.STONE) return base.copy();
        Component hosted = withHost(stone, base);
        if (small) return hosted.copy();
        String hostPrefix = stone.orePrefix();
        return hostPrefix == null
                ? hosted.copy()
                : formLookup.resolve(hostPrefix, material, hosted).copy();
    }

    @FunctionalInterface
    interface FormNameLookup {
        Component resolve(String prefix, GTMaterial material, Component fallback);
    }
}
