package gregtech.content.block;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialSentinels;
import gregtech.content.worldgen.SurfaceTwigRules;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.jetbrains.annotations.Nullable;

/** Pure wood-material lookup shared by {@link TwigBlock} and client twig rendering without initializing {@code Block}. */
public final class TwigMaterials {
    private TwigMaterials() {}

    /** Deterministic wood material name for a natural twig at {@code pos}, or {@code null} for vanilla oak. */
    @Nullable
    public static String materialName(Level level, BlockPos pos) {
        return materialName(level.dimension().location(), level.getBiome(pos), pos);
    }

    /** Deterministic wood material name from explicit dimension ID and biome holder, or {@code null} for vanilla oak. */
    @Nullable
    public static String materialName(ResourceLocation dimension, Holder<Biome> biomeHolder, BlockPos pos) {
        String biome =
                biomeHolder.unwrapKey().map(key -> key.location().toString()).orElse("");
        // A position has one stable content, shared by pickup, breaking, rendering and client inspection.
        var random = RandomSource.create(pos.asLong() ^ dimension.hashCode());
        return SurfaceTwigRules.material(dimension.toString(), biome, random::nextInt);
    }

    /** Safe off-thread lookup for chunk meshing: skips unloaded chunks and concurrent level-teardown races. */
    @Nullable
    public static String tryMaterialName(@Nullable Level level, BlockPos pos) {
        if (level == null) return null;
        return tryMaterialName(level, () -> level.dimension().location(), pos);
    }

    @Nullable
    static String tryMaterialName(@Nullable LevelReader level, Supplier<ResourceLocation> dimension, BlockPos pos) {
        if (level == null) return null;
        if (!level.hasChunk(SectionPos.blockToSectionCoord(pos.getX()), SectionPos.blockToSectionCoord(pos.getZ()))) {
            return null;
        }
        try {
            return materialName(dimension.get(), level.getBiome(pos), pos);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    /** Resolves a {@link SurfaceTwigRules} name (including legacy {@code Wood*} spellings) to a registered material. */
    public static GTMaterial resolveMaterial(@Nullable String name) {
        if (name == null) return MaterialSentinels.INVALID;
        var material = GTMaterialRegistry.get(name);
        // Old source WOODS field spelling vs canonical species name in the port.
        if (!material.isValid() && name.startsWith("Wood")) material = GTMaterialRegistry.get(name.substring(4));
        return material.resolve();
    }
}
