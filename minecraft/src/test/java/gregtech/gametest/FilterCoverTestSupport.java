package gregtech.gametest;

import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.machine.LogisticsWireBlockEntity;
import gregtech.content.cover.CoverUtilityBehaviors;
import gregtech.content.logistics.LogisticsCoverInteraction;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.testcompat.TestGameCompat;
import gregtech.testcompat.TestRecipeCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Shared fixture helpers for cover filter, host interaction, drop, and explosion GameTests. */
final class FilterCoverTestSupport {

    static final String WILDCARD_KEY = "gt.filter.wildcard";
    static final String INVERTED_KEY = "gt.cover.inverted";
    static final String LOGISTICS_VALUE_KEY = "gt.logistics.value";

    /** Tools consumed by filter covers or machine/pipe hosts that must never become the filter template. */
    static final List<GTToolType> COVER_HOST_GUARDED_TOOLS = List.of(
            GTToolType.SOFT_HAMMER,
            GTToolType.SCREWDRIVER,
            GTToolType.MAGNIFYING_GLASS,
            GTToolType.CROWBAR,
            GTToolType.WRENCH);

    /** Tools consumed by logistics buses or logistics wires that must never become the filter template. */
    static final List<GTToolType> LOGISTICS_GUARDED_TOOLS = List.of(
            GTToolType.SOFT_HAMMER,
            GTToolType.SCREWDRIVER,
            GTToolType.MAGNIFYING_GLASS,
            GTToolType.CROWBAR,
            GTToolType.WIRE_CUTTER);

    private FilterCoverTestSupport() {}

    static int countItemEntities(ServerLevel level, AABB box, Item expected) {
        int count = 0;
        for (var entity : level.getEntitiesOfClass(ItemEntity.class, box)) {
            if (entity.getItem().is(expected)) count += entity.getItem().getCount();
        }
        return count;
    }

    /** Places a GT block at a relative test position and returns its absolute position. */
    static BlockPos place(GameTestHelper helper, int x, int z, String path) {
        var pos = helper.absolutePos(new BlockPos(x, 1, z));
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return pos;
    }

    /** A server-side player without a client connection, as the other cover tests use. */
    static Player mockPlayer(GameTestHelper helper) {
        return TestGameCompat.mockPlayer(helper);
    }

    /** Right-clicks one block face with {@code held} through the block's own use path. */
    static boolean click(Player player, BlockPos pos, Direction face, ItemStack held) {
        var hit = new BlockHitResult(
                Vec3.atCenterOf(pos).add(face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D),
                face,
                pos,
                false);
        return click(player, hit, held);
    }

    static boolean click(Player player, BlockHitResult hit, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var level = player.level();
        BlockState state = level.getBlockState(hit.getBlockPos());
        return TestGameCompat.useItemOn(state, held, level, player, InteractionHand.MAIN_HAND, hit);
    }

    static InteractionResult useItemOn(ServerPlayer player, BlockPos pos, Direction face, ItemStack held) {
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        var hit = new BlockHitResult(
                Vec3.atCenterOf(pos).add(face.getStepX() * 0.5D, face.getStepY() * 0.5D, face.getStepZ() * 0.5D),
                face,
                pos,
                false);
        return player.gameMode.useItemOn(player, player.level(), held, InteractionHand.MAIN_HAND, hit);
    }

    static BlockHitResult northHit(BlockPos pos, double x, double y) {
        return new BlockHitResult(Vec3.atLowerCornerOf(pos).add(x, y, 0), Direction.NORTH, pos, false);
    }

