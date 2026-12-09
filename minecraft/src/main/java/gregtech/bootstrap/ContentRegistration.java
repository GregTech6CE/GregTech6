package gregtech.bootstrap;

import com.mojang.logging.LogUtils;
import gregtech.bootstrap.content.BlockBootstrap;
import gregtech.content.registry.*;
import gregtech.content.transport.pipe.item.ItemPipeDefinitions;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.slf4j.Logger;

/**
 * The single ordering of GT6's shared content families.
 *
 * <p>Both platform entries call {@link #bootstrap(ContentRegistrar, PlatformContent)} once, in this
 * order, and submit the deferred registers they hold afterwards. Platform-only families are queued
 * through {@link PlatformContent} at the phase they belong to, so a family never has one entry point
 * per platform and the shared order never has a second copy.
 *
 * <p>The order encodes the dependencies the families have on each other: materials and prefixes are
 * ready before this runs; block items exist before block entities, menus and capabilities are built;
 * creative tabs are assembled after every item and block; recipes and addons run after the platform
 * has submitted the registries.
 */
public final class ContentRegistration {
    private static final Logger LOGGER = LogUtils.getLogger();

    /** What one family queued, and whether the platform hook invoked it. */
    public record FamilyRecord(String name, int items, int blocks, int blockEntities, boolean platform) {
        public int queued() {
            return items + blocks + blockEntities;
        }
    }

    /** Platform-only families, inserted between the shared families of the matching phase. */
    public interface PlatformContent {
        /** Queued after the shared world blocks, before the shared machine families. */
        default void blocks(ContentRegistrar registrar) {}

        /** Queued after the shared machine families, before addon structure parts. */
        default void machines(ContentRegistrar registrar) {}

        /** Family names this platform's hooks invoke; the ledger checks every platform call against it. */
        default Set<String> families() {
            return Set.of();
        }
    }

    private static final PlatformContent NO_PLATFORM_CONTENT = new PlatformContent() {};

    private static volatile List<FamilyRecord> ledger = List.of();
    private static volatile Set<String> platformFamilies = Set.of();

    private ContentRegistration() {}

    /** Families queued so far, in invocation order. Read-only; populated by {@link #bootstrap}. */
    public static List<FamilyRecord> ledger() {
        return ledger;
    }

    /** Names the current platform declared in {@link PlatformContent#families()}. */
    public static Set<String> platformFamilies() {
        return platformFamilies;
    }

    /** Runs one shared family through the ledger. */
    public static void family(ContentRegistrar registrar, String name, Consumer<ContentRegistrar> action) {
        ledger(registrar).family(name, action, false);
    }

    /** Runs one platform-hook family through the ledger and checks its declaration. */
    public static void platformFamily(ContentRegistrar registrar, String name, Consumer<ContentRegistrar> action) {
        ledger(registrar).family(name, action, true);
    }

    private static ContentLedger ledger(ContentRegistrar registrar) {
        if (registrar instanceof ContentLedger contentLedger) return contentLedger;
        throw new IllegalStateException("Content families must run through the content ledger");
    }

    public static void bootstrap(ContentRegistrar registrar) {
        bootstrap(registrar, NO_PLATFORM_CONTENT);
    }

    public static void bootstrap(ContentRegistrar registrar, PlatformContent platform) {
        ContentLedger contentLedger = new ContentLedger(registrar);
        platformFamilies = Set.copyOf(platform.families());

        registerItems(contentLedger);
        registerBlocks(contentLedger);
        platform.blocks(contentLedger);
        registerMachines(contentLedger);
        platform.machines(contentLedger);

        family(contentLedger, "GTMultiblocksAddonParts", GTMultiblocks::registerAddonParts);
        GTMenuTypes.registerAll();
        registerCreativeTabs(contentLedger);

        ledger = contentLedger.records();
        logSummary(ledger);
    }

