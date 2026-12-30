package gregtech.engine.machine.runtime;

import static gregtech.api.energy.EnergyType.EU;
import static gregtech.api.energy.EnergyType.RU;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.energy.EnergyType;
import gregtech.content.blockentity.WithMachineEnergy;
import gregtech.engine.machine.EnergyBuffer;
import gregtech.engine.machine.EnergyView;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class WithMachineEnergyTest {
    private final PartContext context = mock(PartContext.class);

    @Test
    void pushOnlyOutputExposesPacketSizeButCannotBeDrainedAsABattery() {
        var output = EnergyBuffer.generator(context, -32, 2, 2, (size, count, receipt) -> receipt.accept(count));
        var host = new WithMachineEnergy.Output() {
            @Override
            public EnergyType energyType() {
                return RU;
            }

            @Override
            public EnergyView.Output energyStore() {
                return output;
            }

            @Override
            public boolean outputSide(Direction side) {
                return side == NORTH;
            }

            @Override
            public boolean outputEnabled() {
                return output.hasPacket();
            }

            @Override
            public boolean permitsTransfer(boolean execute) {
                return execute ? context.canMutate() : context.canRead();
            }
        };
        assertTrue(host.isEnergyEmittingTo(RU, NORTH, true));
        assertFalse(host.isEnergyEmittingTo(RU, SOUTH, true));
        assertFalse(host.isEnergyAcceptingFrom(RU, NORTH, true));
        assertEquals(0, host.getEnergySizeOutputRecommended(EU, NORTH));
        assertEquals(0, host.getEnergySizeOutputRecommended(RU, SOUTH));
        assertEquals(32, host.getEnergySizeOutputMin(RU, NORTH));
        assertEquals(32, host.getEnergySizeOutputMax(RU, NORTH));
        when(context.canRead()).thenReturn(true);
        assertFalse(host.isEnergyEmittingTo(RU, NORTH, false));
        output.restore(96);
        when(context.canMutate()).thenReturn(true);
        assertTrue(host.isEnergyEmittingTo(RU, NORTH, false));
        assertTrue(host.getEnergyCapacitorTypes(NORTH).isEmpty());
        assertEquals(0, host.doEnergyExtraction(RU, NORTH, 32, 1, true));
        assertEquals(0, host.doEnergyInjection(RU, NORTH, 32, 1, true));
        assertEquals(96, host.getEnergyStored(RU, NORTH));
        assertEquals(0, host.getEnergyStored(EU, NORTH));
        when(context.canRead()).thenReturn(false);
        assertFalse(host.isEnergyEmittingTo(RU, NORTH, false));
    }

    @Test
    void receivingCapacitorKeepsThePacketGateAndStopsBeforeTheUndervoltageBranch() {
        var buffer = new EnergyBuffer(context, 80);
        class Receiver implements WithMachineEnergy.Receiver, WithMachineEnergy.Capacitor {
            @Override
            public EnergyType energyType() {
                return EU;
            }

            @Override
            public EnergyView energyStore() {
                return buffer;
            }

            @Override
            public boolean hasEnergySurface(Direction side) {
                return side == SOUTH;
            }

            @Override
            public boolean permitsTransfer(boolean execute) {
                return execute ? context.canMutate() : context.canRead();
            }

            @Override
            public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
                return 32;
            }

            @Override
            public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
                return buffer.receive(size, amount, execute);
            }
        }
        var host = new Receiver();
        assertFalse(host.isEnergyAcceptingFrom(EU, null, true));
        assertFalse(host.isEnergyEmittingTo(EU, SOUTH, true));
        assertTrue(host.isEnergyCapacitorType(EU, SOUTH));
        assertFalse(host.isEnergyCapacitorType(RU, SOUTH));
        assertEquals(80, host.getEnergyCapacity(EU, SOUTH));
        when(context.canRead()).thenReturn(true);
        assertEquals(0, host.doEnergyInjection(EU, SOUTH, 8, 1, true));
        assertEquals(2, host.doEnergyInjection(EU, SOUTH, 32, 3, false));
        when(context.canMutate()).thenReturn(true);
        when(context.revalidate()).thenReturn(true);
        assertEquals(0, host.doEnergyInjection(RU, SOUTH, 32, 3, true));
        assertEquals(0, host.doEnergyInjection(EU, NORTH, 32, 3, true));
        assertEquals(1, host.doEnergyInjection(EU, SOUTH, 8, 1, true));
        assertEquals(0, host.getEnergyStored(EU, SOUTH));
        assertEquals(2, host.doEnergyInjection(EU, SOUTH, 32, 3, true));
        assertEquals(64, host.getEnergyStored(EU, SOUTH));
        assertEquals(0, host.doEnergyExtraction(EU, SOUTH, 32, 1, true));
    }
}
