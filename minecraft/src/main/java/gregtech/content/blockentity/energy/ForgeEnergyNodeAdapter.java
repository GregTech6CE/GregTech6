package gregtech.content.blockentity.energy;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.energy.GTEnergyStorage;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/** Bridges GT packet transfers to the adjacent Forge Energy storage or an exposed RF input port. */
final class ForgeEnergyNodeAdapter {
    private final EnergyNodeBlockEntity host;
    private final Port unsided = new Port(null);
    private final Port[] sided = new Port[Direction.values().length];

    ForgeEnergyNodeAdapter(EnergyNodeBlockEntity host) {
        this.host = host;
    }

    boolean exposes(@Nullable Direction side) {
        return !host.isRemoved() && host.device.current().exposesRfInput(side);
    }

    GTEnergyStorage capability(@Nullable Direction side) {
        if (side == null) return unsided;
        int index = side.ordinal();
        Port port = sided[index];
        if (port == null) {
            port = new Port(side);
            sided[index] = port;
        }
        return port;
    }

    void push() {
        var level = host.getLevel();
        var pos = host.getBlockPos().relative(host.facing());
        if (!level.hasChunkAt(pos)) return;
        var neighbor = level.getBlockEntity(pos);
        if (neighbor == null) return;
        var source = host.device.current();
        var storage = BlockCapabilities.energyStorage(neighbor, host.facing().getOpposite());
        if (storage == null) return;
        boolean canReceive = storage.canReceive();
        if (!source.canWrite() || !canReceive) return;

        long inputCost = host.device.inputCostPerOutputPacket();
        int packetSize = (int) host.device.effectiveOutputRate();
        for (int packet = 0; packet < 64 && host.device.input.available() >= inputCost; packet++) {
            if (host.device.stopped) break;
            // A partial FE receipt still consumes one indivisible input packet.
            long received = host.device.input.dispatch(
                    inputCost,
                    reserved -> {
                        int simulated = storage.receiveEnergy(packetSize, true);
                        if (!source.canWrite() || host.device.stopped || simulated < packetSize) return 0;
                        return Math.min(packetSize, storage.receiveEnergy(packetSize, false));
                    },
                    accepted -> accepted > 0 ? inputCost : 0);
            if (received <= 0) break;
            host.conversionMeter().output(level.getGameTime(), received, 1);
            if (received < packetSize || !source.canContinueTick()) break;
        }
    }

    private final class Port implements GTEnergyStorage {
        @Nullable
        private final Direction side;

        Port(@Nullable Direction side) {
            this.side = side;
        }

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            var device = host.device.current();
            return maxReceive > 0 && canReceive(device) ? device.receiveRf(maxReceive, simulate) : 0;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return exposes(side) ? (int) Math.min(Integer.MAX_VALUE, host.device.input.stored()) : 0;
        }

        @Override
        public int getMaxEnergyStored() {
            return exposes(side) ? (int) Math.min(Integer.MAX_VALUE, host.capacity()) : 0;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return canReceive(host.device.current());
        }

        private boolean canReceive(EnergyDeviceBehavior device) {
            return !host.isRemoved() && device.exposesRfInput(side) && device.canReceiveRf(side);
        }
    }
}
