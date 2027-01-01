package gregtech.content.logistics;

import gregtech.bridge.capability.BlockCapabilities;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The fluid half of GT6's import/export, storage and defragmentation passes. */
public final class LogisticsFluidRouter {
    private record Endpoint(BlockPos targetPos, GTFluidHandler handler, FluidAmount filter) {}

    private LogisticsFluidRouter() {}

    /** Collect only loaded, externally facing fluid capabilities; no block entity is retained by the network. */
    public static Session collect(Level level, LogisticsNetwork.Snapshot network) {
        List<List<Endpoint>> imports = ranks();
        List<List<Endpoint>> exports = ranks();
        List<List<Endpoint>> storages = ranks();
        if (level.isClientSide || network == null || network.size() == 0)
            return new Session(imports, exports, storages);

        for (BlockPos hostPos : network.positions()) {
            if (!level.hasChunkAt(hostPos)) continue;
            var hostEntity = level.getBlockEntity(hostPos);
            // GT6's Logistics Tank is a storage tile in the network itself. It has no bus cover:
            // a never-filled tank is Generic; once a fluid type is learned it is Semi-Filtered,
            // including after the last unit is withdrawn.
            if (hostEntity instanceof LogisticsStorageHost direct) {
                int priority = direct.fluidStoragePriority();
                if (priority >= 1 && priority <= 3) {
                    GTFluidHandler handler = BlockCapabilities.fluidHandler(hostEntity, null);
                    if (handler != null) {
                        var fluid = direct.fluidStorageFilter();
                        FluidAmount filter = fluid == null ? FluidAmount.EMPTY : FluidAmount.of(fluid, 1);
                        storages.get(priority - 1).add(new Endpoint(hostPos.immutable(), handler, filter));
                    }
                }
            }
            if (!(hostEntity instanceof LogisticsCoverHost host)) continue;
            if (hostEntity instanceof gregtech.content.cover.PanelCoverHost panels
                    && panels.panels().stopped()) continue;
            for (Direction face : Direction.values()) {
                ItemStack cover = host.logisticsCovers().active(face);
                LogisticsCoverType type = LogisticsCoverType.of(cover);
                if (type == null
                        || !type.routesFluids()
                        || (type.role() != LogisticsCoverType.Role.IMPORT
                                && type.role() != LogisticsCoverType.Role.EXPORT
                                && type.role() != LogisticsCoverType.Role.STORAGE)) continue;

                FluidAmount filter = type.filtered()
                        ? LogisticsCoverInteraction.fluidFilter(cover, level.registryAccess())
                        : FluidAmount.EMPTY;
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
                GTFluidHandler handler = BlockCapabilities.fluidHandler(target, face.getOpposite());
                if (handler == null) continue;

                int rank = type.effectivePriority(LogisticsCoverInteraction.value(cover)) - 1;
                Endpoint endpoint = new Endpoint(targetPos.immutable(), handler, filter);
                (switch (type.role()) {
                            case IMPORT -> imports;
                            case EXPORT -> exports;
                            case STORAGE -> storages;
                            default ->
                                throw new IllegalStateException("Unsupported fluid logistics role " + type.role());
                        })
                        .get(rank)
                        .add(endpoint);
            }
        }
        return new Session(imports, exports, storages);
    }

    private static List<List<Endpoint>> ranks() {
        return List.of(new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
    }

    /** One successful pair at most, matching one GT6 logic-cycle operation. Ranks: Generic=0, Semi=1, Filtered=2. */
    public static final class Session {
        private final List<List<Endpoint>> imports;
        private final List<List<Endpoint>> exports;
        private final List<List<Endpoint>> storages;

        private Session(List<List<Endpoint>> imports, List<List<Endpoint>> exports, List<List<Endpoint>> storages) {
            this.imports = imports;
            this.exports = exports;
            this.storages = storages;
        }

        public int tryRankPair(int exportRank, int importRank, int conversion) {
            return tryPair(
                    LogisticsCoverType.Role.IMPORT, importRank, LogisticsCoverType.Role.EXPORT, exportRank, conversion);
        }

        public int tryPair(
                LogisticsCoverType.Role sourceRole,
                int sourceRank,
                LogisticsCoverType.Role destinationRole,
                int destinationRank,
                int conversion) {
            if (conversion <= 0 || destinationRank < 0 || destinationRank >= 3 || sourceRank < 0 || sourceRank >= 3)
                return 0;
            int limit = (int) Math.min(Integer.MAX_VALUE, 16_000L * conversion);
            // GT6's moveFluids(list,list) walks imports first and stops on the first transfer.
            List<Endpoint> sources =
                    (sourceRole == LogisticsCoverType.Role.IMPORT ? imports : storages).get(sourceRank);
            List<Endpoint> destinations =
                    (destinationRole == LogisticsCoverType.Role.EXPORT ? exports : storages).get(destinationRank);
            for (Endpoint source : sources)
                for (Endpoint destination : destinations) {
                    if (source.targetPos.equals(destination.targetPos)) continue;
                    int moved = movePair(source, destination, limit);
                    if (moved > 0) return moved;
                }
            return 0;
        }
    }

    private static int movePair(Endpoint source, Endpoint destination, int limit) {
        if (!source.filter.isEmpty()
                && !destination.filter.isEmpty()
                && source.filter.fluid() != destination.filter.fluid()) return 0;

        // A fluid handler may expose several tanks. Asking it to drain the tank's full FluidAmount
        // preserves metadata through both sides, while the GT6 filters compare fluid identity only.
        for (int tank = 0; tank < source.handler.getTanks(); tank++) {
            FluidAmount candidate = source.handler.getFluidInTank(tank);
            if (candidate.isEmpty() || !matches(source.filter, candidate) || !matches(destination.filter, candidate))
                continue;
            FluidAmount request = candidate.withAmount(limit);
            FluidAmount available = source.handler.drain(request, GTFluidHandler.FluidAction.SIMULATE);
            if (available.isEmpty() || !matches(source.filter, available) || !matches(destination.filter, available))
                continue;
            if (available.amount() > limit) available = available.withAmount(limit);
            int accepted = destination.handler.fill(available, GTFluidHandler.FluidAction.SIMULATE);
            if (accepted <= 0) continue;

            FluidAmount extraction = available.withAmount(Math.min(accepted, available.amountInt()));
            FluidAmount drained = source.handler.drain(extraction, GTFluidHandler.FluidAction.EXECUTE);
            if (drained.isEmpty()) continue;
            if (!matches(source.filter, drained) || !matches(destination.filter, drained)) {
                source.handler.fill(drained, GTFluidHandler.FluidAction.EXECUTE);
                continue;
            }
            // Recheck after the real drain in case the destination changed since simulation.
            // Try to return any remainder; a rejected return is not buffered here.
            int moved = destination.handler.fill(drained, GTFluidHandler.FluidAction.EXECUTE);
            moved = Math.max(0, Math.min(moved, drained.amountInt()));
            if (moved < drained.amountInt()) {
                source.handler.fill(drained.minus(moved), GTFluidHandler.FluidAction.EXECUTE);
            }
            if (moved > 0) return moved;
        }
        return 0;
    }

    private static boolean matches(FluidAmount filter, FluidAmount candidate) {
        return filter.isEmpty() || filter.fluid() == candidate.fluid();
    }
}
