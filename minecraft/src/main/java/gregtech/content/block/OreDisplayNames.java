package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.MaterialNameResolver;
import gregtech.engine.material.MaterialPresentation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * Shared wire-safe ore display-name resolution for {@link OreBlock}, {@link MaterialBlockItem},
 * and Jade.
 *
 * <p>Compiles {@link MaterialNameResolver#hostedOreExpression} directly to pure vanilla
 * {@code Component.translatableWithFallback} trees — zero {@code Language.getInstance()} probing
 * and zero {@code ClientLanguage} mixin interception.
 */
public final class OreDisplayNames {
    private OreDisplayNames() {}

    public static MutableComponent blockName(OreBlock ore, @Nullable BlockState state) {
        return oreName(ore.material(), ore.isSmall(), OreBlock.stoneOf(state));
    }

    public static MutableComponent itemName(OreBlock ore, ItemStack stack) {
        return oreName(ore.material(), ore.isSmall(), OreBlock.stoneOfStack(stack));
    }

    /**
     * Wraps a base ore name with the host rock/sediment prefix unless the host is plain stone.
     * Supports per-host templates ({@code block.gt6ce.ore_hosted.<hostId>}) with wire-safe
     * fallback to {@code block.gt6ce.ore_hosted}.
     */
    public static MutableComponent withHost(@Nullable OreHostStone host, Component baseName) {
        if (host == null || host == OreHostStone.STONE) return baseName.copy();
        Component hostName = Component.translatable(host.hostTranslationKey());
        return Component.translatableWithFallback(
                "block.gt6ce.ore_hosted." + host.id(),
                "%3$s",
                hostName,
                baseName,
                Component.translatable("block.gt6ce.ore_hosted", hostName, baseName));
    }

    public static MutableComponent oreName(GTMaterial material, boolean small, @Nullable OreHostStone host) {
        OreHostStone stone = host == null ? OreHostStone.STONE : host;
        if (stone == OreHostStone.STONE) {
            return MaterialPresentation.toComponent(
                    MaterialNameResolver.hostedOreExpression(material, small, null, null, null));
        }
        return MaterialPresentation.toComponent(MaterialNameResolver.hostedOreExpression(
                material, small, stone.id(), stone.hostTranslationKey(), null));
    }

    /**
     * Wire-safe undisguised ore name bypassing {@code oredict.ore*} overrides (used when Jade's
     * pyrite disguise toggle is explicitly disabled).
     */
    public static MutableComponent undisguisedOreName(GTMaterial material, boolean small, @Nullable OreHostStone host) {
        String baseKey = small ? "block.gt6ce.ore_small" : "block.gt6ce.ore";
        Component base = Component.translatable(baseKey, MaterialPresentation.name(material));
        return withHost(host, base);
    }
}
