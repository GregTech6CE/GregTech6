package gregtech.content.worldgen;

import gregtech.content.registry.DeferredRegistry;
import gregtech.engine.mod.GregTechIdentity;
import java.util.function.Supplier;
import net.minecraft.commands.synchronization.ArgumentTypeInfo;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.commands.synchronization.SingletonArgumentInfo;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Feature-type registry for GT6 worldgen.
 *
 * <p>WIRING: call {@code GTFeatures.register(modEventBus)} from the {@code GregTech} mod
 * constructor (alongside the other DeferredRegister registrations). The configured/placed
 * features and the overworld biome modifier are data-defined under
 * {@code data/gt6ce/worldgen/} and {@code data/gt6ce/forge/biome_modifier/}.
 *
 * <p>This is also where {@link GTStructures} is registered: the dungeon's structure type, its placement
 * type and its cell pieces, which build every dungeon chunk ({@code /locate structure gt6ce:gt_dungeon}
 * reads the same entries, see {@link GTDungeonStructure}).</p>
 */

/** Original ore-vein/small-ore/stone-layer features; other feature modules await source migration. */
public final class GTFeatures {
    public static final DeferredRegistry<Feature<?>> FEATURES =
            DeferredRegistry.create(Registries.FEATURE, GregTechIdentity.REGISTRY_NAMESPACE);

    /** Large layered ore veins (GT6 {@code WorldgenOresLarge}). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> ORE_VEIN =
            FEATURES.register("gt_ore_vein", GTOreVeinFeature::new);

    /** Scattered single small-ore blocks (GT6 {@code WorldgenOresSmall}). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> SMALL_ORES =
            FEATURES.register("gt_small_ores", GTSmallOreFeature::new);

    /** Pure (ore-free) local GT rock pockets scattered independently across the Overworld. */
    public static final Supplier<Feature<NoneFeatureConfiguration>> ROCK_POCKETS =
            FEATURES.register("gt_rock_pockets", GTRockPocketFeature::new);

    /** Colored clay seams on the surface near water (GT6's small clay seeds; pits are {@link #PITS}). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> SURFACE_DEPOSITS =
            FEATURES.register("gt_surface_deposits", GTSurfaceDepositFeature::new);

    /** Nether red clay bands + glowstone-style crystal ore clusters (GT6 nether worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> NETHER_DEPOSITS =
            FEATURES.register("gt_nether_deposits", GTNetherDepositFeature::new);

    /** Bedrock-level ore deposits with surface indicator flowers (GT6 WorldgenOresBedrock). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> BEDROCK_ORES =
            FEATURES.register("gt_bedrock_ores", GTBedrockOreFeature::new);

    /** GT6's own trees (rubber/maple/willow/blue mahoe/hazel/cinnamon/coconut/blue spruce). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> TREES =
            FEATURES.register("gt_trees", GTTreesFeature::new);

    /** GT6's forest floor: fallen logs, twigs and glowtus (WorldgenLog*, WorldgenSticks, WorldgenGlowtus). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> SURFACE_FLORA =
            FEATURES.register("gt_surface_flora", GTSurfaceFloraFeature::new);

    /** GT6's berry bushes (WorldgenBushes, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> BUSHES =
            FEATURES.register("gt_bushes", GTBushesFeature::new);

    /** GT6's surface rock litter (WorldgenRocks, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> ROCKS =
            FEATURES.register("gt_rocks", GTRocksFeature::new);

    /** GT6's river black sands (WorldgenBlackSand, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> BLACK_SAND =
            FEATURES.register("gt_black_sand", GTBlackSandFeature::new);

    /** GT6's swamp turf bogs (WorldgenTurf, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> TURF =
            FEATURES.register("gt_turf", GTTurfFeature::new);

    /** GT6's large sand and clay pits (WorldgenPit, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> PITS =
            FEATURES.register("gt_pits", GTPitFeature::new);

    /** GT6's coltan field (WorldgenColtan, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> COLTAN =
            FEATURES.register("gt_coltan", GTColtanFeature::new);

    /** GT6's fluid springs at bedrock (WorldgenFluidSpring, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> FLUID_SPRINGS =
            FEATURES.register("gt_fluid_springs", GTFluidSpringsFeature::new);

    /** GT6's loose items lying around in the Nether (WorldgenRacks, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> NETHER_SCATTER =
            FEATURES.register("gt_nether_scatter", GTNetherScatterFeature::new);

    /** GT6's wild bumblebee hives (WorldgenHives, Loader_Worldgen). */
    public static final Supplier<Feature<NoneFeatureConfiguration>> BUMBLE_HIVES =
            FEATURES.register("gt_bumble_hives", GTBumbleHivesFeature::new);

    public static final Supplier<Feature<NoneFeatureConfiguration>> ORIGIN =
            FEATURES.register("gt_origin", GTOriginFeature::new);

    private static final DeferredRegistry<ArgumentTypeInfo<?, ?>> COMMAND_ARGUMENT_TYPES =
            DeferredRegistry.create(Registries.COMMAND_ARGUMENT_TYPE, GregTechIdentity.REGISTRY_NAMESPACE);

    static {
        COMMAND_ARGUMENT_TYPES.register(
                "vein_id",
                () -> ArgumentTypeInfos.registerByClass(
                        VeinIdArgument.class, SingletonArgumentInfo.contextFree(VeinIdArgument::veinId)));
    }

    private GTFeatures() {}

    public static void register(DeferredRegistry.Binder binder) {
        binder.register(FEATURES);
        // The dungeon is a vanilla structure: its type, placement and cell pieces register here.
        GTStructures.register(binder);
        binder.register(COMMAND_ARGUMENT_TYPES);
    }
}
