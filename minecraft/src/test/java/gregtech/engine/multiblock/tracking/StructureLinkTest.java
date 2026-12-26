package gregtech.engine.multiblock.tracking;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import gregtech.content.blockentity.machine.AddonEnergyPartBlockEntity;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.StructureDefinition.ClaimPolicy;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StructureLinkTest {
    private static final BlockPos OWNER = BlockPos.ZERO;
    private static final BlockPos FIXED = OWNER.east();
    private static final BlockPos REPEAT = FIXED.above();
    private static final LargeMachineLayouts.Cell WALL = new LargeMachineLayouts.Cell(1, 0, 0, 1, Role.CASING);
    private final Level level = mock(Level.class);
    private final TrackedMultiblock machine = mock(TrackedMultiblock.class);
    private final StructureLink structure = new StructureLink(machine);
    private final PatternMatch match = new PatternMatch(
            List.of(new PatternMatch.FixedCell(WALL, FIXED)),
            List.of(new LargeMachineLayouts.Placed(WALL, REPEAT)),
            Map.of("layer", 1));

    @BeforeEach
    void setup() {
        var controller = mock(BlockEntity.class);
        when(machine.trackedEntity()).thenReturn(controller);
        when(controller.getBlockPos()).thenReturn(OWNER);
        when(controller.getLevel()).thenReturn(level);
    }

    private AddonEnergyPartBlockEntity install(BlockPos pos) {
        var port = mock(AddonEnergyPartBlockEntity.class);
        when(level.hasChunkAt(pos)).thenReturn(true);
        when(level.getBlockEntity(pos)).thenReturn(port);
        when(port.canBind(OWNER)).thenReturn(true);
        return port;
    }

    @Test
    void reevaluationRefreshesConditionReferencesEvenWithoutAClaimOrFormationEdge() {
        var fixed = install(FIXED);
        var old = install(REPEAT);
        when(fixed.satisfied()).thenReturn(true);
        when(old.satisfied()).thenReturn(true);
        assertTrue(structure.bind(match, ClaimPolicy.PER_CELL));
        assertTrue(structure.conditionsMet());
        verify(old).bind(OWNER, Role.CASING);

        var replacement = install(REPEAT);
        when(fixed.hasBindingCache(OWNER, Role.CASING)).thenReturn(true);
        when(replacement.hasBindingCache(OWNER, Role.CASING)).thenReturn(true);
        assertTrue(structure.bind(match, ClaimPolicy.PER_CELL));
        verify(replacement, never()).bind(OWNER, Role.CASING);
        clearInvocations(level, old);
        assertFalse(structure.conditionsMet());
        when(replacement.satisfied()).thenReturn(true);
        assertTrue(structure.conditionsMet());
        verifyNoInteractions(level, old);
        structure.releaseClaims();
        verify(replacement).release(OWNER);
        verify(fixed).release(OWNER);
    }

    @Test
    void aConflictRejectsFormationButOnlyPerCellControllersRetainAvailableToolBindings() {
        var fixed = install(FIXED);
        var occupied = install(REPEAT);
        when(occupied.canBind(OWNER)).thenReturn(false);
        assertFalse(structure.bind(match, ClaimPolicy.PER_CELL));
        verify(fixed).bind(OWNER, Role.CASING);
        verify(occupied, never()).bind(OWNER, Role.CASING);
        assertFalse(structure.bind(match, ClaimPolicy.ATOMIC));
        verify(fixed).release(OWNER);
        verify(occupied, never()).release(OWNER);
    }

    @Test
    void incompleteMatchesNeverReadAnUnloadedCellOrSampleAnUnpaidPart() {
        var fixed = install(FIXED);
        structure.bindForTools(match);
        verify(fixed).bind(OWNER, Role.CASING);
        verify(fixed, never()).satisfied();
        verify(level, never()).getBlockEntity(REPEAT);
        when(level.hasChunkAt(FIXED)).thenReturn(false);
        structure.releaseClaims();
        verify(fixed, never()).release(OWNER);
    }

    @Test
    void blockIdMatchesNeedAnExplicitChoiceBetweenOrdinaryBlocksTankPortsAndRodTools() {
        var cell = new LargeMachineLayouts.Cell(1, 0, 0, 0, Role.CASING, "fixedblock#test:shell");
        var plain = new PatternMatch(
                List.of(new PatternMatch.FixedCell(cell, FIXED)),
                List.of(new LargeMachineLayouts.Placed(cell, REPEAT)),
                Map.of("rod", 1));
        var fixed = install(FIXED);
        assertTrue(structure.bind(plain, ClaimPolicy.ATOMIC));
        verify(fixed, never()).bind(OWNER, Role.CASING);
        assertFalse(structure.bindIncludingPlain(plain, ClaimPolicy.ATOMIC));
        verify(fixed, never()).bind(OWNER, Role.CASING);
        structure.bindForToolsIncludingPlain(plain);
        verify(fixed).bind(OWNER, Role.CASING);
        verify(level, never()).getBlockEntity(REPEAT);
        var repeat = install(REPEAT);
        assertTrue(structure.bindIncludingPlain(plain, ClaimPolicy.ATOMIC));
        verify(repeat).bind(OWNER, Role.CASING);
    }

    @Test
    void aRepeatedRemovalCannotReleaseClaimsAtAnAlreadyReoccupiedPosition() {
        install(FIXED);
        structure.bindForTools(match);
        var replacement = install(FIXED);
        var controller = machine.trackedEntity();
        when(controller.isRemoved()).thenReturn(true);
        structure.remove();
        verify(replacement, never()).release(OWNER);
    }
}
