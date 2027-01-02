package gregtech.content.cover;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.logistics.FilterRules;
import gregtech.engine.fluid.FluidAmount;
import gregtech.testjunit.VanillaTestBootstrap;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Pure L1 unit tests for cover filter matching, configuration state transitions, detached-stack
 * cleanup, and cover utility rules without requiring {@code ServerLevel} or mod registries.
 */
final class CoverFilterRulesTest {

    private static final String LEGACY_WILDCARD_KEY = "gt.filter.wildcard";
    private static HolderLookup.Provider lookup;

    @BeforeAll
    static void bootstrapVanilla() {
        VanillaTestBootstrap.ensureBootstrapped();
        lookup = RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }

    @Test
    void itemFilterStoresOnlyItemTypeOverwritesDifferentItemAndStripsLegacyWildcard() {
        ItemStack cover = new ItemStack(Items.PAPER);
        StackData.putBoolean(cover, LEGACY_WILDCARD_KEY, true);

        ItemStack wornPickaxe = new ItemStack(Items.IRON_PICKAXE);
        wornPickaxe.setDamageValue(11);
        StackData.putInt(wornPickaxe, "custom.tag", 7);

        assertTrue(CoverUtilityBehaviors.canSetItemFilter(cover, wornPickaxe, lookup));
        assertTrue(CoverUtilityBehaviors.setItemFilter(cover, wornPickaxe, lookup));

        ItemStack stored = CoverUtilityBehaviors.itemFilter(cover, lookup);
        assertTrue(StackCompat.sameItem(stored, new ItemStack(Items.IRON_PICKAXE)));
        assertEquals(1, stored.getCount());
        assertFalse(StackData.readOrEmpty(cover).contains(LEGACY_WILDCARD_KEY));

        // Same item type with different wear and custom data is a no-op.
        ItemStack otherWearPickaxe = new ItemStack(Items.IRON_PICKAXE);
        otherWearPickaxe.setDamageValue(42);
        StackData.putInt(otherWearPickaxe, "custom.tag", 99);
        assertFalse(CoverUtilityBehaviors.canSetItemFilter(cover, otherWearPickaxe, lookup));
        assertFalse(CoverUtilityBehaviors.setItemFilter(cover, otherWearPickaxe, lookup));

        // A different item overwrites cleanly and preserves blacklist mode.
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertTrue(MachineCoverSpec.inverted(cover));

        ItemStack gold = new ItemStack(Items.GOLD_INGOT, 16);
        assertTrue(CoverUtilityBehaviors.canSetItemFilter(cover, gold, lookup));
        assertTrue(CoverUtilityBehaviors.setItemFilter(cover, gold, lookup));
        assertTrue(
                StackCompat.sameItem(CoverUtilityBehaviors.itemFilter(cover, lookup), new ItemStack(Items.GOLD_INGOT)));
        assertTrue(MachineCoverSpec.inverted(cover));

        // Empty cover or empty sample is rejected.
        assertFalse(CoverUtilityBehaviors.canSetItemFilter(ItemStack.EMPTY, gold, lookup));
        assertFalse(CoverUtilityBehaviors.setItemFilter(ItemStack.EMPTY, gold, lookup));
        assertFalse(CoverUtilityBehaviors.canSetItemFilter(cover, ItemStack.EMPTY, lookup));
        assertFalse(CoverUtilityBehaviors.setItemFilter(cover, ItemStack.EMPTY, lookup));
    }

    @Test
    void filterActionsToggleModeCleanlyAndClearSampleWhilePreservingBlacklist() {
        ItemStack cover = new ItemStack(Items.PAPER);
        assertFalse(MachineCoverSpec.inverted(cover));

        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertTrue(MachineCoverSpec.inverted(cover));
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertFalse(MachineCoverSpec.inverted(cover));
        assertFalse(StackData.hasCustomData(cover));

        // Clear removes item, fluid, and legacy wildcard keys but retains blacklist mode.
        CoverUtilityBehaviors.setItemFilter(cover, new ItemStack(Items.IRON_INGOT), lookup);
        CoverUtilityBehaviors.setFluidFilter(cover, FluidAmount.of(Fluids.WATER, 1000), lookup);
        StackData.putBoolean(cover, LEGACY_WILDCARD_KEY, true);
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);

