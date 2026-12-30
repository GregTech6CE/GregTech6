package gregtech.engine.multiblock;

import gregtech.api.energy.EnergyType;
import gregtech.api.machine.MachineFace;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.GTItemHandler;
import java.util.*;

/** Controllers retain storage; formed parts expose only the role assigned by their definition. */
public interface MultiblockPortOwner extends StructureController {
    boolean isStructureOk();

    default GTItemHandler portItems(MultiblockLayout.Role role) {
        return null;
    }

    GTFluidHandler portFluids(MultiblockLayout.Role role);
    /** Port side is relative to the controller; it need not share the controller block's IO faces. */
    default GTItemHandler portItems(MultiblockLayout.Role role, MachineFace face) {
        return portItems(role);
    }

    default GTFluidHandler portFluids(MultiblockLayout.Role role, MachineFace face) {
        return portFluids(role);
    }
    /** One physical tank in the same index space as portFluids; null means it cannot be addressed separately. */
    default GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank) {
        var handler = portFluids(role);
        return tank == 0 && handler != null && handler.declaredTanks() == 1 ? handler : null;
    }

    default GTFluidHandler portFluidTank(MultiblockLayout.Role role, int tank, MachineFace face) {
        return portFluidTank(role, tank);
    }

    default Collection<EnergyType> portEnergyTypes(MultiblockLayout.Role role) {
        return List.of();
    }
    /** Separate from emitting so a bidirectional role can use the same energy type both ways. */
    default boolean acceptsPortEnergy(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyTypes(role).contains(type) && !emitsPortEnergy(role, type);
    }

    default boolean emitsPortEnergy(MultiblockLayout.Role role, EnergyType type) {
        return false;
    }

    default long portEnergyOutputSize(MultiblockLayout.Role role, EnergyType type) {
        return 0;
    }

    default long portEnergyInputRecommended(MultiblockLayout.Role role, EnergyType type) {
        return 512;
    }

    default long portEnergyInputMin(MultiblockLayout.Role role, EnergyType type) {
        return Math.max(1, portEnergyInputRecommended(role, type) / 2);
    }

    default long portEnergyInputMax(MultiblockLayout.Role role, EnergyType type) {
        return portEnergyInputRecommended(role, type) * 2;
    }

    default long portEnergyStored(MultiblockLayout.Role role, EnergyType type) {
        return 0;
    }

    default long portEnergyCapacity(MultiblockLayout.Role role, EnergyType type) {
        return 0;
    }

    default long portEnergyDemanded(MultiblockLayout.Role role, EnergyType type, long size) {
        return size > 0 ? Math.max(0, portEnergyCapacity(role, type) - portEnergyStored(role, type)) / size : 0;
    }

    default long injectPortEnergy(
            MultiblockLayout.Role role, EnergyType type, long size, long amount, boolean execute) {
        return 0;
    }

    default long injectPortEnergy(
            MultiblockLayout.Role role, EnergyType type, MachineFace face, long size, long amount, boolean execute) {
        return injectPortEnergy(role, type, size, amount, execute);
    }
}
