package gregtech.gametest;

import gregtech.api.material.MaterialProperty;
import gregtech.content.block.GTGrassBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.misc.DiggableBlock;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.block.wood.WoodLogBlock;
import gregtech.content.block.wood.WoodSpecies;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.PocketToolItem;
import gregtech.content.item.behavior.BehaviorFlintAndTinder;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTTreeHoles;
import gregtech.content.registry.GTToolItems;
import gregtech.content.registry.GTWoods;
import gregtech.content.tool.DynamiteSubstrates;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.testcompat.TestGameCompat;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * GT6 tool behavior shared by both nodes, including cutting grass, drilling sap holes,
 * preserving pocket tool data on mode changes, and placing dynamite on drillable substrates.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ToolParityRegressionTests {
    private static final String BATCH = "tool_parity";
    private static final int SAP_HOLE_DURABILITY = 10;
    private static final int POCKET_DAMAGE = 37;
    private static final String POCKET_NAME = "named pocket tool";

    private ToolParityRegressionTests() {}

    private static ItemStack steelTool(GTToolType type) {
        return GTToolItem.create(type, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
    }

    @GameTest(template = "test_empty", batch = BATCH)
    public static void burningBoxOnlyAcceptsLegalFuelStacks(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("burning_box_solid_bronze")).defaultBlockState());
        var box = (gregtech.content.blockentity.machine.SolidBurningBoxBlockEntity) level.getBlockEntity(pos);
        var player = survivalPlayer(helper);
        var hand = InteractionHand.MAIN_HAND;
        try {
            for (var item : List.of(Items.LAVA_BUCKET, Items.WOODEN_SWORD, Items.OAK_BOAT, Items.COAL)) {
                player.setItemInHand(hand, new ItemStack(item));
                useAt(player, hand, pos, box.getFrontFacing());
                helper.assertTrue(player.getMainHandItem().isEmpty(), "first fuel accepted: " + item);
                player.setItemInHand(hand, new ItemStack(item));
                useAt(player, hand, pos, box.getFrontFacing());
                int accepted = item == Items.COAL ? 2 : 1;
                helper.assertTrue(box.getFuelStack().getCount() == accepted
                                && player.getMainHandItem().getCount() == 2 - accepted, "legal fuel count: " + item);
                player.setItemInHand(hand, ItemStack.EMPTY);
                useAt(player, hand, pos, box.getFrontFacing());
                var returned = player.getMainHandItem();
                helper.assertTrue(returned.is(item) && returned.getCount() == accepted
                                && returned.getCount() <= returned.getMaxStackSize(), "legal pickup: " + item);
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    private static OreBlock ironOre() {
        return (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.ore, Materials.Iron).get();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void constructionPickDistinguishesRockFromMasonry(GameTestHelper helper) {
        var head = GT6Materials.Elements.Ad;
        var pick = GTToolItem.create(GTToolType.PICKAXE, head, GT6Materials.Woods.Spruce);
        var construction = GTToolItem.create(GTToolType.CONSTRUCTION_PICK, head, GT6Materials.Woods.Spruce);
        Block granite = GTBlocks.getStone(StoneType.GRANITE_BLACK, StoneVariant.STONE);
        helper.assertTrue(steelTool(GTToolType.CONSTRUCTION_PICK).getDestroySpeed(granite.defaultBlockState()) == 0,
                "a quality 2 construction pick cannot mine quality 3 black granite");
        for (Block target : List.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.IRON_ORE, ironOre(), granite)) {
            var state = target.defaultBlockState();
            float normal = pick.getDestroySpeed(state);
            helper.assertTrue(normal > 0 && construction.getDestroySpeed(state) == normal / 2,
                    "construction pick is half speed on " + state);
        }
        for (Block target : List.of(Blocks.STONE_BRICKS, Blocks.POLISHED_GRANITE,
                GTBlocks.getStone(StoneType.GRANITE_BLACK, StoneVariant.BRICKS))) {
            var state = target.defaultBlockState();
            float normal = pick.getDestroySpeed(state);
            helper.assertTrue(normal > 0 && construction.getDestroySpeed(state) == normal * 2,
                    "construction pick is double speed on " + state);
        }
        helper.assertTrue(construction.getDestroySpeed(Blocks.DIRT.defaultBlockState()) == 0,
                "the speed bonus never grants a new harvest target");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void spadeKeepsSoilIntactButCannotDigSand(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var spade = steelTool(GTToolType.SPADE);
        var shovel = steelTool(GTToolType.SHOVEL);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var area = new AABB(pos).inflate(1);
        var clay = Blocks.CLAY.defaultBlockState();
        helper.assertTrue(spade.getDestroySpeed(clay) == 1.5F * shovel.getDestroySpeed(clay),
                "GT6 spade retains its 1.5x multiplier on eligible blocks");
        for (var state : List.of(Blocks.SAND.defaultBlockState(), Blocks.RED_SAND.defaultBlockState(),
                Blocks.SNOW.defaultBlockState(), ironOre().stateFor(OreHostStone.SAND),
                ironOre().stateFor(OreHostStone.GRAVEL))) {
            helper.assertTrue(spade.getDestroySpeed(state) == 0 && shovel.getDestroySpeed(state) > 0,
                    "only the shovel digs " + state);
        }
        helper.assertTrue(spade.getDestroySpeed(ironOre().stateFor(OreHostStone.MUD)) > 0,
                "mud-host ore remains shovelable by the spade");
        player.setItemInHand(InteractionHand.MAIN_HAND, spade);
        for (Block block : List.of(Blocks.GRASS_BLOCK, Blocks.MYCELIUM, Blocks.CLAY, Blocks.PODZOL, Blocks.GRAVEL,
                Blocks.SNOW_BLOCK, Blocks.MUD, firstBlock(GTGrassBlock.class), firstBlock(DiggableBlock.class))) {
            var state = block.defaultBlockState();
            level.setBlockAndUpdate(pos, state);
            helper.assertTrue(spade.getDestroySpeed(state) > 0, "spade can dig " + state);
            helper.assertTrue(player.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir(), "dug " + state);
            helper.assertTrue(countRecoveredItem(level, player, area, block.asItem()) == 1,
                    "exactly one intact block for " + state);
        }
        for (Item byproduct : List.of(Items.DIRT, Items.CLAY_BALL, Items.SNOWBALL, Items.FLINT))
            helper.assertTrue(countRecoveredItem(level, player, area, byproduct) == 0,
                    "the intact block replaces, not supplements, " + byproduct);
        player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
        level.setBlockAndUpdate(pos, clay);
        player.gameMode.destroyBlock(pos);
        helper.assertTrue(countRecoveredItem(level, player, area, Items.CLAY_BALL) == 4,
                "ordinary shovel still gets clay balls");
        helper.succeed();
    }

    private static InteractionResult useAt(ServerPlayer player, InteractionHand hand, BlockPos pos, Direction face) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
        return player.gameMode.useItemOn(player, player.serverLevel(), player.getItemInHand(hand), hand, hit);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void hoeTillsOnlyAccessibleSoil(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var hoe = steelTool(GTToolType.HOE);
        player.setItemInHand(InteractionHand.OFF_HAND, hoe);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        for (Block block : List.of(Blocks.DIRT, Blocks.GRASS_BLOCK, firstBlock(GTGrassBlock.class))) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            helper.assertTrue(useAt(player, InteractionHand.OFF_HAND, pos, Direction.UP).consumesAction()
                    && level.getBlockState(pos).is(Blocks.FARMLAND), "hoe tills " + block);
        }
        level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        useAt(player, InteractionHand.OFF_HAND, pos, Direction.DOWN);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.DIRT), "bottom face cannot till");
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        useAt(player, InteractionHand.OFF_HAND, pos, Direction.UP);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.DIRT), "solid cover blocks tilling");
        level.setBlockAndUpdate(pos.above(), Mc.shortGrassBlock().defaultBlockState());
        useAt(player, InteractionHand.OFF_HAND, pos, Direction.NORTH);
        helper.assertTrue(level.getBlockState(pos).is(Blocks.FARMLAND) && hoe.getDamageValue() == 400,
                "GT6 allows a side click under non-colliding grass and charges only successful uses");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void senseCutsOneCubeWithoutDuplicatingTallGrass(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var sense = steelTool(GTToolType.SENSE);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        player.setPos(Vec3.atBottomCenterOf(pos));
        player.setItemInHand(InteractionHand.MAIN_HAND, sense);
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            level.setBlockAndUpdate(cell.below(), Blocks.DIRT.defaultBlockState());
            DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), cell, Block.UPDATE_ALL);
        }
        var outside = pos.east(2);
        level.setBlockAndUpdate(outside.below(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(outside, Blocks.DANDELION.defaultBlockState());
        startBlockBreak(player, level, pos);
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 1, 1)))
            helper.assertTrue(level.getBlockState(cell).isAir(), "both halves harvested at " + cell);
        Item grass = BuiltInRegistries.ITEM.get(Mc.gregtechId("grass_2"));
        helper.assertTrue(countRecoveredItem(level, player, new AABB(pos).inflate(2), grass) == 18,
                "nine double plants yield exactly eighteen cut grass");
        helper.assertTrue(sense.getDamageValue() == 800 && level.getBlockState(outside).is(Blocks.DANDELION),
                "eight extra plants cost 800 and cannot expand the selection");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void senseHarvestsNineMatureCrops(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var sense = steelTool(GTToolType.SENSE);
        player.setItemInHand(InteractionHand.MAIN_HAND, sense);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var field = BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1));
        var wheat = Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7);
        // Without light, neighbour updates can uproot the first crops while planting the rest.
        level.setBlockAndUpdate(pos.above(2), Blocks.GLOWSTONE.defaultBlockState());
        helper.startSequence()
                .thenWaitUntil(() -> {
                    for (BlockPos cell : field)
                        helper.assertTrue(level.getRawBrightness(cell, 0) >= 8, "wheat needs light at " + cell);
                })
                .thenExecute(() -> {
                    for (BlockPos cell : field) {
                        level.setBlockAndUpdate(cell.below(), Blocks.FARMLAND.defaultBlockState());
                        level.setBlockAndUpdate(cell, wheat);
                    }
                    for (BlockPos cell : field)
                        helper.assertTrue(level.getBlockState(cell) == wheat, "standing mature wheat at " + cell);
                    helper.assertTrue(player.gameMode.destroyBlock(pos), "harvest the center wheat");
                    for (BlockPos cell : field)
                        helper.assertTrue(level.getBlockState(cell).isAir(), "harvested wheat at " + cell);
                    int count = countRecoveredItem(level, player, new AABB(pos).inflate(2), Items.WHEAT);
                    helper.assertTrue(count == 9 && sense.getDamageValue() == 800,
                            "nine wheat and eight conversions, got " + count + " wheat and " + sense.getDamageValue() + " wear");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void areaHarvestStopsAtToolBreak(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var sense = steelTool(GTToolType.SENSE);
        sense.setDamageValue(sense.getMaxDamage() - 100);
        player.setItemInHand(InteractionHand.MAIN_HAND, sense);
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        for (BlockPos cell : List.of(pos.west(), pos, pos.east())) {
            level.setBlockAndUpdate(cell.below(), Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(cell, Blocks.DANDELION.defaultBlockState());
        }
        player.gameMode.destroyBlock(pos);
        helper.assertTrue(sense.isEmpty() && level.getBlockState(pos).isAir()
                && level.getBlockState(pos.west()).isAir() != level.getBlockState(pos.east()).isAir(),
                "only one additional flower can be cut before the sense breaks");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void plowClearsOneCubeAndLeavesGroundAndTorches(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var plow = steelTool(GTToolType.PLOW);
        player.setItemInHand(InteractionHand.MAIN_HAND, plow);
        var pos = helper.absolutePos(new BlockPos(2, 2, 2));
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1))) {
            level.setBlockAndUpdate(cell.below(), Blocks.DIRT.defaultBlockState());
            level.setBlockAndUpdate(cell, Blocks.SNOW.defaultBlockState());
        }
        player.gameMode.destroyBlock(pos);
        for (BlockPos cell : BlockPos.betweenClosed(pos.offset(-1, 0, -1), pos.offset(1, 0, 1)))
            helper.assertTrue(level.getBlockState(cell).isAir() && level.getBlockState(cell.below()).is(Blocks.DIRT),
                    "only the snow layer is removed at " + cell);
        helper.assertTrue(plow.getDamageValue() == 9 * 10 + 8 * 10, "per-block wear plus eight snow conversions");
        level.setBlockAndUpdate(pos, Blocks.SNOW.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.DIRT.defaultBlockState());
        level.setBlockAndUpdate(pos.east().above(), Blocks.SNOW.defaultBlockState());
        level.setBlockAndUpdate(pos.west().below(), Blocks.SNOW_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos.north(), Blocks.TORCH.defaultBlockState());
        level.setBlockAndUpdate(pos.west(2).below(), Blocks.SNOW_BLOCK.defaultBlockState());
        player.gameMode.destroyBlock(pos);
        helper.assertTrue(level.getBlockState(pos.east().above()).isAir() && level.getBlockState(pos.west().below()).isAir(),
                "both vertical neighbours are in range");
        helper.assertTrue(level.getBlockState(pos.north()).is(Blocks.TORCH)
                && level.getBlockState(pos.west(2).below()).is(Blocks.SNOW_BLOCK),
                "instant-harvest utilities and snow outside the cube survive");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void scissorsShearOnceAndDisarmConnectedTripwire(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var scissors = steelTool(GTToolType.SCISSORS);
        player.setItemInHand(InteractionHand.MAIN_HAND, scissors);
        var sheep = helper.spawn(EntityType.SHEEP, new BlockPos(2, 1, 4));
        sheep.setColor(net.minecraft.world.item.DyeColor.WHITE);
        helper.assertTrue(player.interactOn(sheep, InteractionHand.MAIN_HAND).consumesAction() && sheep.isSheared(),
                "right click shears the adult sheep");
        helper.assertTrue(countRecoveredItem(level, player, sheep.getBoundingBox().inflate(2), Items.WHITE_WOOL) > 0,
                "shearing produces wool");
        player.interactOn(sheep, InteractionHand.MAIN_HAND);
        helper.assertTrue(scissors.getDamageValue() == 20, "an already shorn sheep costs nothing");
        sheep.setSheared(false);
        float health = sheep.getHealth();
        player.attack(sheep);
        helper.assertTrue(sheep.isSheared() && sheep.getHealth() == health && scissors.getDamageValue() == 40,
                "left click shears instead of attacking");
        var pos = helper.absolutePos(new BlockPos(2, 1, 1));
        for (Direction side : List.of(Direction.WEST, Direction.EAST)) {
            level.setBlockAndUpdate(pos.relative(side, 2), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(pos.relative(side), Blocks.TRIPWIRE_HOOK.defaultBlockState()
                    .setValue(TripWireHookBlock.FACING, side.getOpposite()));
        }
        level.setBlockAndUpdate(pos, Blocks.TRIPWIRE.defaultBlockState());
        helper.assertTrue(level.getBlockState(pos.west()).getValue(TripWireHookBlock.ATTACHED), "tripwire armed");
        helper.assertTrue(useAt(player, InteractionHand.MAIN_HAND, pos, Direction.UP).consumesAction()
                && level.getBlockState(pos).isAir(), "right click cuts the wire");
        for (BlockPos hook : List.of(pos.west(), pos.east()))
            helper.assertFalse(level.getBlockState(hook).getValue(TripWireHookBlock.POWERED), "no redstone pulse");
        helper.assertTrue(scissors.getDamageValue() == 140
                && countRecoveredItem(level, player, new AABB(pos).inflate(1), Items.STRING) == 1,
                "cutting costs 100 and recovers the string once");
        sheep.setSheared(false);
        var pocket = steelTool(GTToolType.POCKET_SCISSORS);
        player.setItemInHand(InteractionHand.MAIN_HAND, pocket);
        player.interactOn(sheep, InteractionHand.MAIN_HAND);
        helper.assertTrue(sheep.isSheared() && pocket.getDamageValue() == 20, "pocket scissors retain shearing");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void flintAndTinderUsesStrikerDurability(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(pos.north()));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()), Direction.UP, pos, false);
        var flint = GT6Materials.Compounds.Flint;
        for (var material : List.of(GT6Materials.Compounds.Phosphorus, GT6Materials.Compounds.Apatite,
                GT6Materials.Elements.As, GT6Materials.Ores.Pyrite, GT6Materials.Compounds.Steel)) {
            var tinder = GTToolItem.create(GTToolType.FLINT_AND_TINDER, material, flint);
            boolean steel = material == GT6Materials.Compounds.Steel;
            int max = steel ? 12800 : material == GT6Materials.Ores.Pyrite ? 25 : 1;
            helper.assertTrue(tinder.getMaxDamage() == max && tinder.getDamageValue() == 0,
                    material.getName() + " flint and tinder starts with " + max + " durability");
            int chance = BehaviorFlintAndTinder.ignitionChance(material.getToolDurability(),
                    material.has(MaterialProperty.FLAMMABLE), BehaviorFlintAndTinder.DEFAULT_FLINT_CHANCE);
            helper.assertTrue(chance == (steel ? 30 : 100), material.getName() + " ignition chance");
            strikeTinder(helper, player, hit, tinder);
            if (steel) {
                helper.assertTrue(tinder.getDamageValue() == 100, "steel pays one click even if ignition fails");
            } else {
                helper.assertTrue(level.getBlockState(pos.above()).is(Blocks.FIRE) && tinder.isEmpty(),
                        material.getName() + " must light a fire and break on the first strike");
            }
        }

        // An existing striker already used once under the 1600-durability fallback.
        var worn = GTToolItem.create(GTToolType.FLINT_AND_TINDER, GT6Materials.Compounds.Phosphorus, flint);
//? if >=1.21.1 {
        /*worn.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, 1600);
        worn.set(net.minecraft.core.component.DataComponents.DAMAGE, 100);
*///?} else {
        worn.getOrCreateTag().putInt("Damage", 100);
//?}
        helper.assertTrue(worn.getMaxDamage() == 1 && !GTToolHelper.isUsable(worn),
                "old wear exceeds the recomputed striker durability");
        strikeTinder(helper, player, hit, worn);
        helper.assertTrue(worn.isEmpty(), "a worn striker cannot survive another click");
        helper.succeed();
    }

    private static void strikeTinder(GameTestHelper helper, ServerPlayer player, BlockHitResult hit, ItemStack tinder) {
        var level = helper.getLevel();
        level.setBlockAndUpdate(hit.getBlockPos().above(), Blocks.AIR.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, tinder);
        var result = player.gameMode.useItemOn(player, level, tinder, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(result.consumesAction(), "striking an unobstructed stone face must consume the click");
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void handDrillSapHoleCostsTenDurabilityInMainHand(GameTestHelper helper) {
        assertSapHoleCostsTenDurability(helper, InteractionHand.MAIN_HAND);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void handDrillSapHoleCostsTenDurabilityInOffHand(GameTestHelper helper) {
        assertSapHoleCostsTenDurability(helper, InteractionHand.OFF_HAND);
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void cuttingToolsHarvestGrassAndFerns(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivalPlayer(helper);
        BlockPos lower = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(lower.below(), Blocks.DIRT.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(lower));
        Item grass = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "grass_2"));
        helper.assertTrue(grass != Items.AIR, "cut grass is registered");
        Block shortGrass = Mc.shortGrassBlock();

        for (GTToolType type : new GTToolType[] {
                GTToolType.KNIFE, GTToolType.SWORD, GTToolType.SENSE, GTToolType.POCKET_KNIFE
        }) {
            ItemStack tool = GTToolItem.create(type, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            helper.assertTrue(tool.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 0.0F,
                    type + " still cannot mine stone");
            assertCutsPlant(helper, player, lower, shortGrass, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.FERN, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.TALL_GRASS, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.TALL_GRASS, true, grass);
            assertCutsPlant(helper, player, lower, Blocks.LARGE_FERN, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.LARGE_FERN, true, grass);
        }
        helper.succeed();
    }

    private static void assertCutsPlant(GameTestHelper helper, ServerPlayer player, BlockPos lower,
                                        Block plant, boolean strikeUpper, Item grass) {
        ServerLevel level = helper.getLevel();
        boolean doublePlant = plant instanceof DoublePlantBlock;
        if (doublePlant) {
            DoublePlantBlock.placeAt(level, plant.defaultBlockState(), lower, Block.UPDATE_ALL);
        } else {
            level.setBlockAndUpdate(lower, plant.defaultBlockState());
        }
        BlockPos strikePos = strikeUpper ? lower.above() : lower;
        BlockState state = level.getBlockState(strikePos);
        String action = player.getMainHandItem().getDescriptionId() + " cutting " + state;
        helper.assertTrue(state.is(plant), action + " starts with a planted block");
        helper.assertTrue(state.getDestroyProgress(player, level, strikePos) >= 1.0F,
                action + " reaches full break progress on the first hit");

        AABB dropArea = new AABB(lower).inflate(1.0D);
        int previousCount = countRecoveredItem(level, player, dropArea, grass);
        startBlockBreak(player, level, strikePos);

        helper.assertTrue(level.getBlockState(lower).isAir() && level.getBlockState(lower.above()).isAir(),
                action + " removes the entire plant");
        helper.assertTrue(countRecoveredItem(level, player, dropArea, grass) - previousCount == (doublePlant ? 2 : 1),
                action + " yields one cut grass per half");
    }

    private static int countRecoveredItem(ServerLevel level, ServerPlayer player, AABB dropArea, Item item) {
        return player.getInventory().countItem(item)
                + level.getEntitiesOfClass(ItemEntity.class, dropArea, entity -> entity.getItem().is(item)).stream()
                        .mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void everydayBlocksBreakWithoutToolWearOrPower(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(pos));
        var steel = GT6Materials.Compounds.Steel;
        ItemStack wrench = GTToolItem.create(GTToolType.WRENCH, steel, GT6Materials.Woods.Spruce);
        var electricWrench = GTElectricItems.ELECTRIC_WRENCH.get();
        ItemStack unchargedWrench = electricWrench.assembled(steel, 1024);
        ItemStack chargedWrench = electricWrench.assembledCharged(steel, 1024);
        helper.assertFalse(electricWrench.isPoweredUsable(unchargedWrench), "the empty wrench cannot use power");
        helper.assertTrue(electricWrench.isPoweredUsable(chargedWrench), "the charged wrench can use power");

        for (ItemStack tool : new ItemStack[] {wrench, unchargedWrench, chargedWrench}) {
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            String toolName = tool.getDescriptionId();
            long charge = storedCharge(tool);
            int damage = tool.getDamageValue();
            BlockState torch = Blocks.TORCH.defaultBlockState();
            level.setBlockAndUpdate(pos, torch);
            helper.assertTrue(torch.getDestroyProgress(player, level, pos) >= 1.0F,
                    toolName + " can break a torch on the first hit");
            startBlockBreak(player, level, pos);
            helper.assertTrue(level.getBlockState(pos).isAir(), toolName + " breaks the torch");

            BlockState skull = Blocks.SKELETON_SKULL.defaultBlockState();
            level.setBlockAndUpdate(pos, skull);
            helper.assertTrue(skull.getDestroySpeed(level, pos) > 0.0F
                            && skull.getDestroyProgress(player, level, pos) > 0.0F,
                    toolName + " can mine a skull with positive hardness");
            helper.assertTrue(player.gameMode.destroyBlock(pos) && level.getBlockState(pos).isAir(),
                    toolName + " breaks the skull");
            helper.assertTrue(tool.getDamageValue() == damage && storedCharge(tool) == charge,
                    toolName + " takes no damage and spends no charge");
        }
        helper.succeed();
    }

    private static void startBlockBreak(ServerPlayer player, ServerLevel level, BlockPos pos) {
        player.gameMode.handleBlockBreakAction(pos, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK,
                Direction.NORTH, level.getMaxBuildHeight(), 0);
    }

    private static long storedCharge(ItemStack stack) {
        return stack.getItem() instanceof ElectricToolItem electric
                ? electric.getEnergyStored(stack, GregTechTags.Energy.EU) : 0L;
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void serverHarvestEnforcesToolTypeAndQuality(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var steel = GT6Materials.Compounds.Steel;
        var adamantium = GT6Materials.Elements.Ad;
        var handle = GT6Materials.Woods.Spruce;

        // Under-quality and wrong-tool attempts are canceled by server harvest events.
        assertRejectedBlockBreak(helper, player, pos, "smelting_crucible_ad",
                GTToolItem.create(GTToolType.WRENCH, steel, handle));
        assertRejectedBlockBreak(helper, player, pos, "mixer_bronze",
                GTToolItem.create(GTToolType.PICKAXE, adamantium, handle));
        assertRejectedBlockBreak(helper, player, pos, "cable_01_tungsten",
                GTToolItem.create(GTToolType.WIRE_CUTTER, GT6Materials.Elements.Cu, handle));
        assertRejectedBlockBreak(helper, player, pos, "pipe_medium_steel", new ItemStack(Items.WOODEN_AXE));

        // Matching tools (including MV powered +1 quality bonus and material-selected pipe tools) recover the block.
        assertRecoveredBlock(helper, player, pos, "smelting_crucible_ad",
                GTToolItem.create(GTToolType.PICKAXE, adamantium, handle));
        assertRecoveredBlock(helper, player, pos, "steam_boiler_titanium",
                GTElectricItems.get("electric_wrench_mv").assembledCharged(steel, 128_000));
        assertRecoveredBlock(helper, player, pos, "cable_01_tungsten",
                GTToolItem.create(GTToolType.WIRE_CUTTER, adamantium, handle));
        assertRecoveredBlock(helper, player, pos, "pipe_medium_steel",
                GTToolItem.create(GTToolType.WRENCH, steel, handle));
        assertRecoveredBlock(helper, player, pos, "pipe_medium_rubber", new ItemStack(Items.SHEARS));
        helper.succeed();
    }

    private static void assertRejectedBlockBreak(
            GameTestHelper helper, ServerPlayer player, BlockPos pos, String id, ItemStack tool) {
        ServerLevel level = helper.getLevel();
        BlockState state = placeHarvestTarget(helper, pos, id);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        String action = tool.getDescriptionId() + " breaking " + id;
        helper.assertFalse(state.canHarvestBlock(level, pos, player), action + " cannot recover the block");
        helper.assertTrue(state.getDestroyProgress(player, level, pos) == 0.0F, action + " has zero progress");
        helper.assertFalse(player.gameMode.destroyBlock(pos), action + " is rejected by the server");
        helper.assertTrue(level.getBlockState(pos).is(state.getBlock()), action + " leaves the block in place");
    }

    private static void assertRecoveredBlock(
            GameTestHelper helper, ServerPlayer player, BlockPos pos, String id, ItemStack tool) {
        ServerLevel level = helper.getLevel();
        BlockState state = placeHarvestTarget(helper, pos, id);
        player.setItemInHand(InteractionHand.MAIN_HAND, tool);
        String action = tool.getDescriptionId() + " breaking " + id;
        helper.assertTrue(state.getDestroyProgress(player, level, pos) > 0.0F, action + " has positive progress");
        helper.assertTrue(state.canHarvestBlock(level, pos, player), action + " can recover the block");
        Item item = state.getBlock().asItem();
        AABB dropArea = new AABB(pos).inflate(1.0D);
        int previousCount = countRecoveredItem(level, player, dropArea, item);
        helper.assertTrue(player.gameMode.destroyBlock(pos), action + " is accepted by the server");
        helper.assertTrue(level.getBlockState(pos).isAir(), action + " removes the block");
        helper.assertTrue(countRecoveredItem(level, player, dropArea, item) - previousCount == 1,
                action + " recovers exactly one block");
    }

    private static BlockState placeHarvestTarget(GameTestHelper helper, BlockPos pos, String id) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
        helper.assertTrue(block != Blocks.AIR, id + " is registered");
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        BlockState state = level.getBlockState(pos);
        helper.assertTrue(state.is(block), id + " was placed");
        return state;
    }

    /** GT6 {@code BlockTreeLogA} drills the sap hole for a 1000 return, i.e. ten durability. */
    private static void assertSapHoleCostsTenDurability(GameTestHelper helper, InteractionHand hand) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        Block hole = GTTreeHoles.hole(WoodSpecies.MAPLE);
        helper.assertTrue(hole != null, "maple logs have a sap hole");
        WoodLogBlock log = GTWoods.log(WoodSpecies.MAPLE);
        BlockState state = log.defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        ItemStack drill = GTToolItem.create(
                GTToolType.HAND_DRILL, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        helper.assertTrue(GTToolHelper.matchesTool(drill, GTToolType.HAND_DRILL),
                "the hand drill fixture has tool stats");
        ServerPlayer player = survivalPlayer(helper);
        player.setItemInHand(hand, drill);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.NORTH, pos, false);

        InteractionResult result = Mc.useBlock(state, drill, level, pos, player, hand, hit);

        helper.assertTrue(result.consumesAction(), "the hand drill drills the log");
        helper.assertTrue(level.getBlockState(pos).is(hole), "the log becomes its sap hole");
        helper.assertTrue(drill.getDamageValue() == SAP_HOLE_DURABILITY,
                "drilling costs ten GT tool durability, not one vanilla point");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void pocketToolModeSwitchKeepsDamageNameAndMaterial(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        var steel = GT6Materials.Compounds.Steel;
        ItemStack pocket = GTToolItem.create(
                GTToolType.POCKET_MULTITOOL, steel, GT6Materials.Woods.Spruce);
        helper.assertTrue(pocket.getItem() instanceof PocketToolItem, "the pocket tools are registered");
        pocket.setDamageValue(POCKET_DAMAGE);
        setCustomName(pocket, POCKET_NAME);
        enchantMending(level, pocket);
        ServerPlayer player = survivalPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, pocket);
        player.setShiftKeyDown(true);
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        UseOnContext context = new UseOnContext(level, player, InteractionHand.MAIN_HAND,
                player.getItemInHand(InteractionHand.MAIN_HAND), hit);

        InteractionResult result = ((PocketToolItem) pocket.getItem()).onItemUseFirst(pocket, context);

        helper.assertTrue(result.consumesAction(), "shift-clicking a block switches the pocket mode");
        ItemStack next = player.getItemInHand(InteractionHand.MAIN_HAND);
        helper.assertTrue(next.getItem() == GTToolItems.get(GTToolType.POCKET_KNIFE),
                "the pocket multitool switches to the pocket knife");
        helper.assertTrue(next.getDamageValue() == POCKET_DAMAGE, "the switch keeps the tool's damage");
        helper.assertTrue(next.getHoverName().getString().equals(POCKET_NAME),
                "the switch keeps the custom name");
        helper.assertTrue(GTToolHelper.getHead(next) == steel, "the switch keeps the head material");
        helper.assertTrue(mendingLevel(level, next) > 0, "the switch keeps the player's enchantment");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void dynamiteSubstratesAcceptSoilAndOresButNotBedrock(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        assertDrillable(helper, level, pos, Blocks.GRASS_BLOCK.defaultBlockState(), "grass block");
        assertDrillable(helper, level, pos, Blocks.DIRT.defaultBlockState(), "dirt");
        assertDrillable(helper, level, pos, Blocks.GRAVEL.defaultBlockState(), "gravel");
        assertDrillable(helper, level, pos, Blocks.CLAY.defaultBlockState(), "clay");
        assertDrillable(helper, level, pos, Blocks.IRON_ORE.defaultBlockState(), "vanilla iron ore");
        Block gtGrass = firstBlock(GTGrassBlock.class);
        helper.assertTrue(gtGrass != null, "GT grass blocks are registered");
        assertDrillable(helper, level, pos, gtGrass.defaultBlockState(), "GT grass block");
        Block diggable = firstBlock(DiggableBlock.class);
        helper.assertTrue(diggable != null, "diggable surface blocks are registered");
        assertDrillable(helper, level, pos, diggable.defaultBlockState(), "diggable surface block");

        level.setBlockAndUpdate(pos, Blocks.BEDROCK.defaultBlockState());
        helper.assertFalse(DynamiteSubstrates.canDrill(level, pos), "bedrock never carries dynamite");
        Block ore = firstBlock(OreBlock.class);
        helper.assertTrue(ore != null, "GT ores are registered");
        level.setBlockAndUpdate(pos, ((OreBlock) ore).stateFor(OreHostStone.BEDROCK));
        helper.assertFalse(DynamiteSubstrates.canDrill(level, pos),
                "bedrock-host ores never carry dynamite");
        helper.succeed();
    }

    private static void assertDrillable(GameTestHelper helper, ServerLevel level, BlockPos pos,
                                        BlockState state, String what) {
        level.setBlockAndUpdate(pos, state);
        helper.assertTrue(DynamiteSubstrates.canDrill(level, pos), what + " carries dynamite");
    }

    private static Block firstBlock(Class<? extends Block> type) {
        for (Block block : BuiltInRegistries.BLOCK) if (type.isInstance(block)) return block;
        return null;
    }

    /** A real server player in survival mode, so the creative and use gates behave as in play. */
    static ServerPlayer survivalPlayer(GameTestHelper helper) {
        return TestGameCompat.serverPlayer(helper.getLevel(), "tool-parity-test", GameType.SURVIVAL);
    }

    private static void setCustomName(ItemStack stack, String name) {
        Mc.setCustomName(stack, Component.literal(name));
    }

    private static void enchantMending(ServerLevel level, ItemStack stack) {
        EnchantmentCompat.upgradeAll(stack, Map.of(Mc.id("minecraft", "mending"), 1), level.registryAccess());
    }

    private static int mendingLevel(ServerLevel level, ItemStack stack) {
        return EnchantmentCompat.level(stack, "mending", level);
    }
}
