package gregtech.gametest;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** One-packet addon buffer. A vanilla block entity provides the host without registering a test block. */
public class AddonEnergyPort extends BarrelBlockEntity implements EnergyBlock {
    private final long voltage;
    private long stored;

    public AddonEnergyPort(BlockPos pos, long voltage) {
        super(pos, Blocks.BARREL.defaultBlockState());
        this.voltage = voltage;
    }

    long sendTo(BlockEntity neighbor, Direction receivingFace, boolean execute) {
        if (!(neighbor instanceof EnergyBlock target) || stored < voltage) return 0;
        long used = target.doEnergyInjection(EnergyType.EU, receivingFace, voltage, 1, execute);
        if (execute) stored -= used * voltage;
        return used;
    }

    @Override
    public boolean isEnergyType(EnergyType type, Direction side, boolean emitting) {
        return type == EnergyType.EU;
    }

    @Override
    public List<EnergyType> getEnergyTypes(Direction side) {
        return List.of(EnergyType.EU);
    }

    @Override
    public long getEnergySizeInputRecommended(EnergyType type, Direction side) {
        return voltage;
    }

    @Override
    public long getEnergySizeOutputRecommended(EnergyType type, Direction side) {
        return voltage;
    }

    @Override
    public long getEnergyDemanded(EnergyType type, Direction side, long size) {
        return type == EnergyType.EU && size == voltage && stored == 0 ? 1 : 0;
    }

    @Override
    public long getEnergyOffered(EnergyType type, Direction side, long size) {
        return type == EnergyType.EU && size == voltage && stored == voltage ? 1 : 0;
    }

    @Override
    public long doInject(EnergyType type, Direction side, long size, long amount, boolean execute) {
        long accepted = Math.min(amount, getEnergyDemanded(type, side, size));
        if (execute) stored += accepted * size;
        return accepted;
    }

    @Override
    public long doExtract(EnergyType type, Direction side, long size, long amount, boolean execute) {
        long extracted = Math.min(amount, getEnergyOffered(type, side, size));
        if (execute) stored -= extracted * size;
        return extracted;
    }
}
