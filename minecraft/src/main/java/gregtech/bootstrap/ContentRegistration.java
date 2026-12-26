package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.content.BlockBootstrap;
import gregtech.content.registry.ContentRegistrar;
import gregtech.content.transport.pipe.item.ItemPipeDefinitions;
import org.slf4j.Logger;

/**
 * The single ordering of GT6's shared content families.
 *
 * <p>{@link GregTechBootstrap} queues these families before attaching the deferred registers.
 * Platform-only families join the same order through {@link PlatformContent}.
 *
 * <p>The order encodes the dependencies the families have on each other: materials and prefixes are
 * ready before this runs; block items exist before block entities, menus and capabilities are built;
 * creative tabs are assembled after every item and block; recipes and addons run after the platform
 * has submitted the registries.
 */
public final class ContentRegistration {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** Platform-only families, inserted between the shared families of the matching phase. */
    public interface PlatformContent {
        /** Queued after the common world blocks. */
        default void blocks(ContentRegistrar registrar) {}

        /** Queued after the typed block families. */
        default void remainingBlocks(ContentRegistrar registrar) {}
    }

    private static final PlatformContent NO_PLATFORM_CONTENT = new PlatformContent() {};

    private ContentRegistration() {}

    public static void bootstrap(ContentRegistrar registrar) {
        bootstrap(registrar, NO_PLATFORM_CONTENT);
    }

    public static void bootstrap(ContentRegistrar registrar, PlatformContent platform) {
        gregtech.engine.material.GTMaterialRegistry.requireReady("CONTENT: register items");
        registerItems(registrar);
        registerBlocks(registrar, platform);
        registerMachines(registrar);
        gregtech.content.registry.GTRemainingIconBlocks.initialize(registrar);
        platform.remainingBlocks(registrar);
        gregtech.content.registry.GTMultiblocks.registerAddonParts(registrar);
        gregtech.content.registry.GTMenuTypes.registerAll();
        registerCreativeTabs(registrar);
    }

    private static void registerItems(ContentRegistrar registrar) {
        // Fuel rods also queue the radiation suit items they share a material family with.
        gregtech.content.registry.GTFuelRods.register(registrar);
        gregtech.content.book.GTBooks.register(registrar);
        int materialItems = gregtech.content.registry.GTItems.registerAll(registrar);
        gregtech.content.registry.GTTechnological.register(registrar);
        gregtech.content.registry.GTMultiItems.register(registrar);
        gregtech.content.registry.GTDungeonKeys.registerAll();
        gregtech.content.registry.GTToolItems.register(registrar);
        gregtech.content.registry.GTElectricItems.register(registrar);
        LOGGER.info(
                "Queued {} material items, {} technological, {} multi-items, {} tool items",
                materialItems,
                gregtech.content.registry.GTTechnological.all().size(),
                gregtech.content.registry.GTMultiItems.all().size(),
                gregtech.content.registry.GTToolItems.all().size());
    }

    private static void registerBlocks(ContentRegistrar registrar, PlatformContent platform) {
        BlockBootstrap.register(registrar);
        gregtech.content.registry.SharedDecorBlocks.initialize(registrar);
        gregtech.content.registry.GTWoods.registerAll(registrar);
        gregtech.content.registry.GTTreeHoles.registerAll(registrar);
        gregtech.content.registry.GTFluidSprings.initialize(registrar);
        gregtech.content.registry.GTConstructionBlocks.initialize(registrar);
        gregtech.content.registry.GTBars.initialize(registrar);
        gregtech.content.registry.GTSpikes.initialize(registrar);
        gregtech.content.registry.GTMaterialPiles.initialize(registrar);
        gregtech.content.registry.GTBookShelves.initialize(registrar);
        gregtech.content.registry.GTSandwich.initialize(registrar);
        gregtech.content.registry.GTDungeonBlocks.registerAll(registrar);
        gregtech.content.registry.GTLongDistance.initialize(registrar);
        gregtech.content.registry.GTTrackBlocks.registerAll(registrar);
        gregtech.content.registry.GTLootChests.registerAll(registrar);

        platform.blocks(registrar);
        gregtech.content.registry.GTSpecialOreBlocks.registerAll(registrar);
        gregtech.content.registry.SpecialOreBlocks.bind(gregtech.content.registry.GTSpecialOreBlocks::all);
        gregtech.content.registry.GTPlants.registerAll(registrar);
        gregtech.content.registry.GTBlackSands.initialize(registrar);
        gregtech.content.registry.GTGrassSoils.initialize(registrar);
        gregtech.content.registry.GTPanels.initialize(registrar);

        gregtech.content.registry.GTSafes.initialize(registrar);
        gregtech.content.registry.GTCraftingTables.initialize(registrar);
        gregtech.content.registry.GTStorageContainers.initialize(registrar);
        gregtech.content.registry.GTRelaysFilters.initialize(registrar);
        gregtech.content.registry.GTManualStations.initialize(registrar);
        gregtech.content.registry.GTMetalChests.initialize(registrar);
        gregtech.content.registry.GTBumbleBlocks.initialize(registrar);
        gregtech.content.registry.GTSurfaceBlocks.initialize(registrar);
    }

    private static void registerMachines(ContentRegistrar registrar) {
        gregtech.content.registry.GTWires.registerAll(registrar);
        gregtech.content.registry.GTSignalWires.register(registrar);
        gregtech.content.registry.GTChemicalBatteries.registerAll(registrar);
        gregtech.content.registry.GTGearboxes.registerAll(registrar);
        gregtech.content.registry.GTGearboxes.bootstrap();
        gregtech.content.registry.GTEnergyNodes.registerAll(registrar);
        gregtech.content.registry.GTAxles.registerAll(registrar);
        gregtech.content.registry.GTAxles.bootstrap();
        gregtech.content.registry.GTEngines.registerAll(registrar);
        gregtech.content.registry.GTBoilers.registerAll(registrar);
        gregtech.content.registry.GTPumps.registerAll(registrar);
        gregtech.content.registry.GTPumps.bootstrap();
        gregtech.content.registry.GTMultiblocks.registerAll(registrar);
        gregtech.content.registry.GTLasers.registerAll(registrar);
        gregtech.content.registry.GTSensors.registerAll(registrar);
        ItemPipeDefinitions.register(registrar);
        gregtech.content.registry.GTToolBlocks.registerAll(registrar);
        gregtech.content.registry.AddonSensorRegistration.register(registrar);
        gregtech.content.registry.GTMassStorages.initialize(registrar);
        gregtech.content.registry.GTLogisticsWire.register(registrar);
        gregtech.content.registry.GTFluidPipes.registerAll(registrar);
        gregtech.content.registry.GTTanks.registerAll(registrar);
        gregtech.content.registry.GTBasicMachines.registerAll(registrar);
        gregtech.content.registry.GTBurningBoxes.registerAll(registrar);
        gregtech.content.registry.GTSmeltery.register(registrar);
        gregtech.content.registry.GTHoppers.register(registrar);
    }

    private static void registerCreativeTabs(ContentRegistrar registrar) {
        gregtech.content.registry.GTCreativeTabIcons.register(registrar);
        gregtech.content.registry.GTCreativeTabs.registerTabs();
    }
}
