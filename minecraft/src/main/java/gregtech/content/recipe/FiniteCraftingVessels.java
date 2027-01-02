package gregtech.content.recipe;

import gregtech.bridge.stack.StackCompat;
import gregtech.content.tool.WoodenBucketCatalog;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.fluid.GTFluidHandlerItem;
import gregtech.engine.fluid.PortableFluidContainerSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Native examples for fluid-content ingredients, never for recipes consuming the vessel itself. */
final class FiniteCraftingVessels {
    private record CacheKey(int amount, List<Fluid> fluids) {}

    private static volatile List<Item> cachedEmptyVessels;
    // Cached templates are shared internally and must only be exposed to callers via copyAll().
    private static final Map<CacheKey, List<ItemStack>> EXAMPLES_CACHE = new ConcurrentHashMap<>();

    private FiniteCraftingVessels() {}

    static void clearCache() {
        cachedEmptyVessels = null;
        EXAMPLES_CACHE.clear();
    }

    static List<ItemStack> examples(Fluid... fluids) {
        return examples(1000, fluids);
    }

    static List<ItemStack> examples(int amount, Fluid... fluids) {
        return examples(amount, emptyVessels(), fluids);
    }

    static List<ItemStack> examples(int amount, List<Item> empty, Fluid... fluids) {
        // Only cache when using the full cached empty-vessel list (GT vessels registered), so
        // early bucket-only calls and custom test lists cannot freeze or alias EXAMPLES_CACHE.
        boolean cacheable = empty == cachedEmptyVessels && empty.size() > 1;
        return examples(amount, empty, cacheable, StackCompat::fluidHandler, StackCompat::fluidContained, fluids);
    }

    static List<ItemStack> examples(
            int amount,
            List<Item> empty,
            boolean cacheable,
            Function<ItemStack, GTFluidHandlerItem> handlerLookup,
            Function<ItemStack, FluidAmount> containedLookup,
            Fluid... fluids) {
        var validFluids = new ArrayList<Fluid>(fluids.length);
        for (var fluid : fluids) {
            if (fluid != null && fluid != Fluids.EMPTY) validFluids.add(fluid);
        }
        var key = new CacheKey(amount, List.copyOf(validFluids));
        if (cacheable) {
            var cached = EXAMPLES_CACHE.get(key);
            if (cached != null) return copyAll(cached);
        }

        var result = new ArrayList<ItemStack>();
        for (var fluid : validFluids) {
            var required = FluidAmount.of(fluid, amount);
            for (var vesselItem : empty) {
                var handler = handlerLookup.apply(new ItemStack(vesselItem));
                if (handler == null || handler.fill(required, GTFluidHandler.FluidAction.EXECUTE) != amount) continue;
                var filled = handler.getContainer().copy();
                var before = containedLookup.apply(filled);
                // Wooden buckets canonicalize some families; never advertise a different fluid.
                if (!sameFluid(before, required) || before.amount() != amount) continue;
                var drained = handler.drain(required, GTFluidHandler.FluidAction.EXECUTE);
                var after = containedLookup.apply(handler.getContainer());
                if (!sameFluid(drained, required)
                        || drained.amount() != amount
                        || before.amount() - after.amount() != amount) continue;
                if (result.stream().noneMatch(existing -> StackCompat.sameItem(existing, filled))) result.add(filled);
            }
        }
        if (result.isEmpty()) throw new IllegalStateException("No finite crafting vessel for requested fluids");
        var templates = List.copyOf(result);
        if (cacheable) {
            EXAMPLES_CACHE.put(key, templates);
        }
        return copyAll(templates);
    }

    private static List<Item> emptyVessels() {
        var cached = cachedEmptyVessels;
        if (cached != null) return cached;
        var empty = new ArrayList<Item>();
        // Keep the familiar tin cell first, then include every native vessel that really fits.
        add(empty, "fluid_cell_tin");
        for (var spec : PortableFluidContainerSpec.values())
            if (spec != PortableFluidContainerSpec.CELL_TIN) add(empty, "fluid_" + spec.id());
        for (var band : WoodenBucketCatalog.BANDS)
            add(empty, WoodenBucketCatalog.itemId(band, WoodenBucketCatalog.empty()));
        empty.add(Items.BUCKET);
        var built = List.copyOf(empty);
        // Only cache once GT vessels are registered so early unit tests do not freeze a bucket-only list.
        if (built.size() > 1) cachedEmptyVessels = built;
        return built;
    }

    private static List<ItemStack> copyAll(List<ItemStack> templates) {
        var copies = new ArrayList<ItemStack>(templates.size());
        for (var template : templates) copies.add(template.copy());
        return List.copyOf(copies);
    }

    private static boolean sameFluid(FluidAmount first, FluidAmount second) {
        return StackCompat.sameFluid(first, second);
    }

    private static void add(List<Item> items, String path) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        if (item != Items.AIR) items.add(item);
    }
}
