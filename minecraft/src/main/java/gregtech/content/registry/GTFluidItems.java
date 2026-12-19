package gregtech.content.registry;

import gregtech.content.data.RegisteredFluids;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/** Shared fluid display item catalog across both loader registration paths. */
public final class GTFluidItems {
    private static final java.util.List<RegisteredItem<? extends Item>> ALL_ENTRIES = new java.util.ArrayList<>();

    private GTFluidItems() {}

    public static void registerEntry(RegisteredItem<? extends Item> ro) {
        ALL_ENTRIES.add(ro);
    }

    /** Every fluid display item, built-in and addon namespace alike. */
    public static java.util.Collection<RegisteredItem<? extends Item>> allEntries() {
        return java.util.List.copyOf(ALL_ENTRIES);
    }

    private static RegisteredItem<? extends Item> GENERIC;

    /**
     * Registers the version-independent carrier that displays fluids without a dedicated item.
     * It is an entry like any other, so model and tint packs pick it up automatically.
     */
    public static void registerGeneric(RegisteredItem<? extends Item> ro) {
        GENERIC = ro;
        registerEntry(ro);
    }

    /** @return the generic carrier, or {@code null} before registration */
    @org.jetbrains.annotations.Nullable
    public static Item generic() {
        return GENERIC != null && GENERIC.isPresent() ? GENERIC.get() : null;
    }

    @org.jetbrains.annotations.Nullable
    public static Item get(String field) {
        var entry = RegisteredFluids.get(field);
        if (entry == null) return null;
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(
                GTFluids.namespace(entry), "fluid_item_" + RegisteredFluids.sanitizePath(entry.registryName())));
        return item == Items.AIR ? null : item;
    }
}
