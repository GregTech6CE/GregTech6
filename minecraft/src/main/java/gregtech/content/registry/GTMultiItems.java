package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.content.item.MultiBehaviorItem;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

/**
 * GT6 MultiItem categories (random tools, bottles, food, bumblebees) registered as
 * display items — behaviors (food stats, bee genetics) arrive with their systems.
 * Data comes from {@link GTMultiItemsGen} (transpiled from the GT6 sources).
 */
public final class GTMultiItems {
    private static final Map<String, RegisteredItem<Item>> BY_ID = new LinkedHashMap<>();

    /**
     * GT6's {@code TD.Creative.HIDDEN} on the used and broken lighter variants
     * ({@code MultiItemRandomTools}); the empty and full variants stay in the creative tab.
     */
    private static final Set<String> CREATIVE_HIDDEN =
            Set.of("match_box", "lighter", "shiny_lighter", "plastic_lighter", "plastic_lighter_broken");

    private GTMultiItems() {}

    public static Collection<RegisteredItem<Item>> all() {
        return BY_ID.values();
    }

    /** Whether GT6 hides this multi-item from its creative entries. */
    public static boolean creativeHidden(ResourceLocation id) {
        return CREATIVE_HIDDEN.contains(id.getPath());
    }

    public static void register(ContentRegistrar registrar) {
        if (!BY_ID.isEmpty()) throw new IllegalStateException("Multi items registered twice");
        String[] entries = GTMultiItemsGen.ENTRIES;
        for (int i = 0; i + 3 < entries.length; i += 4) {
            String id = entries[i];
            String name = entries[i + 1];
            String category = entries[i + 2];
            final Item.Properties props = new Item.Properties().stacksTo(64);
            switch (id) {
                case "empty_wax_pill",
                        "peppermint",
                        "blue_pill",
                        "red_pill",
                        "antidote",
                        "cure_all",
                        "canned_air",
                        "canned_hot_air",
                        "canned_space_air" -> props.food(gregtech.platform.Mc.foodProperties(0, 0, true));
                case "honey_comb", "water_comb", "jungle_comb", "shroomy_comb", "royal_comb" ->
                    props.food(gregtech.platform.Mc.foodProperties(1, 0.1f, false));
            }
            BY_ID.put(id, registrar.item(REGISTRY_NAMESPACE, id, () -> create(id, name, category, props)));
        }
        registerWoodenBuckets(registrar);
        // GT6's Dusty Guide Book (MultiItemBooks, addItem 32765) opens the gt.books table. The port
        // registers it by hand: it is the only MultiItemBooks entry the loot chain needs, and
        // transpile_gt6_multiitems.py has a HAND_REGISTERED set so a later "books" category never
        // emits this id twice. Its assets come from tools/generate_guide_book_assets.py.
        BY_ID.put(
                "dusty_guide_book",
                registrar.item(
                        REGISTRY_NAMESPACE,
                        "dusty_guide_book",
                        () -> new gregtech.content.loot.LootBagItem(new Item.Properties().stacksTo(64), "gt.books")));
        // GT6's Loot Bottle (MultiItemBottles "Clouded Bottle", addItem 32761) opens gt.bottles —
        // the last GT table the port had deferred; assets from tools/generate_loot_bottle_assets.py.
        BY_ID.put(
                "loot_bottle",
                registrar.item(
                        REGISTRY_NAMESPACE,
                        "loot_bottle",
                        () -> new gregtech.content.loot.LootBagItem(new Item.Properties().stacksTo(64), "gt.bottles")));
    }

    private static Item create(String id, String name, String category, Item.Properties props) {
        if (gregtech.content.storage.SafeLockRules.isKey(id)) return new gregtech.content.item.GTDungeonKeyItem(props);
        if ("cans".equals(category)) return new gregtech.content.item.AirCanItem(name, props);
        if (id.equals("geiger_counter")) return new gregtech.content.item.GeigerCounterItem();
        // Common fluid bottles and the two bottled medicines.
        String bottleFluid = gregtech.content.food.GTBottles.fluidKeyOf(id);
        if (bottleFluid != null)
            return new gregtech.content.item.BottleItem(
                    bottleFluid, gregtech.content.food.GTBottles.amountOf(id), props);
        return switch (id) {
            case "portable_scanner", "portable_cropnalyzer", "debug_scanner" ->
                new gregtech.content.item.ScannerItem(name, gregtech.engine.tool.ScannerEnergyRules.forItem(id), props);
            case "radaway" -> new gregtech.content.item.RadawayItem();
            // The four GT6 loot bags: right-click a block to open them and get GT's own loot
            // tables (MultiItemRandomTools, Behavior_Drop_Loot).
            case "bagged_sapling" -> new gregtech.content.loot.LootBagItem(props, "gt.saplings");
            case "seed_pouch" -> new gregtech.content.loot.LootBagItem(props, "gt.seeds");
            case "gem_pouch" -> new gregtech.content.loot.LootBagItem(props, "gt.flawless", "gt.gems", "gt.gems");
            case "loot_pouch" -> new gregtech.content.loot.LootBagItem(props, "gt.misc");
            default -> new MultiBehaviorItem(name, props);
        };
    }

    private static void registerWoodenBuckets(ContentRegistrar registrar) {
        for (var band : gregtech.content.tool.WoodenBucketCatalog.BANDS)
            for (var content : gregtech.content.tool.WoodenBucketCatalog.CONTENTS) {
                String id = gregtech.content.tool.WoodenBucketCatalog.itemId(band, content);
                BY_ID.put(
                        id,
                        registrar.item(
                                REGISTRY_NAMESPACE,
                                id,
                                () -> new gregtech.content.item.WoodenBucketItem(band, content)));
            }
    }
}
