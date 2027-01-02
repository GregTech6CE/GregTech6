package gregtech.engine.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.GregTechConfig;
import gregtech.api.energy.EnergyType;
import gregtech.bridge.platform.ConfigSpecBridge;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.MachineEnvironmentalChecks.DamageAction;
import gregtech.engine.energy.MachineEnvironmentalChecks.WorldView;
import gregtech.engine.energy.MachineEnvironmentalRules.RuleState;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.BitRandomSource;
import net.minecraft.world.level.levelgen.PositionalRandomFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class MachineEnvironmentalConfigAndChecksTest {
    private static final RuleState ALL_ENABLED = new RuleState(true, true, true, true, true, true, true, true);
    private static final RuleState ALL_DISABLED = new RuleState(false, false, false, false, false, false, false, false);

    private static final List<RuleSpec> ENVIRONMENT_RULES = List.of(
            new RuleSpec(GregTechConfig.Rule.FIRE_EXPLOSIONS, "machines.explode_by_fire"),
            new RuleSpec(GregTechConfig.Rule.FIRE_BREAKING, "machines.break_by_fire"),
            new RuleSpec(GregTechConfig.Rule.RAIN_EXPLOSIONS, "machines.explode_by_rain"),
            new RuleSpec(GregTechConfig.Rule.RAIN_BREAKING, "machines.break_by_rain"),
            new RuleSpec(GregTechConfig.Rule.WATER_EXPLOSIONS, "machines.explode_by_water"),
            new RuleSpec(GregTechConfig.Rule.WATER_BREAKING, "machines.break_by_water"),
            new RuleSpec(GregTechConfig.Rule.THUNDER_EXPLOSIONS, "machines.explode_by_thunder"),
            new RuleSpec(GregTechConfig.Rule.THUNDER_BREAKING, "machines.break_by_thunder"));

    private static BlockEntityType<?> hostType;
    private static BlockState hostState;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
        hostType = BlockEntityType.FURNACE;
        hostState = Blocks.FURNACE.defaultBlockState();
    }

    @AfterEach
    void clearOverrides() {
        GregTechConfig.overrideEnvironmentRulesForTesting(null);
        GregTechConfig.overrideOverloadRulesForTesting(null, null);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(null);
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(null);
    }

    @Test
    void environmentRulesDefaultOffAndAreRegistered() {
        for (RuleSpec spec : ENVIRONMENT_RULES) {
            String ruleName = spec.rule().name();
            assertFalse(spec.rule().enabled(), ruleName + " must default to false");
            ConfigSpecBridge.EntryMetadata metadata = GregTechConfig.SPEC.metadata(spec.key());
            assertNotNull(metadata, spec.key() + " must be registered");
            assertEquals(Boolean.FALSE, metadata.defaultValue());
            String description = metadata.comment();
            assertNotNull(description, spec.key() + " must have a description");
            assertFalse(description.isBlank(), spec.key() + " description must not be blank");
            assertNotEquals(ruleName.toLowerCase(Locale.ROOT), description.strip());
        }
        assertFalse(GregTechConfig.anyEnvironmentalRuleEnabled());
    }

    @Test
    void overrideEnablesAllRulesAndClearingRestoresDefaults() {
        try {
            GregTechConfig.overrideEnvironmentRulesForTesting(true);
            assertTrue(GregTechConfig.anyEnvironmentalRuleEnabled());
            RuleState rules = GregTechConfig.environmentalRules();
            assertTrue(rules.anyEnabled());
            for (RuleSpec spec : ENVIRONMENT_RULES) {
                assertTrue(spec.rule().enabled(), spec.rule().name());
            }
        } finally {
            GregTechConfig.overrideEnvironmentRulesForTesting(null);
        }
        assertFalse(GregTechConfig.anyEnvironmentalRuleEnabled());
        assertFalse(GregTechConfig.environmentalRules().anyEnabled());
    }

    @Test
    void overrideRuleStateEnablesSingleRuleAndClearingRestoresDefaults() {
        RuleState waterBreakOnly = new RuleState(false, false, false, false, false, true, false, false);
        try {
            GregTechConfig.overrideEnvironmentRuleStateForTesting(waterBreakOnly);
            assertTrue(GregTechConfig.anyEnvironmentalRuleEnabled());
            assertEquals(waterBreakOnly, GregTechConfig.environmentalRules());
            assertTrue(GregTechConfig.Rule.WATER_BREAKING.enabled());
            assertFalse(GregTechConfig.Rule.WATER_EXPLOSIONS.enabled());
            assertFalse(GregTechConfig.Rule.RAIN_BREAKING.enabled());
        } finally {
            GregTechConfig.overrideEnvironmentRuleStateForTesting(null);
        }
        assertFalse(GregTechConfig.anyEnvironmentalRuleEnabled());
        assertEquals(ALL_DISABLED, GregTechConfig.environmentalRules());
    }

    @Test
    void overrideOverloadRulesControlsBreakingAndExplosionsIndependently() {
        try {
            GregTechConfig.overrideOverloadRulesForTesting(true, false);
            assertTrue(GregTechConfig.breakByOverload());
            assertFalse(GregTechConfig.explodeByOverload());

            GregTechConfig.overrideOverloadRulesForTesting(false, true);
            assertTrue(GregTechConfig.explodeByOverload());
            assertTrue(GregTechConfig.breakByOverload());
        } finally {
            GregTechConfig.overrideOverloadRulesForTesting(null, null);
        }
        assertFalse(GregTechConfig.breakByOverload());
        assertFalse(GregTechConfig.explodeByOverload());
    }

    @Test
    void removedMachineIsRejectedBeforeTouchingTheLevel() {
        var machine = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        machine.markRemoved();

        assertFalse(MachineEnvironmentalChecks.tick(machine));
        assertEquals(0, machine.levelReads);
        assertEquals(0, machine.energyTypesQueries);
    }

    @Test
    void clientSideNonPhaseAndDisabledRulesShortCircuitWithoutWorldAccess() {
        var machine = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        var damage = new RecordingDamage();

        var clientWorld = new RecordingWorldView();
        clientWorld.clientSide = true;
        clientWorld.gameTime = 5L;
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, clientWorld, ALL_ENABLED, damage));
        assertEquals(0, clientWorld.hazardQueries);
        assertEquals(0, clientWorld.random.nextIntCalls);

        var offPhaseWorld = new RecordingWorldView();
        offPhaseWorld.gameTime = 0L;
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, offPhaseWorld, ALL_ENABLED, damage));
        assertEquals(0, offPhaseWorld.hazardQueries);
        assertEquals(0, offPhaseWorld.random.nextIntCalls);

        var disabledRulesWorld = new RecordingWorldView();
        disabledRulesWorld.gameTime = 5L;
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, disabledRulesWorld, ALL_DISABLED, damage));
        assertEquals(0, disabledRulesWorld.hazardQueries);
        assertEquals(0, disabledRulesWorld.random.nextIntCalls);

        assertTrue(damage.events.isEmpty());
        assertEquals(0, machine.energyTypesQueries);
    }

    @Test
    void disabledWaterHazardDoesNotShortCircuitEnabledRainHazard() {
        var world = basePhaseWorld();
        world.fluidEverywhere = true;
        world.raining = true;
        var machine = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        var damage = new RecordingDamage();

        RuleState rainOnly = new RuleState(false, false, true, false, false, false, false, false);
        assertFalse(MachineEnvironmentalChecks.check(machine, machine, world, rainOnly, damage));
        assertEquals(0, world.fluidQueries);
        assertEquals(List.of(new DamageEvent(machine, 4.0F)), damage.events);
    }

    @Test
    void topOnlyCoverStillExposesHorizontalSidesToRainWhileAllFiveSidesShieldMachine() {
        var world = basePhaseWorld();
        world.raining = true;
        var machine = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        machine.rainProofSides.add(Direction.UP);
        var damage = new RecordingDamage();

        RuleState rainOnly = new RuleState(false, false, false, true, false, false, false, false);
        assertFalse(MachineEnvironmentalChecks.check(machine, machine, world, rainOnly, damage));
        assertEquals(List.of(new DamageEvent(machine, 0.1F)), damage.events);

        var shielded = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        for (Direction side : Direction.values()) {
            if (side != Direction.DOWN) {
                shielded.rainProofSides.add(side);
            }
        }
        var shieldedDamage = new RecordingDamage();
        assertTrue(MachineEnvironmentalChecks.check(shielded, shielded, world, rainOnly, shieldedDamage));
        assertTrue(shieldedDamage.events.isEmpty());
    }

    @Test
    void fireChecksBottomSideAndRespectsCoverProtection() {
        var world = basePhaseWorld();
        world.burningPositions.add(BlockPos.ZERO.below());
        var machine = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.CU));
        var damage = new RecordingDamage();

        RuleState fireOnly = new RuleState(true, false, false, false, false, false, false, false);
        // CU is weak to fire but not in ALL_EXPLODING, so explode_by_fire still uses 0.1F breaking power.
        assertFalse(MachineEnvironmentalChecks.check(machine, machine, world, fireOnly, damage));
        assertEquals(List.of(new DamageEvent(machine, 0.1F)), damage.events);

        machine.fireProofSides.add(Direction.DOWN);
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, world, fireOnly, damage));
        assertEquals(List.of(new DamageEvent(machine, 0.1F)), damage.events);
    }

    @Test
    void kineticAndSteamEnergyTypesNeverQueryEnvironmentalHazards() {
        var world = basePhaseWorld();
        var machine = new FakeEnergyBlockEntity(
                List.of(GregTechTags.Energy.RU, GregTechTags.Energy.KU, GregTechTags.Energy.STEAM));
        var damage = new RecordingDamage();

        assertTrue(MachineEnvironmentalChecks.check(machine, machine, world, ALL_ENABLED, damage));
        assertEquals(0, world.hazardQueries);
        assertEquals(0, world.random.nextIntCalls);
        assertTrue(damage.events.isEmpty());
    }

    @Test
    void machineEnergyAppliesOneGateUnderTheEndpointLock() {
        var eu = GregTechTags.Energy.EU;
        var side = Direction.NORTH;
        var endpoint = new FakeMachineEnergyEndpoint(eu, side, 32L);

        assertEquals(4, endpoint.doEnergyInjection(eu, side, 8, 4, true));
        assertEquals(0, endpoint.doEnergyExtraction(eu, side, 8, 4, true));
        assertEquals(1, endpoint.insufficientEnergyCalls);
        assertTrue(endpoint.injectCalls.isEmpty());
        assertTrue(endpoint.extractCalls.isEmpty());

        assertEquals(3, endpoint.doEnergyInjection(eu, side, -32, 4, true));
        assertEquals(2, endpoint.doEnergyExtraction(eu, side, 32, 4, true));
        assertEquals(List.of(new TransferCall(eu, side, -32L, 4L, true, true)), endpoint.injectCalls);
        assertEquals(List.of(new TransferCall(eu, side, 32L, 4L, true, true)), endpoint.extractCalls);

        endpoint.permitsTransfer = false;
        assertEquals(0, endpoint.doEnergyInjection(eu, side, 32, 4, true));
        assertEquals(0, endpoint.doEnergyExtraction(eu, side, 32, 4, true));
        assertEquals(1, endpoint.injectCalls.size());
        assertEquals(1, endpoint.extractCalls.size());
    }

    @Test
    void energyTransferDoesNotInvokeEnvironmentalChecksOrRejectPackets() {
        GregTechConfig.overrideEnvironmentRulesForTesting(true);
        var receiver = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        receiver.acceptAllSides = true;

        assertEquals(1L, EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, Direction.UP, 32L, 1L, receiver));
        assertEquals(1, receiver.injectCalls);
        assertEquals(0, receiver.energyTypesQueries);
        assertEquals(0, receiver.levelReads);
    }

    @Test
    void energyTransferRejectsRemovedReceiverAndEmitter() {
        var removedReceiver = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        removedReceiver.acceptAllSides = true;
        removedReceiver.emitAllSides = true;
        removedReceiver.markRemoved();

        assertEquals(
                0L, EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, Direction.UP, 32L, 1L, removedReceiver));
        assertEquals(
                0L, EnergyTransfer.extractEnergyFrom(GregTechTags.Energy.EU, Direction.UP, 32L, 1L, removedReceiver));
        assertEquals(0, removedReceiver.injectCalls);
        assertEquals(0, removedReceiver.extractCalls);

        var removedEmitter = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        removedEmitter.emitAllSides = true;
        removedEmitter.markRemoved();

        assertEquals(
                0L, EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.EU, Direction.EAST, 32L, 1L, removedEmitter));
        assertEquals(0L, EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.EU, 32L, 1L, removedEmitter));
        assertEquals(0, removedEmitter.levelReads);
        assertEquals(0, removedEmitter.emitSideQueries);

        var emitterRemovedMidLoop = new FakeEnergyBlockEntity(List.of(GregTechTags.Energy.EU));
        emitterRemovedMidLoop.emitAllSides = true;
        emitterRemovedMidLoop.removeOnLevelRead = true;

        assertEquals(0L, EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.EU, 32L, 2L, emitterRemovedMidLoop));
        assertTrue(emitterRemovedMidLoop.isRemoved());
        assertEquals(1, emitterRemovedMidLoop.emitSideQueries);
    }

    private static RecordingWorldView basePhaseWorld() {
        var world = new RecordingWorldView();
        world.gameTime = 5L;
        world.chunkLoaded = true;
        return world;
    }

    private record RuleSpec(GregTechConfig.Rule rule, String key) {}

    private record DamageEvent(BlockEntity machine, float power) {}

    private record TransferCall(
            EnergyType type, @Nullable Direction side, long size, long amount, boolean execute, boolean heldLock) {}

    private static final class RecordingDamage implements DamageAction {
        final List<DamageEvent> events = new ArrayList<>();

        @Override
        public void apply(BlockEntity machine, float power) {
            events.add(new DamageEvent(machine, power));
        }
    }

    private static final class RecordingWorldView implements WorldView {
        boolean clientSide;
        long gameTime;
        boolean chunkLoaded;
        boolean fluidEverywhere;
        boolean raining;
        boolean thundering;
        final Set<BlockPos> burningPositions = new HashSet<>();
        final FixedRandomSource random = new FixedRandomSource(0);
        int hazardQueries;
        int fluidQueries;

        @Override
        public boolean isClientSide() {
            return clientSide;
        }

        @Override
        public long gameTime() {
            return gameTime;
        }

        @Override
        public boolean hasChunkAt(BlockPos pos) {
            hazardQueries++;
            return chunkLoaded;
        }

        @Override
        public boolean isBurning(BlockPos pos) {
            hazardQueries++;
            return burningPositions.contains(pos);
        }

        @Override
        public boolean hasFluid(BlockPos pos) {
            hazardQueries++;
            fluidQueries++;
            return fluidEverywhere;
        }

        @Override
        public boolean isRainingAt(BlockPos pos) {
            hazardQueries++;
            return raining;
        }

        @Override
        public boolean isThundering() {
            hazardQueries++;
            return thundering;
        }

        @Override
        public RandomSource random() {
            return random;
        }
    }

    private static final class FixedRandomSource implements BitRandomSource {
        private final int value;
        int nextIntCalls;

        FixedRandomSource(int value) {
            this.value = value;
        }

        @Override
        public RandomSource fork() {
            return this;
        }

        @Override
        public PositionalRandomFactory forkPositional() {
            throw new UnsupportedOperationException();
        }

        @Override
        public void setSeed(long seed) {}

        @Override
        public int next(int bits) {
            return value;
        }

        @Override
        public int nextInt(int bound) {
            nextIntCalls++;
            return value % bound;
        }

        @Override
        public double nextGaussian() {
            return 0.0D;
        }
    }

    private static final class FakeEnergyBlockEntity extends BlockEntity implements IEnergyBlock {
        private final List<EnergyType> energyTypes;
        final EnumSet<Direction> fireProofSides = EnumSet.noneOf(Direction.class);
        final EnumSet<Direction> rainProofSides = EnumSet.noneOf(Direction.class);
        boolean acceptAllSides;
        boolean emitAllSides;
        boolean removeOnLevelRead;
        int levelReads;
        int energyTypesQueries;
        int injectCalls;
        int extractCalls;
        int emitSideQueries;

        FakeEnergyBlockEntity(List<EnergyType> energyTypes) {
            super(hostType, BlockPos.ZERO, hostState);
            this.energyTypes = energyTypes;
        }

        void markRemoved() {
            setRemoved();
            levelReads = 0;
        }

        @Override
        public @Nullable Level getLevel() {
            levelReads++;
            if (removeOnLevelRead) {
                removeOnLevelRead = false;
                setRemoved();
            }
            return super.getLevel();
        }

        @Override
        public boolean isEnergyType(EnergyType energy, @Nullable Direction side, boolean emitting) {
            return energyTypes.contains(energy) && (emitting ? emitAllSides : acceptAllSides);
        }

        @Override
        public Collection<EnergyType> getEnergyTypes(@Nullable Direction side) {
            energyTypesQueries++;
            return energyTypes;
        }

        @Override
        public boolean isEnergyAcceptingFrom(EnergyType energy, @Nullable Direction side, boolean theoretical) {
            return acceptAllSides && energyTypes.contains(energy);
        }

        @Override
        public boolean isEnergyEmittingTo(EnergyType energy, @Nullable Direction side, boolean theoretical) {
            emitSideQueries++;
            return emitAllSides && energyTypes.contains(energy);
        }

        @Override
        public long doEnergyInjection(
                EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
            injectCalls++;
            return acceptAllSides && energyTypes.contains(type) ? amount : 0L;
        }

        @Override
        public long doEnergyExtraction(
                EnergyType type, @Nullable Direction side, long size, long amount, boolean execute) {
            extractCalls++;
            return emitAllSides && energyTypes.contains(type) ? amount : 0L;
        }

        @Override
        public long getEnergyDemanded(EnergyType energy, @Nullable Direction side, long size) {
            return 0L;
        }

        @Override
        public long getEnergyOffered(EnergyType energy, @Nullable Direction side, long size) {
            return 0L;
        }

        @Override
        public long getEnergySizeInputRecommended(EnergyType energy, @Nullable Direction side) {
            return 32L;
        }

        @Override
        public long getEnergySizeOutputRecommended(EnergyType energy, @Nullable Direction side) {
            return 32L;
        }

        @Override
        public boolean isFireProof(Direction side) {
            return fireProofSides.contains(side);
        }

        @Override
        public boolean isRainProof(Direction side) {
            return rainProofSides.contains(side);
        }
    }

    private static final class FakeMachineEnergyEndpoint implements WithMachineEnergy {
        private final EnergyType supportedType;
        private final Direction supportedSide;
        private final long recommendedSize;
        boolean permitsTransfer = true;
        int insufficientEnergyCalls;
        final List<TransferCall> injectCalls = new ArrayList<>();
        final List<TransferCall> extractCalls = new ArrayList<>();

        FakeMachineEnergyEndpoint(EnergyType supportedType, Direction supportedSide, long recommendedSize) {
            this.supportedType = supportedType;
            this.supportedSide = supportedSide;
            this.recommendedSize = recommendedSize;
        }

        @Override
        public boolean permitsTransfer(boolean execute) {
            return permitsTransfer;
        }

        @Override
        public boolean isEnergyType(EnergyType type, @Nullable Direction side, boolean emitting) {
            return type == supportedType && side == supportedSide;
        }

        @Override
        public long getEnergySizeInputRecommended(EnergyType type, @Nullable Direction side) {
            return type == supportedType && side == supportedSide ? recommendedSize : 0L;
        }

        @Override
        public long getEnergySizeOutputRecommended(EnergyType type, @Nullable Direction side) {
            return type == supportedType && side == supportedSide ? recommendedSize : 0L;
        }

        @Override
        public void onInsufficientEnergy(EnergyType type, @Nullable Direction side) {
            insufficientEnergyCalls++;
        }

        @Override
        public long doInject(EnergyType energy, @Nullable Direction side, long size, long amount, boolean doInject) {
            injectCalls.add(new TransferCall(energy, side, size, amount, doInject, Thread.holdsLock(this)));
            return 3L;
        }

        @Override
        public long doExtract(EnergyType energy, @Nullable Direction side, long size, long amount, boolean doExtract) {
            extractCalls.add(new TransferCall(energy, side, size, amount, doExtract, Thread.holdsLock(this)));
            return 2L;
        }
    }
}
