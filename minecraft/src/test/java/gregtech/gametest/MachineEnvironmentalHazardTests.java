package gregtech.gametest;

import gregtech.GregTechConfig;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.cover.CoverItems;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.platform.Mc;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import net.minecraft.world.level.storage.ServerLevelData;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** Disabled environmental hazard safety, 5-side rain exposure, and opaque cover protection. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MachineEnvironmentalHazardTests {
    private static final String BATCH_DISABLED = "machine_environment_disabled";
    private static final String BATCH_EXPOSED = "machine_environment_exposed";
    private static final String BATCH_TOP_ONLY = "machine_environment_top_only";
    private static final String BATCH_PROTECTED = "machine_environment_protected";

    private MachineEnvironmentalHazardTests() {}

    @GameTest(template = "test_empty", batch = BATCH_DISABLED, timeoutTicks = 720)
    public static void disabledRulesDoNotDamageOrBlockEnergyInRain(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(false);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        var placed = placeMachineInRain(helper, new BlockPos(2, 1, 2));
        var machine = placed.machine();
        var pos = placed.pos();
        var recipe = startRecipe(helper, machine);
        var map = machine.recipeMap();
        long[] phaseAccepted = new long[1];
        boolean[] rainAtPhase = new boolean[1];
        helper.onEachTick(() -> {
            long now = level.getGameTime();
            if (level.getBlockEntity(pos) == machine) {
                long accepted = inject(machine);
                if (now % 600 == 5) {
                    phaseAccepted[0] = accepted;
                    rainAtPhase[0] = level.isRainingAt(pos.above());
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isRunning(), "machine has not started running"))
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getGameTime() % 600 == 5 && level.isRaining(), "waiting for a raining check phase"))
                .thenIdle(2)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockEntity(pos) == machine,
                                "disabled environmental rules must not destroy a running machine in rain");
                        helper.assertTrue(
                                phaseAccepted[0] > 0,
                                "disabled environmental rules must not reject energy on the check phase");
                        helper.assertTrue(rainAtPhase[0], "rain did not reach the exposed machine on the check phase");
                        helper.assertTrue(
                                machine.isRunning()
                                        && machine.recipeDetails() != null
                                        && machine.getProgressFraction() > 0.0D,
                                "the running machine did not keep processing through rain with rules disabled");
                    } finally {
                        placed.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_EXPOSED, timeoutTicks = 720)
    public static void exposedRunningMachineBreaksInRainWithOverride(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        var placed = placeMachineInRain(helper, new BlockPos(2, 1, 2));
        var machine = placed.machine();
        var pos = placed.pos();
        var recipe = startRecipe(helper, machine);
        var map = machine.recipeMap();
        var machineBlock = machineBlock();
        helper.onEachTick(() -> {
            if (level.getBlockEntity(pos) == machine) inject(machine);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isRunning(), "machine has not started running"))
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getGameTime() % 600 == 5 && level.isRaining(), "waiting for a raining check phase"))
                .thenIdle(2)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockState(pos).getBlock() != machineBlock
                                        && level.getBlockEntity(pos) != machine,
                                "the exposed running machine was not damaged by the rainy check phase");
                    } finally {
                        placed.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_TOP_ONLY, timeoutTicks = 720)
    public static void topOnlyPlatedMachineStillBreaksOnExposedSidesInRain(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        var placed = placeMachineInRain(helper, new BlockPos(2, 1, 2));
        var machine = placed.machine();
        var pos = placed.pos();
        var plate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Steel"), 1);
        helper.assertTrue(!plate.isEmpty(), "the steel plate cover fixture is missing");
        helper.assertTrue(
                machine.attachCover(Direction.UP, plate.copy()), "steel plate cover did not attach to the top");
        var recipe = startRecipe(helper, machine);
        var map = machine.recipeMap();
        var machineBlock = machineBlock();
        helper.onEachTick(() -> {
            if (level.getBlockEntity(pos) == machine) inject(machine);
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(machine.isRunning(), "machine has not started running"))
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getGameTime() % 600 == 5 && level.isRaining(), "waiting for a raining check phase"))
                .thenIdle(2)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockState(pos).getBlock() != machineBlock
                                        && level.getBlockEntity(pos) != machine,
                                "a machine shielded only on top must still break from rain on exposed horizontal faces");
                    } finally {
                        placed.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH_PROTECTED, timeoutTicks = 720)
    public static void fullyShieldedAndDrainedMachinesSurviveRainWithOverride(GameTestHelper helper) {
        var level = helper.getLevel();
        var weather = startRain(level);
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(new ZeroRandomSource());
        var placedPlated = placeMachineInRain(helper, new BlockPos(1, 1, 1));
        var plated = placedPlated.machine();
        var platedPos = placedPlated.pos();
        var placedDrain = placeMachineInRain(helper, new BlockPos(4, 1, 3));
        var drain = placedDrain.machine();
        var drainPos = placedDrain.pos();
        var plate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Steel"), 1);
        helper.assertTrue(!plate.isEmpty(), "the steel plate cover fixture is missing");
        helper.assertTrue(
                CoverItems.isOpaque(new ItemStack(itemById("crafting_table_cover"))),
                "crafting_table_cover must count as opaque");
        helper.assertTrue(
                CoverItems.isOpaque(new ItemStack(itemById("warning_cover"))), "warning_cover must count as opaque");
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            helper.assertTrue(plated.attachCover(side, plate.copy()), "steel plate cover did not attach to " + side);
        }
        helper.assertTrue(
                drain.attachCover(Direction.UP, new ItemStack(itemById("drain"))),
                "drain cover did not attach to the top");
        for (Direction side : Direction.Plane.HORIZONTAL) {
            level.setBlockAndUpdate(drainPos.relative(side), Blocks.STONE.defaultBlockState());
        }
        var recipe = startRecipe(helper, plated, drain);
        var map = plated.recipeMap();
        long[] phaseAccepted = new long[2];
        boolean[] rainAtPhase = new boolean[2];
        helper.onEachTick(() -> {
            long now = level.getGameTime();
            if (level.getBlockEntity(platedPos) == plated) {
                long accepted = inject(plated);
                if (now % 600 == 5) {
                    phaseAccepted[0] = accepted;
                    rainAtPhase[0] = level.isRainingAt(platedPos.above());
                }
            }
            if (level.getBlockEntity(drainPos) == drain) {
                long accepted = inject(drain);
                if (now % 600 == 5) {
                    phaseAccepted[1] = accepted;
                    rainAtPhase[1] = level.isRainingAt(drainPos.above());
                }
            }
        });
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(
                        plated.isRunning() && drain.isRunning(), "shielded machines have not started running"))
                .thenWaitUntil(() -> helper.assertTrue(
                        level.getGameTime() % 600 == 5 && level.isRaining(), "waiting for a raining check phase"))
                .thenIdle(2)
                .thenExecute(() -> {
                    map.removeAll(List.of(recipe));
                    restoreWeather(level, weather);
                    restoreEnvironmentOverrides();
                    try {
                        helper.assertTrue(
                                level.getBlockEntity(platedPos) == plated && level.getBlockEntity(drainPos) == drain,
                                "a shielded machine was destroyed during the rainy check phase");
                        helper.assertTrue(
                                phaseAccepted[0] > 0 && phaseAccepted[1] > 0,
                                "a shielded machine rejected its energy packet on the check phase");
                        helper.assertTrue(
                                rainAtPhase[0] && rainAtPhase[1],
                                "rain did not reach the shielded machines on the check phase");
                        for (var machine : List.of(plated, drain)) {
                            helper.assertTrue(
                                    machine.isRunning()
                                            && machine.recipeDetails() != null
                                            && machine.getProgressFraction() > 0.0D,
                                    "a shielded machine did not keep running with continuous energy");
                        }
                    } finally {
                        for (Direction side : Direction.Plane.HORIZONTAL) {
                            level.removeBlock(drainPos.relative(side), false);
                        }
                        placedPlated.cleanup(level);
                        placedDrain.cleanup(level);
                    }
                })
                .thenSucceed();
    }

    private static long inject(BasicMachineBlockEntity machine) {
        return EnergyTransfer.insertEnergyInto(
                GregTechTags.Energy.EU, null, machine.spec().energyInMax(), 1, machine);
    }

    @AfterBatch(batch = BATCH_DISABLED)
    public static void restoreDisabledOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_EXPOSED)
    public static void restoreExposedEnvironmentOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_TOP_ONLY)
    public static void restoreTopOnlyEnvironmentOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    @AfterBatch(batch = BATCH_PROTECTED)
    public static void restoreProtectedEnvironmentOverrides(ServerLevel level) {
        restoreEnvironmentOverrides();
    }

    private static void restoreEnvironmentOverrides() {
        GregTechConfig.overrideEnvironmentRulesForTesting(null);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(null);
    }

    private record PlacedMachine(BasicMachineBlockEntity machine, BlockPos pos, @Nullable ChunkPos forcedChunk) {
        void cleanup(ServerLevel level) {
            level.removeBlock(pos, false);
            if (forcedChunk != null) level.setChunkForced(forcedChunk.x, forcedChunk.z, false);
        }
    }

    /**
     * Place above terrain in a chunk whose biome actually receives rain at sky height; dry or snowy test-grid
     * coordinates fall back to the nearest rainy chunk temporarily force-loaded for the test.
     */
    private static PlacedMachine placeMachineInRain(GameTestHelper helper, BlockPos relative) {
        var level = helper.getLevel();
        var anchor = helper.absolutePos(relative);
        int y = skyY(level);
        var pos = findRainyPos(level, anchor, y);
        var anchorChunk = new ChunkPos(anchor);
        var targetChunk = new ChunkPos(pos);
        ChunkPos forced = null;
        if (!targetChunk.equals(anchorChunk) && !level.getForcedChunks().contains(targetChunk.toLong())) {
            level.setChunkForced(targetChunk.x, targetChunk.z, true);
            forced = targetChunk;
        }
        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, machineBlock().defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        if (machine == null || machine.spec() == null) {
            if (forced != null) level.setChunkForced(forced.x, forced.z, false);
            throw new AssertionError("electric mixer fixture is missing");
        }
        return new PlacedMachine(machine, pos, forced);
    }

    private static BlockPos findRainyPos(ServerLevel level, BlockPos anchor, int y) {
        var direct = new BlockPos(anchor.getX(), y, anchor.getZ());
        if (receivesRainOnAllExposedSides(level, direct)) return direct;
        for (int radius = 16; radius <= 512; radius += 16) {
            for (int dx = -radius; dx <= radius; dx += 16) {
                for (int dz = -radius; dz <= radius; dz += 16) {
                    if (Math.abs(dx) != radius && Math.abs(dz) != radius) continue;
                    var candidate = new BlockPos(anchor.getX() + dx, y, anchor.getZ() + dz);
                    if (receivesRainOnAllExposedSides(level, candidate)) return candidate;
                }
            }
        }
        throw new AssertionError("no rainy biome found within 512 blocks of " + anchor);
    }

    private static boolean receivesRainOnAllExposedSides(ServerLevel level, BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            var adjacent = pos.relative(side);
            if (level.getBiome(adjacent).value().getPrecipitationAt(adjacent) != Biome.Precipitation.RAIN) {
                return false;
            }
        }
        return true;
    }

    /** The test structures sit in a cleared pocket below ground; place fixtures above the terrain so rain can reach them. */
    private static int skyY(ServerLevel level) {
        return level.getMaxBuildHeight() - 8;
    }

    private static Recipe startRecipe(GameTestHelper helper, BasicMachineBlockEntity... machines) {
        var recipe = new Recipe(
                        new ItemStack[] {new ItemStack(Items.IRON_INGOT), new ItemStack(Items.COPPER_INGOT)},
                        new ItemStack[] {new ItemStack(Items.GOLD_INGOT)},
                        null,
                        null,
                        null,
                        100_000,
                        Math.max(1, machines[0].spec().energyIn()),
                        0)
                .withPriority(1000);
        helper.assertTrue(machines[0].recipeMap().addRecipe(recipe) == recipe, "the fixture recipe was rejected");
        for (var machine : machines) {
            machine.autoIOInventory().items().setStackInSlot(0, new ItemStack(Items.IRON_INGOT));
            machine.autoIOInventory().items().setStackInSlot(1, new ItemStack(Items.COPPER_INGOT));
        }
        return recipe;
    }

    private static Block machineBlock() {
        return BuiltInRegistries.BLOCK.get(Mc.gregtechId("electricmixer_galvanized_steel"));
    }

    private static Item itemById(String path) {
        return BuiltInRegistries.ITEM.get(Mc.gregtechId(path));
    }

    private static final class ZeroRandomSource implements RandomSource {
        @Override
        public RandomSource fork() {
            return this;
        }

        @Override
        public PositionalRandomFactory forkPositional() {
            throw new UnsupportedOperationException("zero test random source is not positional");
        }

        @Override
        public void setSeed(long seed) {}

        @Override
        public int nextInt() {
            return 0;
        }

        @Override
        public int nextInt(int bound) {
            if (bound <= 0) throw new IllegalArgumentException("bound must be positive");
            return 0;
        }

        @Override
        public long nextLong() {
            return 0L;
        }

        @Override
        public boolean nextBoolean() {
            return false;
        }

        @Override
        public float nextFloat() {
            return 0.0F;
        }

        @Override
        public double nextDouble() {
            return 0.0D;
        }

        @Override
        public double nextGaussian() {
            return 0.0D;
        }
    }

    private record WeatherSnapshot(boolean raining, boolean thundering, int clearTime, int rainTime, int thunderTime) {}

    private static WeatherSnapshot startRain(ServerLevel level) {
        var data = (ServerLevelData) level.getLevelData();
        var snapshot = new WeatherSnapshot(
                data.isRaining(),
                data.isThundering(),
                data.getClearWeatherTime(),
                data.getRainTime(),
                data.getThunderTime());
        level.setWeatherParameters(0, 1_000_000, true, false);
        level.rainLevel = 1.0F;
        level.oRainLevel = 1.0F;
        return snapshot;
    }

    private static void restoreWeather(ServerLevel level, WeatherSnapshot snapshot) {
        var data = (ServerLevelData) level.getLevelData();
        data.setClearWeatherTime(snapshot.clearTime());
        data.setRainTime(snapshot.rainTime());
        data.setThunderTime(snapshot.thunderTime());
        data.setRaining(snapshot.raining());
        data.setThundering(snapshot.thundering());
        level.rainLevel = snapshot.raining() ? 1.0F : 0.0F;
        level.oRainLevel = level.rainLevel;
        level.thunderLevel = snapshot.thundering() ? 1.0F : 0.0F;
        level.oThunderLevel = level.thunderLevel;
    }
}
