package gregtech.engine.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import gregtech.GregTechConfig;
import gregtech.bridge.platform.ConfigSpecBridge;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.engine.energy.MachineEnvironmentalChecks.DamageAction;
import gregtech.engine.energy.MachineEnvironmentalChecks.WorldView;
import gregtech.engine.energy.MachineEnvironmentalRules.RuleState;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.AfterEach;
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

    @AfterEach
    void clearOverrides() {
        GregTechConfig.overrideEnvironmentRulesForTesting(null);
        GregTechConfig.overrideOverloadRulesForTesting(null, null);
        MachineEnvironmentalChecks.overrideHazardRandomForTesting(null);
        MachineEnvironmentalChecks.overrideCheckPhaseForTesting(null);
    }

    @Test
    void environmentRulesDefaultOffWithCompleteDescriptions() {
        for (RuleSpec spec : ENVIRONMENT_RULES) {
            String ruleName = spec.rule().name();
            assertFalse(spec.rule().enabled(), ruleName + " must default to false");
            ConfigSpecBridge.EntryMetadata metadata = GregTechConfig.SPEC.metadata(spec.key());
            assertNotNull(metadata, spec.key() + " must be registered");
            String description = metadata.comment();
            assertEquals(Boolean.FALSE, metadata.defaultValue());
            assertNotNull(description, spec.key() + " must have a description");
            assertNotEquals(ruleName.toLowerCase(Locale.ROOT), description.strip());
            assertTrue(description.contains("Original GT6"), spec.key() + " must reference original GT6");
            assertTrue(description.contains("disabled by default"), spec.key() + " must state the default");
            assertTrue(
                    description.contains(spec.key().substring("machines.".length())),
                    spec.key() + " description must name its rule");
            if (ruleName.contains("EXPLOSIONS")) {
                assertTrue(description.contains("4.0F"), spec.key() + " must document the 4.0F area explosion");
                assertTrue(
                        description.contains("always destroys the machine"),
                        spec.key() + " must document implied destruction");
            } else {
                assertTrue(description.contains("0.1F"), spec.key() + " must document the 0.1F removal power");
                assertTrue(
                        description.contains("without damaging terrain"),
                        spec.key() + " must document sound-only removal");
            }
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
        var machine = mock(BasicMachineBlockEntity.class);
        when(machine.isRemoved()).thenReturn(true);

        assertFalse(MachineEnvironmentalChecks.tick(machine));
        verify(machine, never()).getLevel();
        verify(machine, never()).getEnergyTypes(isNull());
    }

    @Test
    void clientSideNonPhaseAndDisabledRulesShortCircuitWithoutWorldAccess() {
        var machine = mock(BasicMachineBlockEntity.class);
        var damage = mock(DamageAction.class);

        var clientWorld = mock(WorldView.class);
        when(clientWorld.isClientSide()).thenReturn(true);
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, clientWorld, ALL_ENABLED, damage));
        verify(clientWorld).isClientSide();
        verifyNoMoreInteractions(clientWorld);

        var offPhaseWorld = mock(WorldView.class);
        when(offPhaseWorld.gameTime()).thenReturn(0L);
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, offPhaseWorld, ALL_ENABLED, damage));
        verify(offPhaseWorld).isClientSide();
        verify(offPhaseWorld).gameTime();
        verifyNoMoreInteractions(offPhaseWorld);

        var phaseWorld = mock(WorldView.class);
        when(phaseWorld.gameTime()).thenReturn(5L);
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, phaseWorld, ALL_DISABLED, damage));
        verify(phaseWorld).isClientSide();
        verify(phaseWorld).gameTime();
        verifyNoMoreInteractions(phaseWorld);

        verifyNoInteractions(damage);
        verify(machine, never()).getEnergyTypes(isNull());
    }

    @Test
    void disabledWaterHazardDoesNotShortCircuitEnabledRainHazard() {
        var world = basePhaseWorld();
        var machine = mock(BasicMachineBlockEntity.class);
        var damage = mock(DamageAction.class);
        when(machine.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(machine.getEnergyTypes(isNull())).thenReturn(List.of(GregTechTags.Energy.EU));
        when(world.hasFluid(any())).thenReturn(true);
        when(world.isRainingAt(any())).thenReturn(true);
        when(world.random().nextInt(100)).thenReturn(0);

        RuleState rainOnly = new RuleState(false, false, true, false, false, false, false, false);
        assertFalse(MachineEnvironmentalChecks.check(machine, machine, world, rainOnly, damage));
        verify(world, never()).hasFluid(any());
        verify(damage, times(1)).apply(machine, 4.0F);
    }

    @Test
    void topOnlyCoverStillExposesHorizontalSidesToRainWhileAllFiveSidesShieldMachine() {
        var world = basePhaseWorld();
        var machine = mock(BasicMachineBlockEntity.class);
        var damage = mock(DamageAction.class);
        when(machine.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(machine.getEnergyTypes(isNull())).thenReturn(List.of(GregTechTags.Energy.EU));
        when(world.isRainingAt(any())).thenReturn(true);
        when(world.random().nextInt(100)).thenReturn(0);

        when(machine.isRainProof(Direction.UP)).thenReturn(true);
        RuleState rainOnly = new RuleState(false, false, false, true, false, false, false, false);
        assertFalse(MachineEnvironmentalChecks.check(machine, machine, world, rainOnly, damage));
        verify(damage, times(1)).apply(machine, 0.1F);

        var shielded = mock(BasicMachineBlockEntity.class);
        var shieldedDamage = mock(DamageAction.class);
        when(shielded.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(shielded.getEnergyTypes(isNull())).thenReturn(List.of(GregTechTags.Energy.EU));
        for (Direction side : Direction.values()) {
            if (side != Direction.DOWN) when(shielded.isRainProof(side)).thenReturn(true);
        }
        assertTrue(MachineEnvironmentalChecks.check(shielded, shielded, world, rainOnly, shieldedDamage));
        verifyNoInteractions(shieldedDamage);
    }

    @Test
    void fireChecksBottomSideAndRespectsCoverProtection() {
        var world = basePhaseWorld();
        var machine = mock(BasicMachineBlockEntity.class);
        var damage = mock(DamageAction.class);
        when(machine.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(machine.getEnergyTypes(isNull())).thenReturn(List.of(GregTechTags.Energy.CU));
        when(world.isBurning(BlockPos.ZERO.below())).thenReturn(true);
        when(world.random().nextInt(10)).thenReturn(0);

        RuleState fireOnly = new RuleState(true, false, false, false, false, false, false, false);
        // CU is weak to fire but not in ALL_EXPLODING, so explode_by_fire still uses 0.1F breaking power.
        assertFalse(MachineEnvironmentalChecks.check(machine, machine, world, fireOnly, damage));
        verify(damage, times(1)).apply(machine, 0.1F);

        when(machine.isFireProof(Direction.DOWN)).thenReturn(true);
        assertTrue(MachineEnvironmentalChecks.check(machine, machine, world, fireOnly, damage));
        verifyNoMoreInteractions(damage);
    }

    @Test
    void kineticAndSteamEnergyTypesNeverQueryEnvironmentalHazards() {
        var world = basePhaseWorld();
        var machine = mock(BasicMachineBlockEntity.class);
        var damage = mock(DamageAction.class);
        when(machine.getBlockPos()).thenReturn(BlockPos.ZERO);
        when(machine.getEnergyTypes(isNull()))
                .thenReturn(List.of(GregTechTags.Energy.RU, GregTechTags.Energy.KU, GregTechTags.Energy.STEAM));

        assertTrue(MachineEnvironmentalChecks.check(machine, machine, world, ALL_ENABLED, damage));
        verify(world, never()).hasChunkAt(any());
        verify(world, never()).isBurning(any());
        verify(world, never()).hasFluid(any());
        verify(world, never()).isRainingAt(any());
        verify(world, never()).isThundering();
        verify(world.random(), never()).nextInt(anyInt());
        verifyNoInteractions(damage);
    }

    @Test
    void machineEnergyAppliesOneGateUnderTheEndpointLock() {
        var endpoint = mock(WithMachineEnergy.class, CALLS_REAL_METHODS);
        when(endpoint.permitsTransfer(true)).thenReturn(true);
        var eu = GregTechTags.Energy.EU;
        var side = Direction.NORTH;
        when(endpoint.isEnergyType(eu, side, false)).thenReturn(true);
        when(endpoint.isEnergyType(eu, side, true)).thenReturn(true);
        when(endpoint.getEnergySizeInputRecommended(eu, side)).thenReturn(32L);
        when(endpoint.getEnergySizeOutputRecommended(eu, side)).thenReturn(32L);
        when(endpoint.doInject(eu, side, -32, 4, true)).thenAnswer(call -> {
            assertTrue(Thread.holdsLock(endpoint));
            return 3L;
        });
        when(endpoint.doExtract(eu, side, 32, 4, true)).thenAnswer(call -> {
            assertTrue(Thread.holdsLock(endpoint));
            return 2L;
        });

        assertEquals(4, endpoint.doEnergyInjection(eu, side, 8, 4, true));
        assertEquals(0, endpoint.doEnergyExtraction(eu, side, 8, 4, true));
        verify(endpoint).onInsufficientEnergy(eu, side);
        verify(endpoint, never()).doInject(eu, side, 8, 4, true);
        verify(endpoint, never()).doExtract(eu, side, 8, 4, true);
        assertEquals(3, endpoint.doEnergyInjection(eu, side, -32, 4, true));
        assertEquals(2, endpoint.doEnergyExtraction(eu, side, 32, 4, true));
        verify(endpoint).doInject(eu, side, -32, 4, true);
        verify(endpoint).doExtract(eu, side, 32, 4, true);
    }

    @Test
    void energyTransferDoesNotInvokeEnvironmentalChecksOrRejectPackets() {
        var receiver = mock(BasicMachineBlockEntity.class);
        when(receiver.isEnergyAcceptingFrom(GregTechTags.Energy.EU, Direction.UP, false))
                .thenReturn(true);
        when(receiver.doEnergyInjection(eq(GregTechTags.Energy.EU), eq(Direction.UP), eq(32L), eq(1L), eq(true)))
                .thenReturn(1L);

        assertEquals(1L, EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, Direction.UP, 32L, 1L, receiver));
        verify(receiver, never()).getEnergyTypes(any());
        verify(receiver, never()).getLevel();
    }

    @Test
    void energyTransferRejectsRemovedReceiverAndEmitter() {
        var removedReceiver = mock(BasicMachineBlockEntity.class);
        when(removedReceiver.isRemoved()).thenReturn(true);
        assertEquals(
                0L, EnergyTransfer.insertEnergyInto(GregTechTags.Energy.EU, Direction.UP, 32L, 1L, removedReceiver));
        assertEquals(
                0L, EnergyTransfer.extractEnergyFrom(GregTechTags.Energy.EU, Direction.UP, 32L, 1L, removedReceiver));
        verify(removedReceiver, never()).doEnergyInjection(any(), any(), eq(32L), eq(1L), eq(true));
        verify(removedReceiver, never()).doEnergyExtraction(any(), any(), eq(32L), eq(1L), eq(true));

        var removedEmitter = mock(BasicMachineBlockEntity.class);
        when(removedEmitter.isRemoved()).thenReturn(true);
        assertEquals(
                0L, EnergyTransfer.emitEnergyToSide(GregTechTags.Energy.EU, Direction.EAST, 32L, 1L, removedEmitter));
        assertEquals(0L, EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.EU, 32L, 1L, removedEmitter));
        verify(removedEmitter, never()).getLevel();
        verify(removedEmitter, never()).isEnergyEmittingTo(any(), any(), eq(false));

        var emitterRemovedMidLoop = mock(BasicMachineBlockEntity.class);
        boolean[] removed = new boolean[1];
        when(emitterRemovedMidLoop.isRemoved()).thenAnswer(invocation -> removed[0]);
        when(emitterRemovedMidLoop.isEnergyEmittingTo(eq(GregTechTags.Energy.EU), any(), eq(false)))
                .thenReturn(true);
        when(emitterRemovedMidLoop.getLevel()).thenAnswer(invocation -> {
            removed[0] = true;
            return null;
        });

        assertEquals(0L, EnergyTransfer.emitEnergyToNetwork(GregTechTags.Energy.EU, 32L, 2L, emitterRemovedMidLoop));
        verify(emitterRemovedMidLoop, times(1)).isEnergyEmittingTo(eq(GregTechTags.Energy.EU), any(), eq(false));
    }

    private static WorldView basePhaseWorld() {
        var world = mock(WorldView.class);
        var random = mock(RandomSource.class);
        when(world.gameTime()).thenReturn(5L);
        when(world.hasChunkAt(any())).thenReturn(true);
        when(world.random()).thenReturn(random);
        return world;
    }

    private record RuleSpec(GregTechConfig.Rule rule, String key) {}
}
