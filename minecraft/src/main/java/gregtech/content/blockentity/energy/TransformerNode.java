package gregtech.content.blockentity.energy;

import gregtech.api.energy.EnergyType;
import gregtech.content.block.energy.ElectricTransformerBlock;
import gregtech.content.energy.ElectricTransformerControl;
import gregtech.engine.energy.EnergyTransfer;
import gregtech.engine.energy.MachineEnvironmentalChecks;
import gregtech.engine.tool.GTToolHelper;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/** The two transformers share step-up and step-down packet limits. */
abstract class TransformerNode extends BufferedEnergyNode {
    TransformerNode(EnergyNodeBlockEntity host) {
        super(host);
    }

    boolean inverted() {
        return host.transformerInverted();
    }

    @Override
    @Nullable
    EnergyDeviceTool toolAction(ItemStack tool) {
        return host.isInvertible() && GTToolHelper.isMonkeyWrench(tool) ? this::invert : null;
    }

    @Override
    void invert(Player player, ItemStack tool) {
        boolean up = host.toggleInverted();
        GTToolHelper.damageForUse(tool, 1, player);
        showInversionMode(player, up);
    }

    @Override
    void inversionChanged() {
        host.device.bufferedInput = 0;
    }

    @Override
    long inputRate() {
        return host.spec().inputRate();
    }

    @Override
    boolean acceptsPacket(EnergyType type, @Nullable Direction side) {
        return host.isEnergyAcceptingFrom(type, side, false);
    }

    @Override
    long minInput(EnergyType type, @Nullable Direction side) {
        if (!acceptsInputType(type)) return super.minInput(type, side);
        var spec = host.spec();
        if (!inverted()) return spec.inputRate() <= 16 ? 1 : spec.inputRate() / 2;
        long minimumOutputSize = Math.max(1, spec.outputRate() / 2);
        return minimumOutputSize <= 8 ? 1 : minimumOutputSize;
    }

    @Override
    long maxInput(EnergyType type, @Nullable Direction side) {
        if (!acceptsInputType(type)) return super.maxInput(type, side);
        var spec = host.spec();
        return inverted() ? Math.max(spec.inputRate(), spec.outputRate() * 8) : spec.inputRate() * 2;
    }

    @Override
    void checkEnvironment(boolean hadOutput) {}

    @Override
    long minOutput(EnergyType type, @Nullable Direction side) {
        if (!acceptsOutputType(type)) return super.minOutput(type, side);
        var spec = host.spec();
        return inverted() ? Math.max(1, spec.inputRate() * 3 / 4) : Math.max(1, spec.outputRate() / 2);
    }

    static final class Electric extends TransformerNode {
        @Override
        boolean supportsControlPanels() {
            return true;
        }

        @Override
        boolean coverPossible() {
            return true;
        }

        private final ElectricTransformerControl electricControl;

        Electric(EnergyNodeBlockEntity host) {
            super(host);
            electricControl = new ElectricTransformerControl(host::setChanged, this::isCurrent);
        }

        @Override
        void onBound() {
            electricControl.select(inverted());
        }

        @Override
        void inversionChanged() {
            super.inversionChanged();
            electricControl.select(inverted());
        }

        @Override
        void saveState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
            super.saveState(tag, lookup);
            electricControl.save(tag);
        }

