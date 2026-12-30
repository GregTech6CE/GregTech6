package gregtech.content.cover;

import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;

/** Native GT6 drain and air-vent behavior, using original period constants with host-supplied clocks.
 * Drain operations preserve all-or-nothing fills, gravity and source-block rules, bulk GT waters,
 * XP conversion and entity walk-over products. Vents require a ticking fluid host and select air by
 * vanilla dimension or biome tags, including explicit void/space rejection.
 * Optional OpenBlocks player XP and foreign slime integrations remain separate compatibility work.
 */
public final class CoverAttachmentBehaviors {

    /** Behaviour id of the drain cover, i.e. the registry path of {@code gt6ce:drain}. */
    public static final String DRAIN = "drain";

    /** Behaviour id of the air vent, i.e. the registry path of {@code gt6ce:air_vent}. */
    public static final String AIR_VENT = "air_vent";

    /** GT6 {@code CoverDrain}: {@code SERVER_TIME % 20 == 5}. */
    public static final int DRAIN_PERIOD = 20, DRAIN_PHASE = 5;

    /** GT6 {@code CoverDrain}: {@code SERVER_TIME % 100 == 10}. */
    public static final int RAIN_PERIOD = 100, RAIN_PHASE = 10;

    /** GT6 {@code CoverVent}: one 360 tick cycle, one slot of 60 ticks per side, first at 30. */
    public static final int VENT_CYCLE = 360, VENT_SLOT = 60, VENT_OFFSET = 30;

    /** GT6 {@code CoverVent}: {@code FL.Air.make(256000)} per operation. */
    public static final int VENT_AIR_AMOUNT = 256000;

    /** One fluid block is one bucket, GT6 {@code FL.Water.make(1000)} ({@code CoverDrain}). */
    public static final int FLUID_BLOCK_AMOUNT = 1000;

    /** One GT6 quantum: {@code BlockBaseFluid}'s 125 mB, i.e. one eighth of a port fluid block. */
    public static final int QUANTUM_AMOUNT = FLUID_BLOCK_AMOUNT / 8;

    private CoverAttachmentBehaviors() {}