    private static void registerItems(ContentLedger ledger) {
        // Fuel rods also queue the radiation suit items they share a material family with.
        family(ledger, "GTFuelRods", GTFuelRods::register);
        family(ledger, "GTColoredBooks", GTColoredBooks::register);
        family(ledger, "GTItems", GTItems::registerAll);
        family(ledger, "GTTechnological", GTTechnological::register);
        family(ledger, "GTMultiItems", GTMultiItems::register);
        GTDungeonKeys.bindReferences();
        family(ledger, "GTToolItems", GTToolItems::register);
        family(ledger, "GTElectricItems", GTElectricItems::register);
    }

    private static void registerBlocks(ContentLedger ledger) {
        family(ledger, "BlockBootstrap", BlockBootstrap::register);
        family(ledger, "SharedDecorBlocks", SharedDecorBlocks::initialize);
        family(ledger, "GTWoods", GTWoods::registerAll);
        family(ledger, "GTTreeHoles", GTTreeHoles::registerAll);
        family(ledger, "GTFluidSprings", GTFluidSprings::initialize);
        family(ledger, "GTConstructionBlocks", GTConstructionBlocks::initialize);
        family(ledger, "GTBars", GTBars::initialize);
        family(ledger, "GTSpikes", GTSpikes::initialize);
        family(ledger, "GTMaterialPiles", GTMaterialPiles::initialize);
        family(ledger, "GTBookShelves", GTBookShelves::initialize);
        family(ledger, "GTSandwich", GTSandwich::initialize);
        family(ledger, "GTDungeonBlocks", GTDungeonBlocks::registerAll);
        family(ledger, "GTLongDistance", GTLongDistance::initialize);
        family(ledger, "GTTrackBlocks", GTTrackBlocks::registerAll);
        family(ledger, "GTLootChests", GTLootChests::registerAll);
        family(ledger, "GTSafes", GTSafes::initialize);
        family(ledger, "GTCraftingTables", GTCraftingTables::initialize);
        family(ledger, "GTStorageContainers", GTStorageContainers::initialize);
        family(ledger, "GTRelaysFilters", GTRelaysFilters::initialize);
        family(ledger, "GTManualStations", GTManualStations::initialize);
        family(ledger, "GTMetalChests", GTMetalChests::initialize);
        family(ledger, "GTBumbleBlocks", GTBumbleBlocks::initialize);
        family(ledger, "GTSurfaceBlocks", GTSurfaceBlocks::initialize);
    }

    private static void registerMachines(ContentLedger ledger) {
        family(ledger, "GTWires", GTWires::registerAll);
        family(ledger, "GTSignalWires", GTSignalWires::register);
        family(ledger, "GTChemicalBatteries", GTChemicalBatteries::registerAll);
        family(ledger, "GTGearboxes", registrar -> {
            GTGearboxes.registerAll(registrar);
            GTGearboxes.verifyQueued();
        });
        family(ledger, "GTEnergyNodes", GTEnergyNodes::registerAll);
        family(ledger, "GTAxles", registrar -> {
            GTAxles.registerAll(registrar);
            GTAxles.verifyQueued();
        });
        family(ledger, "GTEngines", GTEngines::registerAll);
        family(ledger, "GTBoilers", GTBoilers::registerAll);
        family(ledger, "GTPumps", registrar -> {
            GTPumps.registerAll(registrar);
            GTPumps.verifyQueued();
        });
        family(ledger, "GTMultiblocks", GTMultiblocks::registerAll);
        family(ledger, "GTLasers", GTLasers::registerAll);
        family(ledger, "GTSensors", GTSensors::registerAll);
        family(ledger, "ItemPipeDefinitions", ItemPipeDefinitions::register);
        family(ledger, "GTToolBlocks", GTToolBlocks::registerAll);
        family(ledger, "AddonSensorRegistration", AddonSensorRegistration::register);
        family(ledger, "GTMassStorages", GTMassStorages::initialize);
        family(ledger, "GTLogisticsWire", GTLogisticsWire::register);
        family(ledger, "GTFluidPipes", GTFluidPipes::registerAll);
        family(ledger, "GTTanks", GTTanks::registerAll);
        family(ledger, "GTBasicMachines", GTBasicMachines::registerAll);
        family(ledger, "GTBurningBoxes", GTBurningBoxes::registerAll);
        family(ledger, "GTSmeltery", GTSmeltery::register);
        family(ledger, "GTHoppers", GTHoppers::register);
    }

