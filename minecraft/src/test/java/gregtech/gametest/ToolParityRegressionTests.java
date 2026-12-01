package gregtech.gametest;

import gregtech.content.block.GTGrassBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.misc.DiggableBlock;
import gregtech.content.block.wood.WoodLogBlock;
import gregtech.content.block.wood.WoodSpecies;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.generated.GT6Materials;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.PocketToolItem;
import gregtech.content.registry.GTBumbleBlocks;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTTreeHoles;
import gregtech.content.registry.GTToolItems;
import gregtech.content.registry.GTWoods;
import gregtech.content.tool.DynamiteSubstrates;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.function.Consumer;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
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
    private static final String[] ADAMANTIUM_SMELTERY = {
            "smelting_crucible_ad", "mold_ad", "mold_basin_ad", "crucible_crossing_ad", "crucible_faucet_ad"
    };

    private ToolParityRegressionTests() {}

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
        for (GTToolType type : new GTToolType[] {
                GTToolType.KNIFE, GTToolType.SWORD, GTToolType.SENSE, GTToolType.POCKET_KNIFE
        }) {
            ItemStack tool = GTToolItem.create(type, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            helper.assertTrue(tool.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 0.0F,
                    type + " still cannot mine stone");
            assertCutsPlant(helper, player, lower, shortGrass(), false, grass);
            assertCutsPlant(helper, player, lower, Blocks.FERN, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.TALL_GRASS, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.TALL_GRASS, true, grass);
            assertCutsPlant(helper, player, lower, Blocks.LARGE_FERN, false, grass);
            assertCutsPlant(helper, player, lower, Blocks.LARGE_FERN, true, grass);
        }
        helper.succeed();
    }

    private static Block shortGrass() {
        //? if >=1.21.1 {
        /*return Blocks.SHORT_GRASS;
        *///?} else {
        return Blocks.GRASS;
        //?}
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void rejectedGrassBreaksPreserveThePlantAndTool(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var lower = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(lower.below(), Blocks.DIRT.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(lower));
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        var knife = GTToolHelper.displayTool(GTToolType.KNIFE);
        Consumer<PlayerEvent.HarvestCheck> denyKnife = event -> {
            if (event.getEntity() == player && player.getMainHandItem() == knife
                    && (event.getTargetBlock().is(shortGrass()) || event.getTargetBlock().is(Blocks.TALL_GRASS))) {
                event.setCanHarvest(false);
            }
        };
        //? if >=1.21.1 {
        /*var bus = NeoForge.EVENT_BUS;
        *///?} else {
        var bus = MinecraftForge.EVENT_BUS;
        //?}
        bus.addListener(EventPriority.LOWEST, false, PlayerEvent.HarvestCheck.class, denyKnife);
        try {
            for (var plant : new Block[] {shortGrass(), Blocks.TALL_GRASS}) {
                boolean tall = plant == Blocks.TALL_GRASS;
                if (tall) DoublePlantBlock.placeAt(level, plant.defaultBlockState(), lower, Block.UPDATE_ALL);
                else level.setBlockAndUpdate(lower, plant.defaultBlockState());
                var target = tall ? lower.above() : lower;
                for (var tool : new ItemStack[] {wrench, knife}) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                    int damage = tool.getDamageValue();
                    startBlockBreak(player, level, target);
                    helper.assertTrue(level.getBlockState(lower).is(plant) && level.getBlockState(target).is(plant),
                            tool + " leaves " + plant + " intact when attacked");
                    helper.assertFalse(player.gameMode.destroyBlock(target), tool + " cannot finish breaking " + plant);
                    helper.assertTrue(level.getBlockState(lower).is(plant) && level.getBlockState(target).is(plant),
                            "A direct server break also preserves the whole plant");
                    helper.assertTrue(tool.getDamageValue() == damage, "A rejected break does not wear the held tool");
                }
            }
            helper.assertTrue(player.getInventory().items.stream().allMatch(stack -> stack.isEmpty() || stack == knife)
                            && level.getEntitiesOfClass(ItemEntity.class, new AABB(lower).inflate(1)).isEmpty(),
                    "Rejected grass breaks produce no items in the inventory or in the world");
        } finally {
            bus.unregister(denyKnife);
            player.discard();
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void ordinaryGrassBreaksPreserveNativeLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = survivalPlayer(helper);
        var lower = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(lower.below(), Blocks.DIRT.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(lower));
        var grass = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "grass_2"));
        var area = new AABB(lower).inflate(1);
        try {
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.SHEARS));
            level.setBlockAndUpdate(lower, shortGrass().defaultBlockState());
            startBlockBreak(player, level, lower);
            helper.assertTrue(level.isEmptyBlock(lower) && countRecoveredItem(level, player, area, shortGrass().asItem()) == 1,
                    "Vanilla shears recover the short grass block");
            for (var tool : new ItemStack[] {ItemStack.EMPTY, GTToolHelper.displayTool(GTToolType.AXE)}) {
                player.setItemInHand(InteractionHand.MAIN_HAND, tool);
                DoublePlantBlock.placeAt(level, Blocks.TALL_GRASS.defaultBlockState(), lower, Block.UPDATE_ALL);
                startBlockBreak(player, level, lower.above());
                helper.assertTrue(level.isEmptyBlock(lower) && level.isEmptyBlock(lower.above()),
                        tool + " clears both halves of tall grass");
            }
            helper.assertTrue(countRecoveredItem(level, player, area, grass) == 0,
                    "Clearing with shears, an empty hand or an axe does not yield GT cut grass");
        } finally {
            player.discard();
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
    public static void manualToolsKeepTheirHarvestTargets(GameTestHelper helper) {
        assertHarvestTargets(helper, GTToolType.SWORD, Blocks.COBWEB, Blocks.WHITE_WOOL, Blocks.OAK_LEAVES);
        assertHarvestTargets(helper, GTToolType.KNIFE, Blocks.COBWEB, Blocks.WHITE_WOOL, Blocks.OAK_LEAVES);
        assertHarvestTargets(helper, GTToolType.SENSE, Blocks.OAK_LEAVES, Blocks.WHEAT);
        assertHarvestTargets(helper, GTToolType.SAW, Blocks.IRON_BARS, Blocks.ICE, Blocks.OAK_LEAVES);
        assertHarvestTargets(helper, GTToolType.FILE, Blocks.IRON_BARS);
        assertHarvestTargets(helper, GTToolType.CROWBAR, Blocks.RAIL, Blocks.IRON_BLOCK);
        assertHarvestTargets(helper, GTToolType.UNIVERSAL_SPADE, Blocks.RAIL, Blocks.IRON_BLOCK);
        assertHarvestTargets(helper, GTToolType.SCISSORS, Blocks.WHITE_WOOL, Blocks.COBWEB, Blocks.VINE);
        assertHarvestTargets(helper, GTToolType.BRANCH_CUTTER, Blocks.OAK_LEAVES, Blocks.VINE);
        assertHarvestTargets(helper, GTToolType.PLOW, Blocks.SNOW_BLOCK);
        assertHarvestTargets(helper, GTToolType.CHISEL, Blocks.STONE);
        assertHarvestTargets(helper, GTToolType.SCOOP, GTBumbleBlocks.hive(DyeColor.YELLOW));
        assertHarvestTargets(helper, GTToolType.CLUB, Blocks.STONE);
        ItemStack sense = GTToolItem.create(GTToolType.SENSE, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        BlockState lilyPad = Blocks.LILY_PAD.defaultBlockState();
        helper.assertTrue(sense.getDestroySpeed(lilyPad) == 0.0F && !sense.isCorrectToolForDrops(lilyPad),
                "the sense excludes lily pads");
        helper.succeed();
    }

    private static void assertHarvestTargets(GameTestHelper helper, GTToolType type, Block... blocks) {
        ItemStack tool = GTToolItem.create(type, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        helper.assertTrue(GTToolHelper.isUsable(tool), type + " is available");
        for (Block block : blocks) {
            BlockState state = block.defaultBlockState();
            helper.assertTrue(tool.getDestroySpeed(state) > 0.0F && tool.isCorrectToolForDrops(state),
                    type + " can mine and harvest " + block);
        }
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void machineDismantlingRequiresWrenchQuality(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        ItemStack steel = GTToolItem.create(
                GTToolType.WRENCH, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        ItemStack adamantium = GTToolItem.create(
                GTToolType.WRENCH, GT6Materials.Elements.Ad, GT6Materials.Woods.Spruce);

        for (String id : ADAMANTIUM_SMELTERY) {
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
            BlockState state = block.defaultBlockState();
            level.setBlockAndUpdate(pos, state);
            player.setItemInHand(InteractionHand.MAIN_HAND, steel);
            helper.assertFalse(state.canHarvestBlock(level, pos, player), id + " rejects the low-quality wrench");
            helper.assertTrue(state.getDestroyProgress(player, level, pos) == 0.0F,
                    id + " gives the low-quality wrench zero progress");
            helper.assertFalse(player.gameMode.destroyBlock(pos), id + " rejects the server-side break");
            helper.assertTrue(level.getBlockState(pos).is(block), id + " remains in the world");

            player.setItemInHand(InteractionHand.MAIN_HAND, adamantium);
            helper.assertTrue(state.canHarvestBlock(level, pos, player)
                    && state.getDestroyProgress(player, level, pos) > 0.0F,
                    id + " accepts a wrench of sufficient quality at all harvest checks");
            helper.assertTrue(player.gameMode.destroyBlock(pos), id + " can be dismantled");
            helper.assertTrue(player.getInventory().countItem(block.asItem()) > 0, id + " is recovered");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void pickaxesRespectMachineTargetsAndQuality(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        ItemStack wood = new ItemStack(Items.WOODEN_PICKAXE);
        ItemStack steel = GTToolItem.create(
                GTToolType.PICKAXE, GT6Materials.Compounds.Steel, GT6Materials.Woods.Spruce);
        ItemStack adamantium = GTToolItem.create(
                GTToolType.PICKAXE, GT6Materials.Elements.Ad, GT6Materials.Woods.Spruce);

        assertRejectedBlockBreak(helper, player, pos, "smelting_crucible_ad", wood);
        assertRejectedBlockBreak(helper, player, pos, "smelting_crucible_ad", steel);
        assertRejectedBlockBreak(helper, player, pos, "mixer_bronze", wood);
        assertRejectedBlockBreak(helper, player, pos, "mixer_bronze", adamantium);
        assertRecoveredBlock(helper, player, pos, "smelting_crucible_steel", new ItemStack(Items.DIAMOND_PICKAXE));
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void smelteryToolsRecoverTheirTargets(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var adamantium = GT6Materials.Elements.Ad;
        ItemStack pickaxe = GTToolItem.create(GTToolType.PICKAXE, adamantium, GT6Materials.Woods.Spruce);
        ItemStack drill = GTElectricItems.get("electric_mining_drill_hv").assembledCharged(adamantium, 128_000);
        ItemStack wrench = GTElectricItems.get("electric_wrench_hv").assembledCharged(adamantium, 128_000);

        for (String id : ADAMANTIUM_SMELTERY) {
            assertRecoveredBlock(helper, player, pos, id, pickaxe);
            assertRecoveredBlock(helper, player, pos, id, drill);
        }
        assertRejectedBlockBreak(helper, player, pos, "smelting_crucible_ad", wrench);
        assertRejectedBlockBreak(helper, player, pos, "mold_basin_ad", wrench);
        assertRejectedBlockBreak(helper, player, pos, "crucible_crossing_ad", wrench);
        assertRecoveredBlock(helper, player, pos, "mold_ad", wrench);
        assertRecoveredBlock(helper, player, pos, "crucible_faucet_ad", wrench);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void poweredToolQualityBonusAppliesToDrops(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        ItemStack wrench = GTElectricItems.get("electric_wrench_mv")
                .assembledCharged(GT6Materials.Compounds.Steel, 128_000);
        ItemStack drill = GTElectricItems.get("electric_mining_drill_mv")
                .assembledCharged(GT6Materials.Elements.Ti, 128_000);

        assertRecoveredBlock(helper, player, pos, "steam_boiler_titanium", wrench);
        assertRecoveredBlock(helper, player, pos, "block_ingot_iridium", drill);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void alternativeToolsRespectMaterialQuality(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var steel = GT6Materials.Compounds.Steel;
        var adamantium = GT6Materials.Elements.Ad;
        var handle = GT6Materials.Woods.Spruce;
        assertRejectedBlockBreak(helper, player, pos, "bars_tungsten_steel",
                GTToolItem.create(GTToolType.POCKET_FILE, steel, handle));
        assertRecoveredBlock(helper, player, pos, "bars_tungsten_steel",
                GTToolItem.create(GTToolType.POCKET_FILE, adamantium, handle));
        assertRecoveredBlock(helper, player, pos, "casing_machine_titanium",
                GTToolItem.create(GTToolType.WRENCH, adamantium, handle));
        assertRecoveredBlock(helper, player, pos, "casing_machine_titanium",
                GTElectricItems.get("electric_wrench_mv").assembledCharged(steel, 128_000));
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void wiresRequireCuttersOfTheRightQuality(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var titanium = GT6Materials.Elements.Ti;
        var copper = GT6Materials.Elements.Cu;
        var handle = GT6Materials.Woods.Spruce;
        ItemStack copperCutter = GTToolItem.create(GTToolType.WIRE_CUTTER, copper, handle);
        ItemStack copperPocketCutter = GTToolItem.create(GTToolType.POCKET_WIRE_CUTTER, copper, handle);
        ItemStack titaniumCutter = GTToolItem.create(GTToolType.WIRE_CUTTER, titanium, handle);
        ItemStack titaniumPocketCutter = GTToolItem.create(GTToolType.POCKET_WIRE_CUTTER, titanium, handle);

        for (String id : new String[] {"laser_fiber_wire", "logistics_wire", "long_dist_wire_tungsten"}) {
            assertRejectedBlockBreak(helper, player, pos, id, copperCutter);
            assertRejectedBlockBreak(helper, player, pos, id, copperPocketCutter);
            assertRecoveredBlock(helper, player, pos, id, titaniumCutter);
            assertRecoveredBlock(helper, player, pos, id, titaniumPocketCutter);
        }
        assertRejectedBlockBreak(helper, player, pos, "cable_01_tungsten", ItemStack.EMPTY);
        assertRejectedBlockBreak(helper, player, pos, "cable_01_tungsten", copperCutter);
        assertRecoveredBlock(helper, player, pos, "cable_01_tungsten",
                GTToolItem.create(GTToolType.WIRE_CUTTER, GT6Materials.Elements.Ad, handle));
        assertRejectedBlockBreak(helper, player, pos, "wire_01_redalloy", ItemStack.EMPTY);
        assertRecoveredBlock(helper, player, pos, "wire_01_redalloy", titaniumCutter);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 20)
    public static void pipeMaterialsSelectTheirOwnHarvestTools(GameTestHelper helper) {
        ServerPlayer player = survivalPlayer(helper);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var steel = GT6Materials.Compounds.Steel;
        var handle = GT6Materials.Woods.Spruce;
        ItemStack saw = GTToolItem.create(GTToolType.SAW, steel, handle);
        ItemStack axe = new ItemStack(Items.WOODEN_AXE);
        ItemStack wrench = GTToolItem.create(GTToolType.WRENCH, steel, handle);
        assertRejectedBlockBreak(helper, player, pos, "pipe_medium_ironwood", axe);
        assertRejectedBlockBreak(helper, player, pos, "pipe_medium_ironwood",
                GTToolItem.create(GTToolType.AXE, GT6Materials.Elements.Cu, handle));
        assertRecoveredBlock(helper, player, pos, "pipe_medium_ironwood", saw);
        assertRecoveredBlock(helper, player, pos, "pipe_medium_plastic", saw);
        assertRejectedBlockBreak(helper, player, pos, "pipe_medium_rubber", axe);
        assertRecoveredBlock(helper, player, pos, "pipe_medium_rubber", new ItemStack(Items.SHEARS));
        assertRecoveredBlock(helper, player, pos, "pipe_medium_wood", ItemStack.EMPTY);
        assertRejectedBlockBreak(helper, player, pos, "pipe_medium_steel", ItemStack.EMPTY);
        assertRejectedBlockBreak(helper, player, pos, "pipe_medium_steel", axe);
        assertRecoveredBlock(helper, player, pos, "pipe_medium_steel", wrench);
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

        InteractionResult result = log.use(state, level, pos, player, hand, hit);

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
        ServerLevel level = helper.getLevel();
        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "tool-parity-test");
        var connection = new net.minecraft.network.Connection(
                net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
        new io.netty.channel.embedded.EmbeddedChannel(connection);
//? if >=1.21.1 {
        /*ServerPlayer player = new ServerPlayer(level.getServer(), level, profile,
                net.minecraft.server.level.ClientInformation.createDefault());
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(
                level.getServer(), connection, player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false)) {
*///?} else {
        ServerPlayer player = new ServerPlayer(level.getServer(), level, profile);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(
                level.getServer(), connection, player) {
//?}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet,
                                       net.minecraft.network.PacketSendListener listener) {}
        };
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void setCustomName(ItemStack stack, String name) {
//? if >=1.21.1 {
        /*stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
*///?} else {
        stack.setHoverName(Component.literal(name));
//?}
    }

    private static void enchantMending(ServerLevel level, ItemStack stack) {
//? if >=1.21.1 {
        /*var registry = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        stack.enchant(registry.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING), 1);
*///?} else {
        stack.enchant(net.minecraft.world.item.enchantment.Enchantments.MENDING, 1);
//?}
    }

    private static int mendingLevel(ServerLevel level, ItemStack stack) {
//? if >=1.21.1 {
        /*var registry = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                registry.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.MENDING), stack);
*///?} else {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                net.minecraft.world.item.enchantment.Enchantments.MENDING, stack);
//?}
    }
}