    /** A drain moved from a NETWORK pipe delivers its collected liquid before collecting more. */
    public static void tickDrain(PanelCoverHost host, Direction side, GTFluidHandler sink, long ticks) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        var stack = host.getCover(side);
        var tag = CoverStackData.read(stack);
        if (CoverStackData.hasIntakeBatch(tag)) {
            var batch = CoverStackData.intakeBatch(tag, level.registryAccess());
            if (batch.remove(sink.fill(batch.getFluid(), GTFluidHandler.FluidAction.EXECUTE)) > 0) {
                CoverStackData.saveIntakeBatch(stack, batch, level.registryAccess());
                owner.setChanged();
            }
            return;
        }
        tickDrain(level, owner.getBlockPos(), side, sink, ticks);
    }

    /**
     * One drain cover operation: pull the neighbouring fluid block and/or the rain into the machine.
     *
     * <p>The host supplies the clock. Current calls do not carry GT6's received-block-update
     * flag, so this helper only runs on periodic phases and cannot implement its eager path.</p>
     *
     * @param level       the server level the machine stands in
     * @param machinePos  the machine's own position; the cover's face is {@code machinePos.relative(side)}
     * @param side        the absolute face the cover is attached to
     * @param sink        the machine as GT6's {@code FL.fillAll} sees it (only its input tanks accept)
     * @param tickCounter the owner's cover tick counter, advancing once per server tick
     * @return whether the cover moved any fluid, which is the only thing worth reporting
     */
    public static boolean tickDrain(
            Level level, BlockPos machinePos, Direction side, GTFluidHandler sink, long tickCounter) {
        if (sink == null) return false;
        boolean acted = false;
        // Both branches are evaluated independently: they run on different periods.
        if (tickCounter % DRAIN_PERIOD == DRAIN_PHASE) acted = drainFluidBlock(level, machinePos, side, sink);
        if (tickCounter % RAIN_PERIOD == RAIN_PHASE) acted |= collectRain(level, machinePos, side, sink);
        return acted;
    }

    public static void walkOverDrain(
            Level level, BlockPos pos, GTFluidHandler sink, net.minecraft.world.entity.Entity entity) {
        if (level.isClientSide || sink == null || level.getGameTime() % 20 != 5) return;
        String field = null;
        int amount = 1;
        if (entity instanceof net.minecraft.world.entity.animal.Squid) field = "InkSquid";
        else if (entity instanceof net.minecraft.world.entity.monster.MagmaCube slime) {
            field = "Blaze";
            amount = Math.max(1, slime.getSize());
        } else if (entity instanceof net.minecraft.world.entity.monster.Slime slime) {
            field = "Slime_Green";
            amount = Math.max(1, slime.getSize());
        }
        if (field != null) {
            var fluid = GTFluids.still(field);
            if (fluid != null) sink.fill(FluidAmount.of(fluid.get(), amount), GTFluidHandler.FluidAction.EXECUTE);
        }
    }

    /**
     * GT6 {@code CoverDrain}. World blocks are drained differently by family:
     *
     * <ul>
     *   <li>GT6 finite fluid blocks (the port's {@code GTWorldFluidBlock}s) are drained quantum by
     *       quantum - 125 mB each, 1-8 quanta - and a partly emptied block keeps its remaining
     *       quanta. This is also what makes flowing gas, not just a source, drainable.</li>
     *   <li>Vanilla water and lava keep vanilla's source-block rule and one 1000 mB block.</li>
     * </ul>
     */
    private static boolean drainFluidBlock(Level level, BlockPos machinePos, Direction side, GTFluidHandler sink) {
        BlockPos front = machinePos.relative(side);
        if (!level.hasChunkAt(front)) return false;
        BlockState state = level.getBlockState(front);
        // A waterlogged chest/slab is not a fluid block. Never delete its solid host or contents.
        if (!(state.getBlock() instanceof LiquidBlock)) return false;
        FluidState fluidState = state.getFluidState();
        if (fluidState.isEmpty()) return false;
        Fluid fluid = fluidState.getType();
        boolean gtWorldBlock = state.getBlock() instanceof gregtech.content.block.GTWorldFluidBlock;
        if (!gtWorldBlock && !fluidState.isSource()) return false;
        var biome = level.getBiome(front);
        int waterLevel = level.getSeaLevel();
        boolean infiniteVanilla = fluid == Fluids.WATER
                && front.getY() >= waterLevel - 15
                && front.getY() <= waterLevel
                && biome.is(net.minecraft.tags.BiomeTags.IS_RIVER);
        if (infiniteVanilla) return sink.fill(FluidAmount.of(fluid, 16000), GTFluidHandler.FluidAction.EXECUTE) > 0;
        if (!gtWorldBlock) {
            if (!drainsAt(side, fluid)) return false;
            FluidAmount bucket = FluidAmount.of(fluid, FLUID_BLOCK_AMOUNT);
            if (sink.fill(bucket, GTFluidHandler.FluidAction.SIMULATE) < FLUID_BLOCK_AMOUNT) return false;
            if (sink.fill(bucket, GTFluidHandler.FluidAction.EXECUTE) != FLUID_BLOCK_AMOUNT) return false;
            level.setBlock(front, Blocks.AIR.defaultBlockState(), 3);
            return true;
        }
        if (!drainsAtGtFluid(side, fluid)) return false;
        Fluid collected = gregtech.engine.fluid.ContainerFluidIdentity.source(fluid);
        int quanta = Math.max(1, fluidState.getAmount());
        int drained = 0;
        for (int i = 0; i < quanta; i++) {
            FluidAmount quantum = FluidAmount.of(collected, QUANTUM_AMOUNT);
            if (sink.fill(quantum, GTFluidHandler.FluidAction.SIMULATE) < QUANTUM_AMOUNT) break;
            if (sink.fill(quantum, GTFluidHandler.FluidAction.EXECUTE) != QUANTUM_AMOUNT) break;
            drained++;
        }
        if (drained == 0) return false;
        int left = quanta - drained;
        if (left <= 0) {
            level.setBlock(front, Blocks.AIR.defaultBlockState(), 3);
        } else {
            FlowingFluid flowing = (FlowingFluid) fluid;
            FluidState remaining = left >= FLUID_BLOCK_AMOUNT / QUANTUM_AMOUNT
                    ? flowing.getSource(false)
                    : flowing.getFlowing(left, false);
            level.setBlock(front, remaining.createLegacyBlock(), 3);
        }
        return true;
    }

    /** GT6 {@code BlockBaseFluid}: horizontal, or the vertical side gravity allows. */
    private static boolean drainsAtGtFluid(Direction side, Fluid fluid) {
        if (side.getAxis().isHorizontal()) return true;
        return gregtech.engine.fluid.FluidHazards.isLighterThanAir(fluid)
                ? side == Direction.DOWN
                : side == Direction.UP;
    }

    /**
     * GT6 {@code CoverDrain}: {@code SIDES_HORIZONTAL[aCoverSide] || FL.gas(tFluid) ||
     * (FL.lighter(tFluid) ? SIDES_BOTTOM : SIDES_TOP)[aCoverSide]} — a liquid block may only be
     * drained when that does not work against gravity.
     */
    private static boolean drainsAt(Direction side, Fluid fluid) {
        if (side.getAxis().isHorizontal()) return true;
        if (isGas(fluid)) return true;
        return gregtech.engine.fluid.FluidHazards.isLighterThanAir(fluid)
                ? side == Direction.DOWN
                : side == Direction.UP;
    }

    /**
     * GT6 {@code CoverDrain}: rain water into the machine, every 100 ticks, from the up face
     * and the four horizontal ones.
     *
     * <p>{@code FL.fill_} ignores whether the machine had room ({@code CoverDrain}), so this
     * returns the ordinary "did anything go in" answer rather than pretending to be strict.</p>
     */
    private static boolean collectRain(Level level, BlockPos machinePos, Direction side, GTFluidHandler sink) {
        if (side == Direction.DOWN) return false; // SIDES_TOP_HORIZONTAL
        if (!level.isRaining()) return false;
        BlockPos front = machinePos.relative(side);
        if (!level.hasChunkAt(front)) return false;
        if (!canCollectRainAt(level, machinePos, side)) return false;

        var climate = level.getBiome(front).value().getModifiedClimateSettings();
        long amount = rainAmount(climate.downfall(), climate.temperature(), level.isThundering());
        if (amount <= 0) return false;
        FluidAmount rain = FluidAmount.of(Fluids.WATER, (int) Math.min(Integer.MAX_VALUE, amount));
        return sink.fill(rain, GTFluidHandler.FluidAction.EXECUTE) > 0;
    }

    /** Current rain obstruction/support adapter; original BlockMetaType handling is not included. */
    public static boolean canCollectRainAt(Level level, BlockPos machinePos, Direction side) {
        if (side == Direction.DOWN) return false;
        BlockPos front = machinePos.relative(side);
        if (!level.hasChunkAt(front)) return false;
        BlockState state = level.getBlockState(front);
        if (!state.getFluidState().isEmpty()
                || state.getBlock() instanceof LiquidBlock
                || state.isFaceSturdy(level, front, side.getOpposite())
                || state.isFaceSturdy(level, front, Direction.UP)) return false;
        if (state.getBlock() instanceof net.minecraft.world.level.block.SlabBlock
                || state.getBlock() instanceof net.minecraft.world.level.block.StairBlock)
            return rainReaches(level, front.above());
        return rainReaches(level, front)
                && (side == Direction.UP
                        || level.getBlockState(front.below()).isFaceSturdy(level, front.below(), Direction.UP));
    }

    // TileEntityBase01Root.getRain uses precipitation height, not skylight brightness.
    private static boolean rainReaches(Level level, BlockPos pos) {
        return level.dimensionType().hasSkyLight()
                && level.getHeight(
                                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                                pos.getX(),
                                pos.getZ())
                        <= pos.getY();
    }

    /**
     * GT6 {@code CoverDrain}: {@code rainfall > 0 && temperature >= 0.2} gates the collection
     * and the amount is {@code (long)Math.max(1, rainfall * 10000) * (thundering ? 2 : 1)}.
     *
     * <p>Split out from {@link #collectRain} because it is the only part of the rain path that can be
     * checked in isolation: the live path needs {@code Level.isRaining()}, which is the interpolated
     * {@code rainLevel} that the server only ramps by 0.01 per tick ({@code ServerLevel})
     * before comparing it against 0.2 ({@code Level}), so a single call cannot drive it.</p>
     *
     * @return the millibuckets one operation delivers, or {@code 0} when the biome cannot rain
     */
    public static long rainAmount(float downfall, float temperature, boolean thundering) {
        return DrainCoverRules.rainAmount(downfall, temperature, thundering);
    }

    /**
     * GT6 {@code CoverVent}: {@code SERVER_TIME % 360 == 30 + 60 * aSide} — the tick inside the
     * 360 tick cycle at which this face's vent fires, so the six faces never all fire at once.
     *
     * <p>GT6 numbers sides in its own order ({@code SIDE_X_NEG} first), the port in
     * {@link Direction#ordinal()}; the six slots {@code 30, 90, 150, 210, 270, 330} are the same set,
     * only which physical face owns which slot differs. That is visible, not silent: the tests read
     * the phase from here instead of hard coding it.</p>
     */
    public static int ventPhase(Direction side) {
        return VENT_OFFSET + VENT_SLOT * side.ordinal();
    }

    /**
     * GT6 {@code CoverVent}: the air a vent pulls in is chosen by dimension —
     * {@code FL.Air_Nether} in the nether, {@code FL.Air_End} in the end, {@code FL.Air} everywhere
     * else.
     *
     * <p>Returned as GT6's own field name for {@code GTFluids.still}, which is how every other
     * caller in the port names a fluid. GT6's biome-set fallback for modded dimensions is not ported;
     * see the class javadoc.</p>
     */
    public static String ventAirField(ResourceKey<Level> dimension) {
        if (Level.NETHER.equals(dimension)) return "Air_Nether";
        if (Level.END.equals(dimension)) return "Air_End";
        return "Air";
    }

    /**
     * One air vent operation: GT6 {@code CoverVent}, air from in front of the cover into the
     * machine.
     *
     * <p>The order of the original's tests is kept — cycle slot first, then
     * {@code WD.collectable_air}, then the dimension switch — because that is what
     * decides how often the (cheaper) world queries are reached at all.</p>
     *
     * @param level       the server level the machine stands in; also the dimension the air comes from
     * @param machinePos  the machine's own position; the vent's face is {@code machinePos.relative(side)}
     * @param side        the absolute face the vent is attached to, which picks its cycle slot
     * @param sink        the machine as GT6's {@code FL.fill_} sees it (only its input tanks accept)
     * @param tickCounter the owner's cover tick counter, advancing once per server tick
     * @return whether any air went in, i.e. whether a partial 256000 mB fill was accepted
     */
    public static boolean tickVent(
            Level level, BlockPos machinePos, Direction side, GTFluidHandler sink, long tickCounter) {
        if (sink == null) return false;
        if (tickCounter % VENT_CYCLE != ventPhase(side)) return false;
        BlockPos front = machinePos.relative(side);
        if (!level.hasChunkAt(front)) return false;
        if (!collectableAir(level, front)) return false;
        String field = ventAirField(level.dimension());
        if (!Level.OVERWORLD.equals(level.dimension())
                && !Level.NETHER.equals(level.dimension())
                && !Level.END.equals(level.dimension())) {
            var biome = level.getBiome(front);
            if (biome.is(net.minecraft.tags.TagKey.create(
                            net.minecraft.core.registries.Registries.BIOME,
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(
                                    "gt6ce", "no_collectable_air")))
                    || biome.is(net.minecraft.tags.TagKey.create(
                            net.minecraft.core.registries.Registries.BIOME,
                            net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("c", "is_void"))))
                return false;
            if (biome.is(net.minecraft.tags.BiomeTags.IS_END)) field = "Air_End";
            else if (biome.is(net.minecraft.tags.BiomeTags.IS_NETHER)) field = "Air_Nether";
        }
        var air = GTFluids.still(field);
        if (air == null) return false;
        // FL.fill_ semantics: fill what fits, drop the rest. No second call and no all-or-nothing
        // simulate, exactly like CoverVent.
        FluidAmount stack = FluidAmount.of(air.get(), VENT_AIR_AMOUNT);
        return sink.fill(stack, GTFluidHandler.FluidAction.EXECUTE) > 0;
    }

    /**
     * GT6 {@code WD.collectable_air} ({@code WD}): the block in front must neither
     * collide nor be a liquid.
     *
     * <p>Both halves are kept and neither is narrowed to "is an air block", because the original
     * does not narrow it either — anything the player can reach through counts, which is why a vent
     * also works behind a torch or a sapling. The {@code LiquidBlock} test is what catches vanilla
     * water and lava and the port's {@code GTWorldFluidBlock}s even where their fluid state alone
     * would be ambiguous.</p>
     */
    private static boolean collectableAir(Level level, BlockPos front) {
        BlockState state = level.getBlockState(front);
        if (!state.getFluidState().isEmpty() || state.getBlock() instanceof LiquidBlock) return false;
        return state.getCollisionShape(level, front).isEmpty();
    }

    /**
     * Whether a fluid is a gas.
     *
     * <p>GT6's own predicate, not a table written here: {@code FL.gas} ({@code FL}) is
     * {@code STATE_GASEOUS}, which the port keeps as {@code RegisteredFluids.FluidEntry#gas()} and
     * which {@code FluidHazards} resolves for a live fluid, falling back to Forge's
     * lighter-than-air flag only for fluids GT6 never declared
     * ({@code FluidHazards}). It allocates nothing and caches nothing, so calling it from
     * {@link #drainsAt} on the cover tick is what it is meant for.</p>
     */
    private static boolean isGas(Fluid fluid) {
        return gregtech.engine.fluid.FluidHazards.isGas(fluid);
    }
}