        @Override
        void loadState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
            super.loadState(tag, lookup);
            electricControl.load(tag);
        }

        @Override
        ElectricTransformerControl control() {
            return electricControl;
        }

        @Override
        boolean acceptsFrom(@Nullable Direction side, boolean theoretical) {
            if (!theoretical && !electricControl.accepts()) return false;
            return side == null || (inverted() ? side != host.facing() : side == host.facing());
        }

        @Override
        boolean emitsTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return side == null || (inverted() ? side == host.facing() : side != host.facing());
        }

        @Override
        boolean overloads(EnergyType type, @Nullable Direction side, long magnitude) {
            return magnitude > host.getEnergySizeInputMax(type, side);
        }

        @Override
        void tickCoversBeforeDevice(Level level) {}

        @Override
        void emitOutput() {
            host.panels().beforeTick();
            host.tickCoverComponents(host.getLevel());
            if (!isCurrent()) return;
            var spec = host.spec();
            long offeredPackets = inverted() ? 1 : spec.inputRate() / spec.outputRate();
            long packetSize = inverted() ? host.device.bufferedInput : host.device.bufferedInput / offeredPackets;
            long maxPacketSize = host.getEnergySizeOutputMax(spec.outType(), null);
            if (electricControl.mode() > 0) {
                packetSize = Math.min(packetSize, electricControl.limit(maxPacketSize));
            }

            boolean canEmit =
                    packetSize >= host.getEnergySizeOutputMin(host.spec().outType(), null);
            boolean emitted = false;
            if (canEmit) {
                if (packetSize > maxPacketSize) {
                    host.device.handleInputOverload(packetSize);
                } else {
                    long receivedPackets =
                            EnergyTransfer.emitEnergyToNetwork(host.spec().outType(), packetSize, offeredPackets, host);
                    long acceptedPackets = Math.min(offeredPackets, receivedPackets);
                    host.conversionMeter().output(host.getLevel().getGameTime(), packetSize, acceptedPackets);
                    if (receivedPackets > 0) {
                        host.device.bufferedInput -= acceptedPackets * packetSize;
                        emitted = true;
                    }
                }
            }

            if (!isCurrent()) return;
            electricControl.tick(canEmit, emitted);
            host.device.coolDownOverload(canEmit);
            var activity = ElectricTransformerBlock.ACTIVITY;
            if (host.getBlockState().hasProperty(activity)
                    && host.getBlockState().getValue(activity) != electricControl.visual()) {
                host.getLevel()
                        .setBlock(
                                host.getBlockPos(),
                                host.getBlockState().setValue(activity, electricControl.visual()),
                                Block.UPDATE_ALL);
            }
            host.panels().afterTick();
        }

        @Override
        void checkEnvironment(boolean hadOutput) {
            if (!host.device.stopped && electricControl.running()) MachineEnvironmentalChecks.tick(host);
        }
    }

    static final class Rotation extends TransformerNode {
        private static final String NEGATIVE_INPUT_KEY = "gt.rotation_negative_input";

        private boolean negativeInput;

        Rotation(EnergyNodeBlockEntity host) {
            super(host);
        }

        @Override
        void inversionChanged() {
            super.inversionChanged();
            negativeInput = false;
        }

        @Override
        void saveState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
            super.saveState(tag, lookup);
            tag.putBoolean(NEGATIVE_INPUT_KEY, negativeInput);
        }

        @Override
        void loadState(CompoundTag tag, @Nullable HolderLookup.Provider lookup) {
            super.loadState(tag, lookup);
            negativeInput = tag.getBoolean(NEGATIVE_INPUT_KEY);
        }

        private Direction outputFace() {
            return inverted() ? host.facing() : host.facing().getOpposite();
        }

        @Override
        boolean acceptsFrom(@Nullable Direction side, boolean theoretical) {
            return side == null || side == outputFace().getOpposite();
        }

        @Override
        boolean emitsTo(EnergyType type, @Nullable Direction side, boolean theoretical) {
            return side == null || side == outputFace();
        }

        @Override
        void recordInput(long size) {
            negativeInput = size < 0;
        }

        @Override
        void emitOutput() {
            var spec = host.spec();
            long packetSize = inverted()
                    ? host.device.bufferedInput
                    : host.device.bufferedInput * spec.outputRate() / spec.inputRate();
            long minPacketSize = host.getEnergySizeOutputMin(spec.outType(), outputFace());
            long maxPacketSize = host.getEnergySizeOutputMax(host.spec().outType(), outputFace());
            if (packetSize >= minPacketSize && packetSize <= maxPacketSize) {
                long acceptedPackets = EnergyTransfer.emitEnergyToSide(
                        host.spec().outType(),
                        outputFace(),
                        negativeInput ? -packetSize : packetSize,
                        inverted() ? 1 : 4,
                        host);
                host.conversionMeter().output(host.getLevel().getGameTime(), packetSize, acceptedPackets);
            }
            // The rotation transformer wastes up to one input maximum even with no receiver.
            if (host.device.bufferedInput > 0) {
                host.device.bufferedInput = Math.max(
                        0, host.device.bufferedInput - maxInput(host.spec().inType(), null));
                host.setChanged();
            }
        }
    }
}
