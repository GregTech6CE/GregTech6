package gregtech.gametest;

import gregtech.api.material.MaterialProperty;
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
import gregtech.content.item.behavior.BehaviorFlintAndTinder;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTTreeHoles;
import gregtech.content.registry.GTToolItems;
import gregtech.content.registry.GTWoods;
import gregtech.content.tool.DynamiteSubstrates;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.bridge.platform.Mc;
import java.util.List;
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
//? if >=1.21.1 {
        /*Block shortGrass = Blocks.SHORT_GRASS;
*///?} else {
        Block shortGrass = Blocks.GRASS;
//?}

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
