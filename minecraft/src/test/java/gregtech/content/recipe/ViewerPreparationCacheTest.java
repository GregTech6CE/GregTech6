package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandlerItem;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for viewer preparation caches ({@link FiniteCraftingVessels} and {@link CraftingTools})
 * covering defensive copy isolation, uncacheable partial lists, cache invalidation, and vessel validation.
 */
class ViewerPreparationCacheTest {
    private static final String FLUID_KEY = "test_fluid";
    private static final String AMOUNT_KEY = "test_amount";

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @AfterEach
    void clearCaches() {
        FiniteCraftingVessels.clearCache();
        QuarterFluidCraftingIngredient.clearCache();
        CraftingTools.clearCache();
    }

    @Test
    void finiteCraftingVesselsCacheIsolatesMutatedStacksAndSkipsUncacheableLists() {
        var handlerLookups = new AtomicInteger();
        var vessels = List.of(Items.BUCKET, Items.GLASS_BOTTLE);

        // An uncacheable single-vessel call must not freeze EXAMPLES_CACHE for subsequent multi-vessel calls.
        List<ItemStack> bucketOnly = FiniteCraftingVessels.examples(
                1000,
                List.of(Items.BUCKET),
                false,
                stack -> {
                    handlerLookups.incrementAndGet();
                    return new FakeVesselHandler(stack, 1000, null, true);
                },
                ViewerPreparationCacheTest::readContained,
                Fluids.WATER);
        assertEquals(1, bucketOnly.size(), "Bucket-only lookup returns one filled vessel");
        assertEquals(1, handlerLookups.get());

        List<ItemStack> first = FiniteCraftingVessels.examples(
                1000,
                vessels,
                true,
                stack -> {
                    handlerLookups.incrementAndGet();
                    return new FakeVesselHandler(stack, 1000, null, true);
                },
                ViewerPreparationCacheTest::readContained,
                Fluids.WATER);
        assertEquals(2, first.size(), "Full vessel lookup returns every valid vessel after uncacheable call");
        assertEquals(3, handlerLookups.get(), "First cacheable call probes both vessels");

        first.get(0).setCount(9);
        List<ItemStack> second = FiniteCraftingVessels.examples(
                1000,
                vessels,
                true,
                stack -> {
                    handlerLookups.incrementAndGet();
                    return new FakeVesselHandler(stack, 1000, null, true);
                },
                ViewerPreparationCacheTest::readContained,
                Fluids.WATER);
        assertEquals(3, handlerLookups.get(), "Second cacheable call serves from EXAMPLES_CACHE without re-probing");
        assertEquals(2, second.size());
        assertEquals(1, second.get(0).getCount(), "Mutating a returned stack must not pollute cached templates");

        FiniteCraftingVessels.clearCache();
        List<ItemStack> rebuilt = FiniteCraftingVessels.examples(
                1000,
                vessels,
                true,
                stack -> {
                    handlerLookups.incrementAndGet();
                    return new FakeVesselHandler(stack, 1000, null, true);
                },
                ViewerPreparationCacheTest::readContained,
                Fluids.WATER);
        assertEquals(5, handlerLookups.get(), "clearCache invalidates EXAMPLES_CACHE and forces re-probing");
        assertEquals(2, rebuilt.size());
    }

