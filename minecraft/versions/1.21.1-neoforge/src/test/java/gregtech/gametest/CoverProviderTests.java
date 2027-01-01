package gregtech.gametest;

import gregtech.bridge.blockentity.GTBlockEntity;
import gregtech.bridge.fluid.FluidAdapters;
import gregtech.bridge.inventory.ItemHandlerAdapters;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.blockentity.inventory.BookShelfBlockEntity;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.cover.ComponentCoverAccess;
import gregtech.content.cover.CoverStackData;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
import gregtech.content.registry.GTBookShelves;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.GTItemHandler;
import gregtech.engine.mod.GregTechIdentity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Platform-specific NeoForge capability gating, detached lookup fallback, and creative pick-block paths. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class CoverProviderTests {
    private static final class TestBoiler extends BoilerTankBlockEntity {
        private final ItemStackHandler external = new ItemStackHandler(1);
        private final boolean optIntoSidedAccess;

        TestBoiler(BlockPos pos, BlockState state, boolean optIntoSidedAccess) {
            super(pos, state);
            this.optIntoSidedAccess = optIntoSidedAccess;
        }
    }

    @SubscribeEvent
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, GTBlockEntities.STEAM_BOILER.get(), (boiler, side) -> {
                    if (!(boiler instanceof TestBoiler test) || test.isRemoved()) return null;
                    if (test.optIntoSidedAccess
                            && side != null
                            && test instanceof GTBlockEntity.SidedAccess access
                            && access.filtersSide(side)) {
                        return ItemHandlerAdapters.toNative(
                                access.filterItems(side, ItemHandlerAdapters.fromNative(test.external)));
                    }
                    return test.external;
                });
    }

    @GameTest(template = "test_empty")
    public static void pickBlockDoesNotCopyFallbackCovers(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = Mc.block(Mc.gregtechId("steam_boiler_bronze"));
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var boiler = (BoilerTankBlockEntity) level.getBlockEntity(pos);
        var shutter = new ItemStack(Mc.item(Mc.gregtechId("shutter_cover")));
        helper.assertTrue(boiler.attachCover(Direction.NORTH, shutter), "shutter attached");
        var lookup = level.registryAccess();
        var clientTag = boiler.saveCustomAndMetadata(lookup);
        boiler.removeComponentsFromTag(clientTag);
        helper.assertTrue(clientTag.contains("x") && !hasAttachmentData(clientTag), "client pick kept only host data");
        var stack = new ItemStack(block);
        boiler.saveToItem(stack, lookup);
        var serverTag = stack.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY)
                .copyTag();
        helper.assertFalse(hasAttachmentData(serverTag), "server pick copied a cover");
        helper.assertTrue(
                boiler.saveWithoutMetadata(lookup).contains("gt_cover_" + Direction.NORTH.ordinal()),
                "picking an item must not strip the saved world cover");
        helper.succeed();
    }

    private static boolean hasAttachmentData(CompoundTag tag) {
        return tag.contains("gt.component_covers")
                || tag.contains("gt.cover.stopped")
                || tag.contains("gt_cover_" + Direction.NORTH.ordinal());
    }

    @GameTest(template = "test_empty")
    public static void shutterControlsNativeCapabilitiesWithoutMixin(GameTestHelper helper) {
        var level = helper.getLevel();
        var shutter = new ItemStack(Mc.item(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);

        // Item host: AdvancedCraftingTable exposes items via NeoContent -> GTBlockEntity#resolveItemCapability.
        var tablePos = helper.absolutePos(new BlockPos(1, 1, 1));
        var tableBlock = Mc.block(Mc.gregtechId("advanced_crafting_table"));
        level.setBlockAndUpdate(tablePos, tableBlock.defaultBlockState());
        var tableState = level.getBlockState(tablePos);
        var table = (AdvancedCraftingTableBlockEntity) level.getBlockEntity(tablePos);
        var items = level.getCapability(Capabilities.ItemHandler.BLOCK, tablePos, tableState, table, Direction.DOWN);
        var unsidedItems = level.getCapability(Capabilities.ItemHandler.BLOCK, tablePos, tableState, table, null);
        var iron = new ItemStack(Items.IRON_INGOT);
        helper.assertTrue(
                items != null && items.insertItem(1, iron, true).isEmpty(), "sided item capability available");
        helper.assertTrue(
                unsidedItems != null && unsidedItems.insertItem(1, iron, true).isEmpty(),
                "unsided item capability available");
        helper.assertTrue(table.attachCover(Direction.DOWN, shutter.copy()), "item host shutter attached");
        helper.assertFalse(items.insertItem(1, iron, true).isEmpty(), "cached sided item handler observes shutter");
        helper.assertTrue(unsidedItems.insertItem(1, iron, true).isEmpty(), "unsided item capability stays untouched");
        level.removeBlockEntity(tablePos);
        helper.assertTrue(
                level.getCapability(Capabilities.ItemHandler.BLOCK, tablePos, tableState, table, Direction.DOWN)
                        == null,
                "removed item host exposes no capability");

        // Fluid host: BoilerTank exposes fluids via NeoContent -> GTBlockEntity#resolveFluidCapability.
        var boilerPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var boilerBlock = Mc.block(Mc.gregtechId("steam_boiler_bronze"));
        level.setBlockAndUpdate(boilerPos, boilerBlock.defaultBlockState());
        var boilerState = level.getBlockState(boilerPos);
        var boiler = (BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
        var fluids =
                level.getCapability(Capabilities.FluidHandler.BLOCK, boilerPos, boilerState, boiler, Direction.NORTH);
        var unsidedFluids = level.getCapability(Capabilities.FluidHandler.BLOCK, boilerPos, boilerState, boiler, null);
        var water = new FluidStack(Fluids.WATER, 1000);
        helper.assertTrue(
                fluids != null && fluids.fill(water, IFluidHandler.FluidAction.SIMULATE) == 1000,
                "sided fluid capability available");
        helper.assertTrue(
                unsidedFluids != null
                        && FluidAdapters.sameHandler(
                                FluidAdapters.fromNative(unsidedFluids), boiler.resolveGTFluidCapability(null))
                        && unsidedFluids.fill(water, IFluidHandler.FluidAction.SIMULATE) == 1000,
                "unsided fluid capability exposes raw host handler");
        helper.assertTrue(boiler.attachCover(Direction.NORTH, shutter.copy()), "fluid host shutter attached");
        helper.assertTrue(
                fluids.fill(water, IFluidHandler.FluidAction.SIMULATE) == 0,
                "cached sided fluid handler observes shutter");
        helper.assertTrue(
                unsidedFluids.fill(water, IFluidHandler.FluidAction.SIMULATE) == 1000,
                "unsided fluid capability stays untouched");
        level.removeBlockEntity(boilerPos);
        helper.assertTrue(
                level.getCapability(Capabilities.FluidHandler.BLOCK, boilerPos, boilerState, boiler, Direction.NORTH)
                        == null,
                "removed fluid host exposes no capability");

        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void externalProviderOptsIntoSidedAccessOnExactHost(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("steam_boiler_bronze")).defaultBlockState();
        var iron = new ItemStack(Items.IRON_INGOT);
        var shutter = new ItemStack(Mc.item(Mc.gregtechId("shutter_cover")));
        CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);

        // Addon attaching an extra handler to an existing GT host explicitly delegates sided access to SidedAccess.
        var optedIn = MachineDefinition.finish(new TestBoiler(pos, state, true));
        optedIn.setLevel(level);
        try {
            GTItemHandler handler = optedIn.componentItems(Direction.NORTH);
            helper.assertTrue(
                    handler != null && handler.insertItem(0, iron, true).isEmpty(), "opted-in external slot available");
            helper.assertTrue(optedIn.attachCover(Direction.NORTH, shutter.copy()), "shutter attached");
            helper.assertFalse(
                    handler.insertItem(0, iron, true).isEmpty(), "cached opted-in external handler observes shutter");
            var internal = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, optedIn, null);
            helper.assertTrue(internal == optedIn.external, "unsided external capability stays untouched");
        } finally {
            optedIn.setRemoved();
        }

        // Without global Mixin interception, a raw external provider bypassing GTBlockEntity/SidedAccess stays raw.
        var raw = MachineDefinition.finish(new TestBoiler(pos, state, false));
        raw.setLevel(level);
        try {
            GTItemHandler handler = raw.componentItems(Direction.NORTH);
            helper.assertTrue(
                    handler != null && handler.insertItem(0, iron, true).isEmpty(), "raw external slot available");
            helper.assertTrue(raw.attachCover(Direction.NORTH, shutter.copy()), "shutter attached to raw host");
            helper.assertTrue(
                    handler.insertItem(0, iron, true).isEmpty(),
                    "raw external provider without SidedAccess opt-in is not intercepted globally");
        } finally {
            raw.setRemoved();
        }

        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void detachedFilterHostResolvesRegistryFallbackWithoutLevel(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();

        // Item filter on a bookshelf loaded via BlockEntity.loadStatic before setLevel.
        var shelfPos = helper.absolutePos(new BlockPos(1, 1, 1));
        var shelfState = GTBookShelves.get("bookshelf").defaultBlockState();
        level.setBlockAndUpdate(shelfPos, shelfState);
        var shelf = (BookShelfBlockEntity) level.getBlockEntity(shelfPos);
        var book = new ItemStack(Items.BOOK);
        var writableBook = new ItemStack(Items.WRITABLE_BOOK);
        var itemFilter = new ItemStack(Mc.item(Mc.gregtechId("item_filter")));
        helper.assertTrue(CoverUtilityBehaviors.setItemFilter(itemFilter, book, lookup), "item filter sample set");
        helper.assertTrue(shelf.attachCover(Direction.DOWN, itemFilter), "item filter attached to shelf");
        var shelfTag = shelf.saveWithFullMetadata(lookup);
        var detachedShelf = (BookShelfBlockEntity) BlockEntity.loadStatic(shelfPos, shelfState, shelfTag, lookup);
        helper.assertTrue(detachedShelf != null && detachedShelf.getLevel() == null, "detached shelf has no level");
        try {
            var detachedItems = detachedShelf.resolveItemCapability(Direction.DOWN);
            helper.assertTrue(
                    detachedItems != null
                            && detachedItems.insertItem(0, book, true).isEmpty(),
                    "detached shelf accepts matching filtered book without level");
            helper.assertFalse(
                    detachedItems.insertItem(0, writableBook, true).isEmpty(),
                    "detached shelf rejects non-matching book via RegistryContext fallback");
        } finally {
            detachedShelf.setRemoved();
        }

        // Fluid filter on a boiler loaded via BlockEntity.loadStatic before setLevel.
        var boilerPos = helper.absolutePos(new BlockPos(3, 1, 1));
        var boilerState = Mc.block(Mc.gregtechId("steam_boiler_bronze")).defaultBlockState();
        level.setBlockAndUpdate(boilerPos, boilerState);
        var boiler = (BoilerTankBlockEntity) level.getBlockEntity(boilerPos);
        var lava = FluidAmount.of(Fluids.LAVA, 1);
        var water = FluidAmount.of(Fluids.WATER, 1);
        var fluidFilter = new ItemStack(Mc.item(Mc.gregtechId("fluid_filter")));
        helper.assertTrue(CoverUtilityBehaviors.setFluidFilter(fluidFilter, lava, lookup), "fluid filter sample set");
        helper.assertTrue(boiler.attachCover(Direction.NORTH, fluidFilter), "fluid filter attached to boiler");
        var boilerTag = boiler.saveWithFullMetadata(lookup);
        var detachedBoiler = (BoilerTankBlockEntity) BlockEntity.loadStatic(boilerPos, boilerState, boilerTag, lookup);
        helper.assertTrue(detachedBoiler != null && detachedBoiler.getLevel() == null, "detached boiler has no level");
        try {
            helper.assertTrue(
                    ComponentCoverAccess.allowsFluid(detachedBoiler, Direction.NORTH, lava, true)
                            && !ComponentCoverAccess.allowsFluid(detachedBoiler, Direction.NORTH, water, true),
                    "detached boiler evaluates fluid filter via RegistryContext fallback");
        } finally {
            detachedBoiler.setRemoved();
        }

        helper.succeed();
    }
}
