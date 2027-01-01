package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.content.blockentity.machine.BoilerTankBlockEntity;
import gregtech.content.cover.CoverStackData;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTBlockEntities;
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
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;

/** Platform-specific provider and creative pick-block paths for fallback covers. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = GregTechIdentity.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class CoverProviderTests {
    private static final class TestBoiler extends BoilerTankBlockEntity {
        private final ItemStackHandler external = new ItemStackHandler(1);

        TestBoiler(BlockPos pos, BlockState state) {
            super(pos, state);
        }
    }

    @SubscribeEvent
    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                GTBlockEntities.STEAM_BOILER.get(),
                (boiler, side) -> boiler instanceof TestBoiler test ? test.external : null);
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
    public static void shutterControlsExternalProviderOnExactHost(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var state = Mc.block(Mc.gregtechId("steam_boiler_bronze")).defaultBlockState();
        var boiler = MachineDefinition.finish(new TestBoiler(pos, state));
        boiler.setLevel(level);
        try {
            GTItemHandler handler = boiler.componentItems(Direction.NORTH);
            var iron = new ItemStack(Items.IRON_INGOT);
            helper.assertTrue(
                    handler != null && handler.insertItem(0, iron, true).isEmpty(), "external slot available");
            var shutter = new ItemStack(Mc.item(Mc.gregtechId("shutter_cover")));
            CoverStackData.putBoolean(shutter, "gt.cover.inverted", true);
            helper.assertTrue(boiler.attachCover(Direction.NORTH, shutter), "shutter attached");
            helper.assertFalse(handler.insertItem(0, iron, true).isEmpty(), "cached external handler observes shutter");
            var internal = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, state, boiler, null);
            helper.assertTrue(internal == boiler.external, "unsided capability stays untouched");
        } finally {
            boiler.setRemoved();
        }
        helper.succeed();
    }
}