    @Test
    void finiteCraftingVesselsRejectsMismatchedFluidOrIncompleteDrainAndDeduplicates() {
        List<ItemStack> examples = FiniteCraftingVessels.examples(
                250,
                List.of(Items.BUCKET, Items.BOWL, Items.GLASS_BOTTLE, Items.BUCKET),
                false,
                stack -> {
                    if (stack.is(Items.BOWL)) {
                        // Canonicalizes filled fluid to lava instead of requested water -> must be rejected.
                        return new FakeVesselHandler(stack, 250, Fluids.LAVA, true);
                    }
                    if (stack.is(Items.GLASS_BOTTLE)) {
                        // Refuses to drain back the full 250 mB -> must be rejected.
                        return new FakeVesselHandler(stack, 250, null, false);
                    }
                    return new FakeVesselHandler(stack, 250, null, true);
                },
                ViewerPreparationCacheTest::readContained,
                Fluids.WATER);
        assertEquals(1, examples.size(), "Only the valid vessel survives and duplicate filled stacks are collapsed");
        assertTrue(examples.get(0).is(Items.BUCKET));

        assertThrows(
                IllegalStateException.class,
                () -> FiniteCraftingVessels.examples(
                        250,
                        List.of(Items.GLASS_BOTTLE),
                        false,
                        stack -> new FakeVesselHandler(stack, 250, null, false),
                        ViewerPreparationCacheTest::readContained,
                        Fluids.WATER),
                "Missing valid vessel must throw IllegalStateException");
    }

    @Test
    void craftingToolsClearCacheAndExpandHandlesEmptyAndPlainIngredients() {
        CraftingTools.clearCache();
        assertSame(Ingredient.EMPTY, CraftingTools.expand(Ingredient.EMPTY));
        var plain = Ingredient.of(Items.IRON_INGOT);
        assertSame(plain, CraftingTools.expand(plain), "Non-tool plain ingredient passes through unchanged");

        var remaining = NonNullList.withSize(2, ItemStack.EMPTY);
        var sentinel = new ItemStack(Items.BUCKET);
        remaining.set(0, sentinel);
        CraftingTools.applyCraftingToolRemainder(remaining, 0, new ItemStack(Items.IRON_INGOT));
        assertSame(sentinel, remaining.get(0), "Non-tool slots preserve caller-managed remainders");
    }

    private static FluidAmount readContained(ItemStack stack) {
        String id = StackData.getString(stack, FLUID_KEY, "");
        int amount = StackData.getInt(stack, AMOUNT_KEY, 0);
        if (id.isEmpty() || amount <= 0) return FluidAmount.EMPTY;
        ResourceLocation parsed = ResourceLocation.tryParse(id);
        if (parsed == null) return FluidAmount.EMPTY;
        Fluid fluid = BuiltInRegistries.FLUID.get(parsed);
        return FluidAmount.of(fluid, amount);
    }

    private static final class FakeVesselHandler implements GTFluidHandlerItem {
        private final ItemStack container;
        private final int capacity;
        private final Fluid canonicalizedFluid;
        private final boolean allowDrain;

        private FakeVesselHandler(ItemStack container, int capacity, Fluid canonicalizedFluid, boolean allowDrain) {
            this.container = container.copy();
            this.capacity = capacity;
            this.canonicalizedFluid = canonicalizedFluid;
            this.allowDrain = allowDrain;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return readContained(container);
        }

        @Override
        public int getTankCapacity(int tank) {
            return capacity;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            return stack != null && !stack.isEmpty();
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            if (resource == null || resource.isEmpty() || resource.amountInt() < capacity) return 0;
            if (action.execute()) {
                Fluid stored = canonicalizedFluid != null ? canonicalizedFluid : resource.fluid();
                StackData.putString(
                        container,
                        FLUID_KEY,
                        BuiltInRegistries.FLUID.getKey(stored).toString());
                StackData.putInt(container, AMOUNT_KEY, capacity);
            }
            return capacity;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            if (!allowDrain || resource == null || resource.isEmpty()) return FluidAmount.EMPTY;
            FluidAmount current = readContained(container);
            if (!current.sameFluid(resource) || current.amount() < resource.amount()) return FluidAmount.EMPTY;
            if (action.execute()) {
                int remaining = current.amountInt() - resource.amountInt();
                if (remaining <= 0) {
                    StackData.write(container, null);
                } else {
                    StackData.putInt(container, AMOUNT_KEY, remaining);
                }
            }
            return resource;
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            FluidAmount current = readContained(container);
            if (current.isEmpty()) return FluidAmount.EMPTY;
            return drain(current.withAmount(Math.min(current.amount(), maxDrain)), action);
        }
    }
}
