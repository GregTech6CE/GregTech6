package gregtech.content.cover;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.engine.sensor.ProgressSources;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * Fallback meter for native capability contents, separate from machine on/off controls.
 * Occupied items/fluid are not the original pipe-throughput or barrel-fermentation progress.
 */
public final class CoverProgress {
    private CoverProgress() {}

    public static MachineControl control(PanelCoverHost host, Direction side) {
        // Exact source progress takes precedence over generic contents. This adapter is
        // local to covers and does not turn a passive host into a MachineControl.Provider.
        boolean exact = ProgressSources.find(host.coverOwner(), side) != null;
        var items = exact ? null : host.componentItems(side);
        var fluids = exact ? null : host.componentFluids(side);
        var energy = !exact && host.coverOwner() instanceof EnergyBlock block ? block : null;
        var types = energy == null ? List.<EnergyType>of() : energy.getEnergyCapacitorTypes(side);
        if (!exact && items == null && fluids == null && types.isEmpty()) return null;
        return new MachineControl() {
            @Override
            public boolean available() {
                return !host.coverOwner().isRemoved();
            }

            @Override
            public boolean supportsSwitch() {
                return false;
            }

            @Override
            public boolean enabled() {
                return available();
            }

            @Override
            public boolean setEnabled(boolean value) {
                return enabled();
            }

            @Override
            public boolean running() {
                return false;
            }

            @Override
            public boolean active() {
                return false;
            }

            @Override
            public long progress() {
                return read(false);
            }

            @Override
            public long progressMax() {
                return read(true);
            }

            private long read(boolean maximum) {
                if (!available()) return 0;
                if (exact) {
                    var source = ProgressSources.find(host.coverOwner(), side);
                    if (source == null) return 0;
                    return maximum ? source.maximum() : source.value();
                }
                if (!types.isEmpty()) {
                    var type = types.iterator().next();
                    return maximum ? energy.getEnergyCapacity(type, side) : energy.getEnergyStored(type, side);
                }
                long total = 0;
                if (fluids != null) {
                    for (int i = 0; i < fluids.getTanks(); i++)
                        total += maximum
                                ? fluids.getTankCapacity(i)
                                : fluids.getFluidInTank(i).amount();
                } else if (items != null) {
                    for (int i = 0; i < items.getSlots(); i++)
                        total += maximum
                                ? items.getSlotLimit(i)
                                : items.getStackInSlot(i).getCount();
                }
                return total;
            }
        };
    }
}