    private static void registerCreativeTabs(ContentLedger ledger) {
        family(ledger, "GTCreativeTabIcons", GTCreativeTabIcons::register);
        GTCreativeTabs.registerTabs();
    }

    private static void logSummary(List<FamilyRecord> records) {
        int items = 0, blocks = 0, blockEntities = 0;
        for (FamilyRecord record : records) {
            items += record.items();
            blocks += record.blocks();
            blockEntities += record.blockEntities();
        }
        LOGGER.info(
                "Queued {} content families: {} items, {} blocks, {} block entities",
                records.size(),
                items,
                blocks,
                blockEntities);
    }

    /** Counts what each family queues and rejects calls outside a family or after the seal. */
    private static final class ContentLedger implements ContentRegistrar {
        private static final class Counts {
            private final boolean platform;
            private int items;
            private int blocks;
            private int blockEntities;

            private Counts(boolean platform) {
                this.platform = platform;
            }
        }

        private final ContentRegistrar delegate;
        private final Map<String, Counts> counts = new LinkedHashMap<>();
        private String current;

        private ContentLedger(ContentRegistrar delegate) {
            this.delegate = delegate;
        }

        private void family(String name, Consumer<ContentRegistrar> action, boolean platform) {
            if (counts.containsKey(name)) throw new IllegalStateException("Content family invoked twice: " + name);
            if (platform && !platformFamilies.contains(name))
                throw new IllegalStateException("Platform content family not declared: " + name);
            counts.put(name, new Counts(platform));
            String previous = current;
            current = name;
            try {
                action.accept(this);
            } finally {
                current = previous;
            }
        }

        private Counts current() {
            if (current == null) throw new IllegalStateException("Content queued outside a family");
            return counts.get(current);
        }

        private List<FamilyRecord> records() {
            List<FamilyRecord> records = new ArrayList<>(counts.size());
            counts.forEach((name, count) -> records.add(
                    new FamilyRecord(name, count.items, count.blocks, count.blockEntities, count.platform)));
            return List.copyOf(records);
        }

        @Override
        public void seal() {
            delegate.seal();
        }

        @Override
        public <T extends Item> RegisteredItem<T> item(String namespace, String path, Supplier<T> factory) {
            current().items++;
            return delegate.item(namespace, path, factory);
        }

        @Override
        public <T extends Item> RegisteredItem<T> blockItem(String namespace, String path, Supplier<T> factory) {
            current().items++;
            return delegate.blockItem(namespace, path, factory);
        }

        @Override
        public <T extends Block> RegisteredBlock<T> block(
                String namespace, String path, Supplier<T> factory, Function<T, ? extends Item> itemFactory) {
            Counts current = current();
            current.blocks++;
            current.items++;
            return delegate.block(namespace, path, factory, itemFactory);
        }

        @Override
        public <T extends Block> RegisteredBlock<T> blockWithoutItem(
                String namespace, String path, Supplier<T> factory) {
            current().blocks++;
            return delegate.blockWithoutItem(namespace, path, factory);
        }

        @Override
        public <T extends BlockEntity> RegisteredBlockEntity<T> blockEntity(
                String namespace, String path, Supplier<BlockEntityType<T>> factory) {
            current().blockEntities++;
            return delegate.blockEntity(namespace, path, factory);
        }
    }
}
