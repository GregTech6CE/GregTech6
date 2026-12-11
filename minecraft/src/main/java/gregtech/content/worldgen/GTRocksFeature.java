package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialStackItemHelper;
import gregtech.content.data.MaterialPrefix;
import gregtech.platform.Mc;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
//? if >=1.21.1 {
/*import net.minecraft.core.registries.BuiltInRegistries;
*///?} else {
//?}

import java.util.Set;

/**
 * Port of GT6's {@code WorldgenRocks} ({@code Loader_Worldgen}, registered as
 * {@code "overworld.rocks"} with {@code amount = 2, probability = 3}).
 *
 * <p>GT6's "rock litter" generator, halved in Overworld rate ({@code amount = 1, probability = 3}):
 * in temperate biomes every chunk marks one target column and gives it a 1-in-3 chance to place a
 * small rock on the surface (the same lying-item block the ore indicators use). Nearly half carry
 * flint and 1/24 carry magnetite.
 *
 * <p>The skeleton follows GT6's {@code WorldgenOnSurface.generate}: mark {@code amount} target
 * cells in the 16x16 grid, roll {@code 1/probability} per marked cell, then cast a ray down from
 * each column's {@code WORLD_SURFACE - 1} (supporting 1.18+ high mountains) to {@code seaLevel - 1}
 * and hand the first opaque (non-wood, non-leaf) natural ground block to {@code placeRock}.
 */
public class GTRocksFeature extends Feature<NoneFeatureConfiguration> {
    /** Halved Overworld surface rock rate ({@code amount = 1, probability = 3} -> 1/3 rock per chunk at 100%). */
    public static final int AMOUNT = 1;
    public static final int PROBABILITY = 3;
    public static final String FLINT = "minecraft:flint";

    /** What one rock carries (GT6's {@code ST.save(NBT_VALUE, …)}): an item and/or a material. */
    public record Litter(String itemId, String material, boolean rawOre) {
        public static final Litter PLAIN = new Litter(null, null, false);
    }

    public GTRocksFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        int density = gregtech.GregTechConfig.surfaceIndicators().effectiveSurfaceDensity();
        if (density <= 0) return false;
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        if (level.getLevel().dimension() != Level.OVERWORLD) return false;
        int minX = context.origin().getX() & ~15;
        int minZ = context.origin().getZ() & ~15;
        Set<ResourceLocation> biomes = GTWorldgenBiomes.chunkBiomes(level, minX, minZ);
        if (!GTWorldgenBiomes.anyOf(biomes, GTWorldgenBiomes.ROCK_BIOMES)) return false;

        // Mark target cells first and roll per marked cell afterwards.
        // At 100% density: 1 target × 1/3 chance (= 100 / 300). Higher densities add targets proportionally.
        int totalTargets = Math.max(1, (AMOUNT * density + 99) / 100);
        int passNumerator = AMOUNT * density;
        int passDenominator = totalTargets * PROBABILITY * 100;
        boolean[][] targets = new boolean[16][16];
        for (int i = 0; i < totalTargets; i++) {
            targets[random.nextInt(16)][random.nextInt(16)] = true;
        }
        int minHeight = Math.min(level.getMaxBuildHeight() - 2, level.getSeaLevel() - 1);
        int maxBuildY = level.getMaxBuildHeight() - 2;

        boolean placed = false;
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                if (!targets[i][j]) continue;
                if (random.nextInt(passDenominator) >= passNumerator) continue;
                int x = minX + i;
                int z = minZ + j;
                int surface = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
                int maxHeight = Math.min(maxBuildY, Math.max(minHeight, surface));
                placed |= castRay(level, x, z, maxHeight, minHeight, random);
            }
        }
        return placed;
    }

    /**
     * GT6's sky ray plus {@code tryPlaceStuff}: the first opaque block is the contact, and the rock
     * goes on top of it when that contact is grass, ground or sand.
     *
     * @return true when a rock was placed
     */
    public static boolean castRay(WorldGenLevel level, int x, int z, int maxHeight, int minHeight,
                                  RandomSource random) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, maxHeight, z);
        for (int y = maxHeight; y >= minHeight; y--) {
            cursor.set(x, y, z);
            BlockState state = level.getBlockState(cursor);
            // GT6 never puts rocks on farmland.
            if (state.is(Blocks.FARMLAND)) return false;
            // Ignore everything that is not a full block, except liquids (which stop nothing).
            if (!state.liquid()) {
                if (!state.isSolidRender(level, cursor) || state.is(BlockTags.LOGS)
                        || state.is(BlockTags.LEAVES)) {
                    continue;
                }
            }
            if (!rockGround(state)) return false;
            BlockPos above = cursor.above();
            // GT6's `WD.easyRep`: the block above must be replaceable — air, a snow layer or the
            // plants the vanilla REPLACEABLE tag covers, not just air.
            if (!replaceable(level.getBlockState(above))) return false;
            return placeRock(level, above, litterFor(random));
        }
        return false;
    }

    /** Natural surface ground eligible for surface scatter rocks and ore/layer indicators (MC 1.7.10–1.21+). */
    public static boolean rockGround(BlockState state) {
        if (!state.getFluidState().isEmpty() || state.is(Blocks.FARMLAND)) return false;
        return GTRockPlacement.matchesNaturalGroundTag(state::is)
                || state.is(Blocks.GRASS_BLOCK)
                || state.is(Blocks.MYCELIUM)
                || state.is(Blocks.SOUL_SAND)
                || state.is(Blocks.SOUL_SOIL)
                || state.is(Blocks.CLAY)
                || state.is(Blocks.DRIPSTONE_BLOCK)
                || state.is(Blocks.SMOOTH_BASALT)
                || state.is(Blocks.SCULK);
    }

    /**
     * GT6's {@code WD.easyRep}: air, snow layers, leaves, fire and other dry, replaceable blocks.
     */
    public static boolean replaceable(BlockState state) {
        return state.getFluidState().isEmpty()
                && (state.isAir()
                        || state.is(BlockTags.REPLACEABLE)
                        || state.is(Blocks.SNOW)
                        || state.is(BlockTags.LEAVES)
                        || state.is(BlockTags.FIRE)
                        || state.is(Blocks.MOSS_CARPET)
                        || state.is(Blocks.PINK_PETALS));
    }

    /** Selects the retained surface-litter contents. */
    public static Litter litterFor(RandomSource random) {
        var value = TerrainWorldgenRules.litter(random::nextInt);
        return new Litter(value.itemId(), value.material(), value.rawOre());
    }

    /** Places GT6's lying-item rock (the port's rock block) carrying {@code litter}. */
    public static boolean placeRock(WorldGenLevel level, BlockPos pos, Litter litter) {
        String itemId = litter.itemId();
        if (itemId == null && litter.material() != null) {
            MaterialPrefix prefix = litter.rawOre() ? MaterialPrefix.oreRaw : MaterialPrefix.rockGt;
            itemId = itemId(prefix, litter.material());
        }
        return GTRockPlacement.place(level, pos, litter.material(), itemId, litter.rawOre());
    }

    /** Item id of {@code prefix:material}, or null when the material has no such item. */
    private static String itemId(MaterialPrefix prefix, String material) {
        GTMaterial resolved = GTMaterialRegistry.get(material);
        if (resolved == null || !resolved.resolve().isValid()) return null;
        ItemStack stack = MaterialStackItemHelper.mat(prefix, resolved.resolve(), 1);
        if (stack.isEmpty()) return null;
        ResourceLocation id = Mc.itemId(stack.getItem());
        return id == null ? null : id.toString();
    }
}