        CoverUtilityBehaviors.FilterAction.CLEAR.apply(cover);
        assertTrue(CoverUtilityBehaviors.itemFilter(cover, lookup).isEmpty());
        assertTrue(CoverUtilityBehaviors.fluidFilter(cover, lookup).isEmpty());
        assertFalse(StackData.readOrEmpty(cover).contains(LEGACY_WILDCARD_KEY));
        assertTrue(MachineCoverSpec.inverted(cover));
    }

    @Test
    void itemFilterPermitMatrixHandlesStoppedWhitelistBlacklistAndWearInsensitivity() {
        ItemStack nonFilter = new ItemStack(Items.REDSTONE_TORCH);
        ItemStack iron = new ItemStack(Items.IRON_INGOT);
        assertTrue(CoverUtilityBehaviors.itemFilterPermits(nonFilter, true, iron, lookup));
        assertTrue(CoverUtilityBehaviors.itemFilterPermits(ItemStack.EMPTY, true, iron, lookup));

        ItemStack cover = new ItemStack(Items.PAPER);
        // Empty whitelist rejects concrete items; empty blacklist admits concrete items.
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, iron, lookup));
        assertTrue(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, ItemStack.EMPTY, lookup));
        assertTrue(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, null, lookup));

        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertTrue(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, iron, lookup));
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, ItemStack.EMPTY, lookup));
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, true, iron, lookup));

        // Return to whitelist and store IRON_PICKAXE.
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        CoverUtilityBehaviors.setItemFilter(cover, new ItemStack(Items.IRON_PICKAXE), lookup);

        ItemStack wornPickaxe = new ItemStack(Items.IRON_PICKAXE);
        wornPickaxe.setDamageValue(19);
        StackData.putString(wornPickaxe, "marker", "worn");
        ItemStack stonePickaxe = new ItemStack(Items.STONE_PICKAXE);

        assertTrue(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, wornPickaxe, lookup));
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, stonePickaxe, lookup));
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, true, wornPickaxe, lookup));

        // Flip to blacklist: worn matching pickaxe rejected, different pickaxe accepted, stopped blocks all.
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, wornPickaxe, lookup));
        assertTrue(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, false, stonePickaxe, lookup));
        assertFalse(CoverUtilityBehaviors.itemFilterPermitsConfigured(cover, true, stonePickaxe, lookup));
    }

    @Test
    void fluidFilterConfigurationAndPermitMatrixIgnoreAmountAndMetadata() {
        FluidAmount water = FluidAmount.of(Fluids.WATER, 1000);
        FluidAmount smallWater = FluidAmount.of(Fluids.WATER, 250);
        FluidAmount lava = FluidAmount.of(Fluids.LAVA, 500);

        // Non-filter covers admit any fluid even when stopped.
        assertTrue(CoverUtilityBehaviors.fluidFilterPermits(new ItemStack(Items.REDSTONE_TORCH), true, water, lookup));
        assertTrue(CoverUtilityBehaviors.fluidFilterPermits(ItemStack.EMPTY, true, lava, lookup));

        ItemStack cover = new ItemStack(Items.PAPER);
        assertFalse(CoverUtilityBehaviors.canSetFluidFilter(ItemStack.EMPTY, water, lookup));
        assertFalse(CoverUtilityBehaviors.canSetFluidFilter(cover, FluidAmount.EMPTY, lookup));
        assertFalse(CoverUtilityBehaviors.setFluidFilter(cover, FluidAmount.EMPTY, lookup));

        // Empty whitelist rejects fluids; empty blacklist accepts fluids; stopped always blocks.
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, water, lookup));
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertTrue(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, water, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, true, water, lookup));
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);

        // Store water sample: same fluid with different amount is rejected as a no-op; lava overwrites.
        assertTrue(CoverUtilityBehaviors.canSetFluidFilter(cover, water, lookup));
        assertTrue(CoverUtilityBehaviors.setFluidFilter(cover, water, lookup));
        assertFalse(CoverUtilityBehaviors.canSetFluidFilter(cover, smallWater, lookup));
        assertFalse(CoverUtilityBehaviors.setFluidFilter(cover, smallWater, lookup));

        // Fluid metadata is ignored when matching candidate fluids.
        CompoundTag taggedWaterNbt = new CompoundTag();
        taggedWaterNbt.putString("FluidName", "minecraft:water");
        taggedWaterNbt.putInt("Amount", 125);
        CompoundTag inner = new CompoundTag();
        inner.putString("marker", "extra");
        taggedWaterNbt.put("Tag", inner);
        FluidAmount taggedWater = NbtCompat.readFluid(taggedWaterNbt, lookup);
        assertEquals(Fluids.WATER, taggedWater.fluid());

        assertTrue(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, smallWater, lookup));
        assertTrue(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, taggedWater, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, lava, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, FluidAmount.EMPTY, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, null, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, true, water, lookup));

        // Blacklist inverts populated fluid match while still rejecting empty candidate and stopped state.
        CoverUtilityBehaviors.FilterAction.TOGGLE_MODE.apply(cover);
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, taggedWater, lookup));
        assertTrue(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, lava, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, FluidAmount.EMPTY, lookup));
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, true, lava, lookup));

        // Overwrite with lava.
        assertTrue(CoverUtilityBehaviors.setFluidFilter(cover, lava, lookup));
        assertEquals(
                Fluids.LAVA, CoverUtilityBehaviors.fluidFilter(cover, lookup).fluid());
        assertFalse(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, lava, lookup));
        assertTrue(CoverUtilityBehaviors.fluidFilterPermitsConfigured(cover, false, water, lookup));
    }

    @Test
    void filterRulesItemMatchesDistinguishesIgnoreDataModeFromExactDataMode() {
        ItemStack plain = new ItemStack(Items.IRON_PICKAXE, 1);
        ItemStack stackedPlain = new ItemStack(Items.IRON_PICKAXE, 3);
        ItemStack worn = new ItemStack(Items.IRON_PICKAXE, 1);
        worn.setDamageValue(5);
        ItemStack tagged = new ItemStack(Items.IRON_PICKAXE, 1);
        StackData.putInt(tagged, "k", 1);
        ItemStack other = new ItemStack(Items.STONE_PICKAXE, 1);

        assertFalse(FilterRules.itemMatches(ItemStack.EMPTY, plain, true));
        assertFalse(FilterRules.itemMatches(plain, ItemStack.EMPTY, false));

        assertTrue(FilterRules.itemMatches(plain, stackedPlain, false));
        assertTrue(FilterRules.itemMatches(plain, worn, true));
        assertFalse(FilterRules.itemMatches(plain, worn, false));
        assertTrue(FilterRules.itemMatches(plain, tagged, true));
        assertFalse(FilterRules.itemMatches(plain, tagged, false));
        assertFalse(FilterRules.itemMatches(plain, other, true));
    }

    @Test
    void detachedCoverStripsRuntimeKeysAndNormalizesCountWithoutDroppingCustomPayload() {
        assertTrue(CoverStackData.detached(ItemStack.EMPTY).isEmpty());

        ItemStack stack = new ItemStack(Items.REPEATER, 4);
        StackData.update(stack, tag -> {
            tag.putInt(ComponentCoverRuntime.VISUAL, 1);
            tag.putInt(ComponentCoverRuntime.SLOT, 3);
            tag.putBoolean("gt.cover.inverted", true);
            tag.putBoolean("gt.cover.strong", true);
            tag.putInt("gt.logistics.value", 9);
            tag.putInt(PanelCoverRuntime.VALUE, 12);
            tag.putInt(PanelCoverRuntime.STYLE, 2);
            tag.putBoolean(PanelCoverRuntime.RESET, true);
            tag.putInt(PanelCoverRuntime.COUNTDOWN, 5);
            tag.putString("custom.keep", "preserved");
        });

        ItemStack detached = CoverStackData.detached(stack);
        assertEquals(1, detached.getCount());
        assertEquals(4, stack.getCount());
        CompoundTag resultTag = StackData.readOrEmpty(detached);
        assertEquals("preserved", resultTag.getString("custom.keep"));
        assertFalse(resultTag.contains(ComponentCoverRuntime.VISUAL));
        assertFalse(resultTag.contains(ComponentCoverRuntime.SLOT));
        assertFalse(resultTag.contains("gt.cover.inverted"));
        assertFalse(resultTag.contains("gt.cover.strong"));
        assertFalse(resultTag.contains("gt.logistics.value"));
        assertFalse(resultTag.contains(PanelCoverRuntime.VALUE));
        assertFalse(resultTag.contains(PanelCoverRuntime.STYLE));
        assertFalse(resultTag.contains(PanelCoverRuntime.RESET));
        assertFalse(resultTag.contains(PanelCoverRuntime.COUNTDOWN));
    }

    @Test
    void utilityCoverSchedulingAsphaltDesignAndRedstoneRulesMatchBoundaries() {
        // Retriever periodic phase: % 20 == 15 unless pending catch-up is set.
        assertFalse(CoverUtilityBehaviors.retrieverDue(14, false));
        assertTrue(CoverUtilityBehaviors.retrieverDue(15, false));
        assertFalse(CoverUtilityBehaviors.retrieverDue(16, false));
        assertTrue(CoverUtilityBehaviors.retrieverDue(35, false));
        assertTrue(CoverUtilityBehaviors.retrieverDue(0, true));
        assertTrue(CoverUtilityBehaviors.retrieverDue(14, true));

        // Asphalt boost requires horizontal motion and neither water nor sneaking.
        assertEquals(CoverUtilityBehaviors.ASPHALT_BOOST, CoverUtilityBehaviors.asphaltFactor(0.1, 0.0, false, false));
        assertEquals(CoverUtilityBehaviors.ASPHALT_BOOST, CoverUtilityBehaviors.asphaltFactor(0.0, -0.2, false, false));
        assertEquals(1.0, CoverUtilityBehaviors.asphaltFactor(0.0, 0.0, false, false));
        assertEquals(1.0, CoverUtilityBehaviors.asphaltFactor(0.1, 0.0, true, false));
        assertEquals(1.0, CoverUtilityBehaviors.asphaltFactor(0.1, 0.0, false, true));

        // Design cycling wraps via floorMod including corrupted negative values and guards count <= 0.
        assertEquals(1, CoverUtilityBehaviors.nextDesign(0, 6));
        assertEquals(0, CoverUtilityBehaviors.nextDesign(5, 6));
        assertEquals(0, CoverUtilityBehaviors.nextDesign(-1, 6));
        assertEquals(5, CoverUtilityBehaviors.nextDesign(-2, 6));
        assertEquals(0, CoverUtilityBehaviors.nextDesign(3, 0));
        assertEquals(0, CoverUtilityBehaviors.nextDesign(3, -4));

        // Torch is an inverter; repeater is a follower.
        assertEquals(15, CoverUtilityBehaviors.torchSignal(CoverUtilityBehaviors.torchVisual(false)));
        assertEquals(0, CoverUtilityBehaviors.torchSignal(CoverUtilityBehaviors.torchVisual(true)));
        assertEquals(0, CoverUtilityBehaviors.torchSignal(CoverUtilityBehaviors.repeaterVisual(false)));
        assertEquals(15, CoverUtilityBehaviors.torchSignal(CoverUtilityBehaviors.repeaterVisual(true)));
    }

    @Test
    void panelScaleFaceCoordinatesAndMachineCoverPredicatesHoldAcrossBoundaries() {
        // Quantized scale boundaries + overflow safety near Long.MAX_VALUE.
        assertEquals(0, PanelCoverRuntime.scale(0, 100, 15));
        assertEquals(0, PanelCoverRuntime.scale(-5, 100, 15));
        assertEquals(0, PanelCoverRuntime.scale(50, 0, 15));
        assertEquals(1, PanelCoverRuntime.scale(1, 100, 15));
        assertEquals(14, PanelCoverRuntime.scale(99, 100, 15));
        assertEquals(15, PanelCoverRuntime.scale(100, 100, 15));
        assertEquals(15, PanelCoverRuntime.scale(200, 100, 15));
        assertEquals(10, PanelCoverRuntime.scale(Long.MAX_VALUE, Long.MAX_VALUE, 10));
        assertEquals(5, PanelCoverRuntime.scale(Long.MAX_VALUE / 2, Long.MAX_VALUE, 10));

        // Face coordinate projection roundtrips across all 6 faces.
        for (Direction side : Direction.values()) {
            var pos = CoverFaceCoordinates.to(side, 0.25, 0.75, 0.0);
            var uv = CoverFaceCoordinates.from(side, pos.x, pos.y, pos.z);
            assertEquals(0.25, uv.u(), 1e-6, "u roundtrip on " + side);
            assertEquals(0.75, uv.v(), 1e-6, "v roundtrip on " + side);
        }
        assertEquals(15, CoverFaceCoordinates.select(0, 2 / 16.0, 2 / 16.0));
        assertEquals(1, CoverFaceCoordinates.select(0, 13 / 16.0, 2 / 16.0));
        assertEquals(8, CoverFaceCoordinates.select(0, 3 / 16.0, 10 / 16.0));
        assertEquals(4, CoverFaceCoordinates.select(0, 6 / 16.0, 10 / 16.0));
        assertEquals(2, CoverFaceCoordinates.select(0, 9 / 16.0, 10 / 16.0));
        assertEquals(1, CoverFaceCoordinates.select(0, 12 / 16.0, 10 / 16.0));
        assertEquals(-1, CoverFaceCoordinates.select(0, 8 / 16.0, 6 / 16.0));

        // MachineCoverSpec switches and detectors with isolated state flags.
        var idle = new MachineCoverSpec.State(false, false, false, false);
        var possibleOnly = new MachineCoverSpec.State(true, false, false, false);
        var runningOnly = new MachineCoverSpec.State(false, true, false, false);
        var processingOnly = new MachineCoverSpec.State(false, false, true, false);
        var successOnly = new MachineCoverSpec.State(false, false, false, true);
        var processingAndSuccess = new MachineCoverSpec.State(false, false, true, true);

        assertFalse(MachineCoverSpec.REDSTONE.allows(idle, 0, false, 0));
        assertTrue(MachineCoverSpec.REDSTONE.allows(idle, 1, false, 0));
        assertTrue(MachineCoverSpec.REDSTONE.allows(idle, 0, true, 0));
        assertFalse(MachineCoverSpec.REDSTONE.allows(idle, 1, true, 0));

        assertTrue(MachineCoverSpec.AUTO_REDSTONE.allows(processingOnly, 0, false, 0));
        assertFalse(MachineCoverSpec.AUTO_REDSTONE.allows(processingAndSuccess, 0, false, 0));
        assertTrue(MachineCoverSpec.AUTO_REDSTONE.allows(processingAndSuccess, 1, false, 0));

        assertFalse(MachineCoverSpec.AUTOMATIC.allows(idle, 0, false, 0));
        assertTrue(MachineCoverSpec.AUTOMATIC.allows(possibleOnly, 0, false, 0));
        assertTrue(MachineCoverSpec.AUTOMATIC.allows(processingOnly, 0, false, 0));

        assertFalse(MachineCoverSpec.TIMER_1.allows(idle, 0, false, 1189));
        assertTrue(MachineCoverSpec.TIMER_1.allows(idle, 0, false, 1190));
        assertTrue(MachineCoverSpec.TIMER_1.allows(processingOnly, 0, false, 500));

        assertEquals(15, MachineCoverSpec.POSSIBLE.signal(possibleOnly, false));
        assertEquals(0, MachineCoverSpec.POSSIBLE.signal(runningOnly, false));
        assertEquals(15, MachineCoverSpec.RUNNING.signal(runningOnly, false));
        assertEquals(0, MachineCoverSpec.RUNNING.signal(runningOnly, true));
        assertEquals(15, MachineCoverSpec.PROCESSING.signal(processingOnly, false));
        assertEquals(15, MachineCoverSpec.SUCCESS.signal(successOnly, false));
        assertEquals(0, MachineCoverSpec.REDSTONE.signal(runningOnly, true));
    }
}