    static boolean useScrewdriver(ServerPlayer player, BlockHitResult hit) {
        return player.gameMode
                .useItemOn(player, player.level(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit)
                .consumesAction();
    }

    /**
     * Clicks every guarded tool on one filter cover and checks the tool never becomes the stored filter.
     *
     * <p>{@code reinstall} restores a clean cover holding an iron filter, because a crowbar click removes
     * the cover and a soft-hammer click clears the filter.</p>
     */
    static void assertToolsNeverBecomeTheFilter(
            GameTestHelper helper,
            Player player,
            BlockPos pos,
            Direction face,
            List<GTToolType> guardedTools,
            Runnable reinstall,
            Supplier<ItemStack> filter) {
        for (var type : guardedTools) {
            reinstall.run();
            helper.assertTrue(
                    filter.get().is(Items.IRON_INGOT), "the tool guard fixture lost its iron filter before " + type);
            click(player, pos, face, GTToolHelper.displayTool(type));
            var stored = filter.get();
            helper.assertTrue(
                    stored.isEmpty() || stored.is(Items.IRON_INGOT),
                    type + " wrote itself into the item filter: " + stored);
        }
    }

    /** The item stored under {@code gt.filter.item} on a cover stack. */
    static ItemStack storedItem(ItemStack cover, HolderLookup.Provider lookup) {
        return CoverUtilityBehaviors.itemFilter(cover, lookup);
    }

    /** The fluid stored under {@code gt.filter.fluid} on a cover stack. */
    static FluidAmount storedFluid(ItemStack cover, HolderLookup.Provider lookup) {
        return CoverUtilityBehaviors.fluidFilter(cover, lookup);
    }

    /** The item filter of a filtered logistics bus. */
    static ItemStack logisticsItem(LogisticsWireBlockEntity wire, Direction face, HolderLookup.Provider lookup) {
        return LogisticsCoverInteraction.itemFilter(wire.logisticsCovers().get(face), lookup);
    }

    /** The fluid filter of a filtered logistics bus. */
    static FluidAmount logisticsFluid(LogisticsWireBlockEntity wire, Direction face, HolderLookup.Provider lookup) {
        return LogisticsCoverInteraction.fluidFilter(wire.logisticsCovers().get(face), lookup);
    }

    /** A pre-filled creative fluid tank carrying 1000 mB of {@code fluid}. */
    static ItemStack display(HolderLookup.Provider lookup, Fluid fluid) {
        return CreativeFluidTankData.createStack(FluidAmount.of(fluid, 1000), lookup);
    }

    static boolean isFluid(FluidAmount stack, Fluid fluid) {
        return stack.fluid() == fluid && stack.amount() == 1000;
    }

    static boolean inverted(ItemStack cover) {
        return StackData.getBoolean(cover, INVERTED_KEY, false);
    }

    /** The flat cover key a host stores one face under. */
    static String coverKey(Direction face) {
        return "gt_cover_" + face.ordinal();
    }

    /** Resolves a GT recipe id or fails with the missing id. */
    static Recipe<?> recipe(GameTestHelper helper, String path) {
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", path);
        var recipe = RecipeLookupCompat.byKey(helper.getLevel().getRecipeManager(), id);
        if (recipe == null) throw new IllegalStateException("missing recipe " + id);
        return recipe;
    }

    /** Matches and assembles a recipe in a 1×1 grid, or returns an empty stack when it does not match. */
    static ItemStack craft(GameTestHelper helper, Recipe<?> recipe, ItemStack input) {
        var crafting = (CraftingRecipe) recipe;
        var items = List.of(input.copy());
        if (!TestRecipeCompat.matches(crafting, 1, 1, items, helper.getLevel())) return ItemStack.EMPTY;
        return TestRecipeCompat.assemble(
                crafting, 1, 1, items, helper.getLevel().registryAccess());
    }

    /** Whether two stacks are the same item with the same data on the active loader. */
    static boolean sameItem(ItemStack left, ItemStack right) {
        return StackCompat.sameItem(left, right);
    }

    /** The single item entity of {@code expected} the broken host left behind. */
    static ItemStack singleDrop(GameTestHelper helper, BlockPos pos, Item expected, String label) {
        var found = new ArrayList<ItemStack>();
        for (var entity : helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2.0D)))
            if (entity.getItem().is(expected)) found.add(entity.getItem());
        helper.assertTrue(found.size() == 1, label + " dropped " + found.size() + " " + expected);
        return found.get(0);
    }

    static Item item(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
    }
}
