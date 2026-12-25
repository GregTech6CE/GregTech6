package gregtech.content.worldgen;

import gregtech.bridge.platform.Mc;
import gregtech.content.registry.GTBlocks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;

/** Platform block/key resolution over the shared original surface flora table. */
public final class GTSurfaceFlora extends SurfaceFloraRules {
    private GTSurfaceFlora() {}

    public static int twigMultiplier(ResourceLocation biome) {
        return SurfaceFloraRules.twigMultiplier(biome == null ? null : biome.toString());
    }

    public static boolean glowtusBiome(ResourceLocation biome) {
        return SurfaceFloraRules.glowtusBiome(biome == null ? null : biome.toString());
    }

    public static Block logBlock(Log log) {
        return Mc.block(ResourceLocation.fromNamespaceAndPath("gt6ce", log.blockId()));
    }

    public static Block twigs() {
        return GTBlocks.TWIGS.get();
    }

    public static Block glowtus(String colour) {
        return Mc.block(ResourceLocation.fromNamespaceAndPath("gt6ce", "glowtus_" + colour));
    }
}
