package gregtech.bootstrap.content;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import com.mojang.logging.LogUtils;
import gregtech.bridge.registry.DeferredRegistry;
import gregtech.bridge.registry.FluidTypeBridge;
import gregtech.bridge.registry.GTFlowingFluid;
import gregtech.content.block.GTWorldFluidBlock;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.fluid.FluidDefinitions;
import gregtech.content.item.FluidDisplayItem;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.registry.GTFluidItems;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTGasFluid;
import gregtech.content.registry.RegisteredBlock;
import gregtech.content.registry.RegisteredItem;
import gregtech.engine.fluid.FluidPhysicalProperties;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.slf4j.Logger;

/**
 * Registers GT6 fluids, world fluid blocks, and fluid display items.
 * Definitions are prepared by {@link FluidDefinitions}.
 */
public final class FluidBootstrap {
    private static final Logger LOGGER = LogUtils.getLogger();

    /**
     * Fluids that also exist as world blocks. GT6's fluid springs ({@code WorldgenFluidSpring},
     * Loader_Worldgen) place oil and natural gas into the world, so those need a
     * {@link LiquidBlock}.
     */
    private static final Set<String> WORLD_FLUID_PATHS = Set.copyOf(FluidDefinitions.worldFluidPaths());

    private FluidBootstrap() {}

    /** Both the block and the fluid reference each other, so both sides stay lazy. */
    private static GTFlowingFluid.Properties properties(
            FluidTypeBridge.RegisteredType type,
            String field,
            AtomicReference<RegisteredBlock<? extends LiquidBlock>> blockRef) {
        GTFlowingFluid.Properties properties = GTFlowingFluid.Properties.of(
                type,
                () -> GTFluids.still(field).get(),
                () -> GTFluids.flowing(field).get());
        if (blockRef.get() != null) properties.block(() -> blockRef.get().get());
        return properties;
    }

    public static void register(ContentRegistrar registrar) {
        FluidDefinitions.prepare();

        Set<String> seenPaths = new HashSet<>();
        Set<String> seenItemPaths = new HashSet<>();
        int count = 0;
        for (var entry : RegisteredFluids.all().entrySet()) {
            String field = entry.getKey();
            RegisteredFluids.FluidEntry flEntry = entry.getValue();

            if (flEntry.usesVanillaFluid()) {
                String displayPath = RegisteredFluids.sanitizePath(flEntry.registryName());
                if (seenItemPaths.add("fluid_item_" + displayPath)) {
                    GTFluidItems.registerEntry(registrar.item(
                            REGISTRY_NAMESPACE,
                            "fluid_item_" + displayPath,
                            () -> new FluidDisplayItem(flEntry, new Item.Properties())));
                }
                continue;
            }

            String path = GTFluids.sanitizePath(flEntry.registryName());
            String itemPath = RegisteredFluids.sanitizePath(flEntry.registryName());
            String namespace = GTFluids.namespace(flEntry);

            if (!seenPaths.add(path)) {
                LOGGER.warn("Skipping duplicate fluid path '{}' from field '{}'", path, field);
                continue;
            }
            if (!seenItemPaths.add("fluid_item_" + itemPath)) {
                LOGGER.warn("Skipping duplicate fluid item path 'fluid_item_{}' from field '{}'", itemPath, field);
                continue;
            }

            // FluidType
            FluidTypeBridge.RegisteredType typeEntry = FluidTypeBridge.register(namespace, path, flEntry);

            // Negative density is the original's densityDir = -1: these fluids rise instead of
            // falling. Air itself is density 0, so nothing neutrally buoyant is included.
            boolean lighterThanAir = FluidPhysicalProperties.density(flEntry) < 0;

            // World block for the spring fluids (created first: the fluid references it).
            final AtomicReference<DeferredRegistry.Entry<Fluid, ? extends Fluid>> stillRef = new AtomicReference<>();
            final AtomicReference<RegisteredBlock<? extends LiquidBlock>> blockRef = new AtomicReference<>();
            if (WORLD_FLUID_PATHS.contains(path)) {
                // The spring blocks use vanilla water's block properties: replaceable, no
                // collision, no loot and no random ticks. GTWorldFluidBlock is a LiquidBlock that
                // accepts a supplier of the still fluid.
                blockRef.set(registrar.blockWithoutItem(
                        REGISTRY_NAMESPACE,
                        path,
                        () -> new GTWorldFluidBlock(
                                () -> (FlowingFluid) stillRef.get().get(),
                                BlockBehaviour.Properties.of()
                                        .mapColor(MapColor.WATER)
                                        .replaceable()
                                        .noCollission()
                                        .strength(100.0F)
                                        .pushReaction(PushReaction.DESTROY)
                                        .noLootTable()
                                        .liquid()
                                        .sound(SoundType.EMPTY))));
            }

            // Still fluid
            DeferredRegistry.Entry<Fluid, FlowingFluid> stillEntry = GTFluids.fluids(namespace)
                    .register(
                            path,
                            () -> lighterThanAir
                                    ? new GTGasFluid.Source(properties(typeEntry, field, blockRef))
                                    : GTFlowingFluid.plainSource(properties(typeEntry, field, blockRef)));
            stillRef.set(stillEntry);

            // Flowing fluid
            DeferredRegistry.Entry<Fluid, FlowingFluid> flowingEntry = GTFluids.fluids(namespace)
                    .register(
                            path + "_flowing",
                            () -> lighterThanAir
                                    ? new GTGasFluid.Flowing(properties(typeEntry, field, blockRef))
                                    : GTFlowingFluid.plainFlowing(properties(typeEntry, field, blockRef)));

            GTFluids.bindFluid(
                    field, stillEntry, flowingEntry, ResourceLocation.fromNamespaceAndPath(namespace, path), flEntry);

            // Fluid item
            RegisteredItem<FluidDisplayItem> itemRO = registrar.item(
                    namespace, "fluid_item_" + itemPath, () -> new FluidDisplayItem(flEntry, new Item.Properties()));
            GTFluidItems.registerEntry(itemRO);

            count++;
        }

        LOGGER.info("Registered {} GT6 fluids", count);
        // Generic carrier for fluids without a dedicated item (vanilla and third-party alike). It
        // stays out of the field/fluid lookup maps so getFirst() keeps returning a real fluid item.
        var genericItem = registrar.item(
                REGISTRY_NAMESPACE,
                "fluid_display",
                () -> new FluidDisplayItem(new RegisteredFluids.FluidEntry("fluid_display"), new Item.Properties()));
        GTFluidItems.registerGeneric(genericItem);
        RegisteredFluids.closeDefinitions();
    }
}
