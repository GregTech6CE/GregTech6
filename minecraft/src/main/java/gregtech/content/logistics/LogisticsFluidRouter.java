package gregtech.content.logistics;

import gregtech.engine.fluid.FluidEndpoint;
import gregtech.engine.fluid.FluidTransfers;
import gregtech.engine.fluid.PendingFluidTransfers.Port;
import java.util.function.BooleanSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
//?}

import java.util.ArrayList;
import java.util.List;

/** The fluid half of GT6's import/export, storage and defragmentation passes. */
public final class LogisticsFluidRouter {
    private record Endpoint(FluidEndpoint port, BooleanSupplier enabled, FluidStack filter) {
        IFluidHandler resolve() { return enabled.getAsBoolean() ? port.resolve() : null; }
        Port address() { return new Port(port.pos(), port.side()); }
    }

    private LogisticsFluidRouter() {}

    /** Collect only loaded, externally facing fluid capabilities; no block entity is retained by the network. */
    public static Session collect(Level level, LogisticsNetwork.Snapshot network) {
        List<List<Endpoint>> imports = ranks();
        List<List<Endpoint>> exports = ranks();
        List<List<Endpoint>> storages = ranks();
        if (level.isClientSide || network == null || network.size() == 0)
            return new Session(level, imports, exports, storages);

        for (BlockPos hostPos : network.positions()) {
            if (!level.hasChunkAt(hostPos)) continue;
            var hostEntity = level.getBlockEntity(hostPos);
            // GT6's Logistics Tank is a storage tile in the network itself. It has no bus cover:
            // a never-filled tank is Generic; once a fluid type is learned it is Semi-Filtered,
            // including after the last unit is withdrawn.
            if (hostEntity instanceof LogisticsStorageHost direct) {
                int priority = direct.fluidStoragePriority();
                if (priority >= 1 && priority <= 3) {
                    var handler = FluidEndpoint.capture(level, hostPos, null);
                    if (handler != null && handler.resolve() != null) {
                        var fluid = direct.fluidStorageFilter();
                        FluidStack filter = fluid == null ? FluidStack.EMPTY : new FluidStack(fluid, 1);
                        storages.get(priority - 1).add(new Endpoint(handler, () -> direct.fluidStoragePriority() == priority, filter));
                    }
                }
            }
            if (!(hostEntity instanceof LogisticsCoverHost host)) continue;
            if (hostEntity instanceof gregtech.content.cover.PanelCoverHost panels
                    && panels.panels().stopped()) continue;
            for (Direction face : Direction.values()) {
                ItemStack cover = host.logisticsCovers().get(face);
                LogisticsCoverType type = LogisticsCoverType.of(cover);
                if (type == null || !type.routesFluids()
                        || (type.role() != LogisticsCoverType.Role.IMPORT
                        && type.role() != LogisticsCoverType.Role.EXPORT
                        && type.role() != LogisticsCoverType.Role.STORAGE)) continue;

                FluidStack filter = type.filtered() ? LogisticsCoverInteraction.fluidFilter(cover, level.registryAccess()) : FluidStack.EMPTY;
                if (type.filtered() && filter.isEmpty()) continue;
                BlockPos targetPos = hostPos.relative(face);
                if (!level.hasChunkAt(targetPos)) continue;
                var target = level.getBlockEntity(targetPos);
                // A cover looking into the same logistics network is not an external endpoint.
                if (target instanceof LogisticsHost logistics && logistics.canLogistics(null)) continue;
                if (target == null) continue;
                // GT6 classifies a generic bus aimed at an item semi-filter solely as an
                // item route, even when that tile also relays a fluid capability.
                if (!type.filtered() && target instanceof LogisticsSemiFilteredItem) continue;
                var handler = FluidEndpoint.capture(level, targetPos, face.getOpposite());
                if (handler == null || handler.resolve() == null) continue;

                int rank = type.effectivePriority(LogisticsCoverInteraction.value(cover)) - 1;
                Endpoint endpoint = new Endpoint(handler, () -> {
                    if (hostEntity.isRemoved() || level.getBlockEntity(hostPos) != hostEntity
                            || hostEntity instanceof gregtech.content.cover.PanelCoverHost panels && panels.panels().stopped()) return false;
                    var current = host.logisticsCovers().get(face);
                    if (LogisticsCoverType.of(current) != type) return false;
                    return !type.filtered() || matches(filter, LogisticsCoverInteraction.fluidFilter(current, level.registryAccess()));
                }, filter.copy());
                (switch (type.role()) {
                    case IMPORT -> imports;
                    case EXPORT -> exports;
                    case STORAGE -> storages;
                    default -> throw new IllegalStateException("Unsupported fluid logistics role " + type.role());
                }).get(rank).add(endpoint);
            }
        }
        return new Session(level, imports, exports, storages);
    }

    private static List<List<Endpoint>> ranks() {
        return List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    /** One successful pair at most, matching one GT6 logic-cycle operation. Ranks: Generic=0, Semi=1, Filtered=2. */
    public static final class Session {
        private final Level level;
        private final List<List<Endpoint>> imports;
        private final List<List<Endpoint>> exports;
        private final List<List<Endpoint>> storages;

        private Session(Level level, List<List<Endpoint>> imports, List<List<Endpoint>> exports,
                        List<List<Endpoint>> storages) {
            this.level = level;
            this.imports = imports;
            this.exports = exports;
            this.storages = storages;
        }

        public int tryRankPair(int exportRank, int importRank, int conversion) {
            return tryPair(LogisticsCoverType.Role.IMPORT, importRank,
                    LogisticsCoverType.Role.EXPORT, exportRank, conversion);
        }

        public int tryPair(LogisticsCoverType.Role sourceRole, int sourceRank,
                           LogisticsCoverType.Role destinationRole, int destinationRank, int conversion) {
            if (conversion <= 0 || destinationRank < 0 || destinationRank >= 3
                    || sourceRank < 0 || sourceRank >= 3)
                return 0;
            int limit = (int) Math.min(Integer.MAX_VALUE, 16_000L * conversion);
            // GT6's moveFluids(list,list) walks imports first and stops on the first transfer.
            List<Endpoint> sources = (sourceRole == LogisticsCoverType.Role.IMPORT
                    ? imports : storages).get(sourceRank);
            List<Endpoint> destinations = (destinationRole == LogisticsCoverType.Role.EXPORT
                    ? exports : storages).get(destinationRank);
            for (Endpoint source : sources)
                for (Endpoint destination : destinations) {
                    if (source.port.pos().equals(destination.port.pos())) continue;
                    int moved = movePair(level, source, destination, limit);
                    if (moved > 0) return moved;
                }
            return 0;
        }
    }

    private static int movePair(Level level, Endpoint source, Endpoint destination, int limit) {
        if (!source.filter.isEmpty() && !destination.filter.isEmpty()
                && source.filter.getFluid() != destination.filter.getFluid()) return 0;
        return FluidTransfers.move(level, source.address(), source::resolve, destination.address(),
                destination::resolve, stack -> matches(source.filter, stack) && matches(destination.filter, stack),
                stack -> limit, limit, false);
    }

    private static boolean matches(FluidStack filter, FluidStack candidate) {
        return filter.isEmpty() || filter.getFluid() == candidate.getFluid();
    }
}
