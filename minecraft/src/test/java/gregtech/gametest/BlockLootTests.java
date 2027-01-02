package gregtech.gametest;

import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.BlockEntityData;
import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.bridge.stack.LootCompat;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.content.block.BlockDrops;
import gregtech.content.block.GTGrassBlock;
import gregtech.content.block.MaterialBlockLike;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.block.machine.MoldBlock;
import gregtech.content.block.machine.OriginalLargeBoilerControllerBlock;
import gregtech.content.block.misc.FilterBlockEntity;
import gregtech.content.blockentity.energy.ZpmDischargerBlockEntity;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.CreativeFluidTankBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.blockentity.misc.SandwichBlockEntity;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.cover.PanelCoverHost;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.energy.ZpmEnergy;
import gregtech.content.nuclear.ReactorPorts;
import gregtech.content.registry.GTFluidSprings;
import gregtech.content.registry.GTItemBarrels;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTSandwich;
import gregtech.content.tool.DynamiteExplosion;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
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

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class BlockLootTests {
    private BlockLootTests() {}

    private static LootParams.Builder loot(ServerLevel level, BlockPos pos, BlockEntity owner, ItemStack tool) {
        return new LootParams.Builder(level)
                .withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                .withParameter(LootContextParams.TOOL, tool)
                .withOptionalParameter(LootContextParams.BLOCK_ENTITY, owner);
    }

    // A single block can legitimately survive. Six consecutive successes at radius 128 are
    // vanishingly unlikely, while a getDrops override bypassing the table succeeds every time.
    private static boolean decays(ServerLevel level, BlockPos pos, BlockState state, BlockEntity owner) {
        for (int i = 0; i < 6; ++i) {
            var params = loot(level, pos, owner, ItemStack.EMPTY).withParameter(LootContextParams.EXPLOSION_RADIUS, 128f);
            if (state.getDrops(params).isEmpty()) return true;
        }
        return false;
    }

    private record MachineLootFamily(Class<?> blockType, Class<?> entityType) {}

    @GameTest(template = "test_empty", batch = "block_loot", timeoutTicks = 100)
    public static void registeredMachinesUseNativeBlockLoot(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var problems = new ArrayList<String>();
        var sampledFamilies = new HashSet<MachineLootFamily>();
        int machines = 0;
        int sampled = 0;
        boolean sampledBasic = false;
        boolean sampledTank = false;
        boolean sampledMultiblock = false;
        boolean sampledCoverHost = false;
        boolean sampledShellPayload = false;
        for (var entry : BuiltInRegistries.BLOCK.entrySet()) {
            var id = entry.getKey().location();
            if (!id.getNamespace().equals("gt6ce") && !id.getNamespace().equals("gt6ce_api_test")) continue;
            var block = entry.getValue();
            if (block instanceof LiquidBlock || (block.asItem() == Items.AIR && !(block instanceof BlockDrops.Dynamic))) continue;
            if (block.getLootTable().equals(BuiltInLootTables.EMPTY)) {
                problems.add(id + ": empty block loot key");
                continue;
            }
            var tableId = Mc.id(id.getNamespace(), "blocks/" + id.getPath());
            if (LootCompat.getLootTable(level.getServer(), tableId) == LootTable.EMPTY) {
                problems.add(id + ": missing table");
                continue;
            }
            var state = block.defaultBlockState();
            if (!(block instanceof EntityBlock factory)
                    || !(factory.newBlockEntity(pos, state) instanceof MachineBlockEntity machine)) continue;
            machines++;
            var family = new MachineLootFamily(block.getClass(), machine.getClass());
            if (!id.getNamespace().equals("gt6ce_api_test") && !sampledFamilies.add(family)) continue;
            sampled++;
            sampledBasic |= machine instanceof BasicMachineBlockEntity;
            sampledTank |= machine instanceof TankBlockEntity;
            sampledMultiblock |= machine instanceof MultiblockPortBlockEntity || machine instanceof TrackedMultiblock;
            sampledCoverHost |= machine instanceof PanelCoverHost;
            sampledShellPayload |= machine instanceof MoldBlockEntity
                    || machine instanceof MaterialAnvilBlockEntity
                    || machine instanceof DustFunnelBlockEntity
                    || machine instanceof ZpmDischargerBlockEntity;
            var drops = state.getDrops(loot(level, pos, machine, ItemStack.EMPTY));
            if (drops.size() != 1 || !drops.get(0).is(block.asItem())) problems.add(id + ": missing shell " + drops);
            for (var drop : drops) {
                var data = BlockEntityData.readOrEmpty(drop);
                if (data.getAllKeys().stream().anyMatch(BlockLootTests::runtimeKey))
                    problems.add(id + ": live data " + data);
            }
            if (!decays(level, pos, state, machine)) problems.add(id + ": ignored explosion radius");
        }
        helper.assertTrue(
                machines > 0
                        && sampled > 0
                        && sampledBasic
                        && sampledTank
                        && sampledMultiblock
                        && sampledCoverHost
                        && sampledShellPayload
                        && problems.isEmpty(),
                machines
                        + " machines ("
                        + sampled
                        + " sampled families, basic="
                        + sampledBasic
                        + ", tank="
                        + sampledTank
                        + ", multiblock="
                        + sampledMultiblock
                        + ", coverHost="
                        + sampledCoverHost
                        + ", shellPayload="
                        + sampledShellPayload
                        + "), "
                        + problems.size()
                        + " loot problems: "
                        + problems.stream().limit(12).toList());
        helper.succeed();
    }

    private static boolean runtimeKey(String key) {
        return key.startsWith("gt_cover_") || key.startsWith("gt.battery_cover_") || key.startsWith("gt.logistics.cover.")
                || switch (key) {
                    case "gt.component_covers", "gt.cover.stopped", "gt.energy", "gt.inventory", "gt.active",
                            "gt.stopped", "gt.state.str", "Inventory", "Modes", "Buffer" -> true;
                    default -> false;
                };
    }

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void addonDefaultsAndReplacementTable(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        for (var path : List.of("api_condition", "fuel_api_test", "ports_api_receiver")) {
            var block = Mc.block(Mc.id("gt6ce_api_test", path));
            var state = block.defaultBlockState();
            level.setBlockAndUpdate(pos, state);
            var owner = level.getBlockEntity(pos);
            var drops = Block.getDrops(state, level, pos, owner);
            helper.assertTrue(owner != null && drops.size() == 1 && drops.get(0).is(block.asItem()),
                    path + " has no default drop: " + drops);
            if (path.equals("ports_api_receiver")) {
                var shutter = Mc.item(Mc.gregtechId("shutter_cover"));
                helper.assertTrue(owner instanceof PanelCoverHost host && host.attachCover(Direction.UP, new ItemStack(shutter)),
                        "test receiver cannot attach a cover");
                var explosion = new Explosion(level, null, pos.getX(), pos.getY(), pos.getZ(), 2, false, Explosion.BlockInteraction.DESTROY);
                helper.assertTrue(state.canDropFromExplosion(level, pos, explosion), "test receiver cannot drop");
                // The addon's bundled table must take precedence over a generated default.
                var resource = Mc.id("gt6ce_api_test", Mc.lootTableRoot() + "/blocks/ports_api_receiver.json");
                var source = level.getServer().getResourceManager().getResource(resource).orElseThrow().sourcePackId();
                var replacement = state.getDrops(loot(level, pos, owner, new ItemStack(Items.WOODEN_HOE)));
                helper.assertTrue(replacement.size() == 1 && replacement.get(0).is(Items.APPLE)
                                && !BlockEntityData.has(replacement.get(0)), "table replacement from " + source + " ignored: " + replacement);
                state.onBlockExploded(level, pos, explosion);
                helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1),
                                entity -> entity.getItem().is(shutter)).isEmpty(),
                        "a by-product should not save the missing host's cover");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void legacySpringKeepsLootFunctionsWhenConvertedToVariant(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = GTFluidSprings.FLUID_SPRING.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var owner = level.getBlockEntity(pos);
        var saved = NbtCompat.saveWithoutMetadata(owner, level.registryAccess());
        saved.putString("spring", "minecraft:lava");
        NbtCompat.loadBlockEntityWithComponents(owner, saved, level.registryAccess());
        var drops = Block.getDrops(state, level, pos, owner, null, new ItemStack(Items.WOODEN_HOE));
        helper.assertTrue(drops.size() == 1 && drops.get(0).is(GTFluidSprings.byFluid("minecraft:lava").asItem())
                        && drops.get(0).getCount() == 2 && drops.get(0).getHoverName().getString().equals("Spring test"),
                "legacy spring conversion replaced the table result: " + drops);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void silkTouchAndDynamicDropsStillUseTheirOwnRules(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var silk = new ItemStack(Items.DIAMOND_PICKAXE);
        EnchantmentCompat.upgradeAll(silk, Map.of(Mc.id("minecraft", "silk_touch"), 1), level.registryAccess());
        var grass = BuiltInRegistries.BLOCK.stream().filter(GTGrassBlock.class::isInstance).findFirst().orElseThrow();
        var dust = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof MaterialBlockLike form && form.prefix().falling())
                .findFirst().orElseThrow();
        helper.assertTrue(Block.getDrops(dust.defaultBlockState(), level, pos, null).get(0).is(dust.asItem())
                        && decays(level, pos, dust.defaultBlockState(), null),
                "falling material block must roll its loot table");
        var ore = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof OreBlock o && !o.isSmall()
                && !GTItems.getStack(MaterialPrefix.oreRaw, o.material()).isEmpty()).findFirst().orElseThrow();
        var granite = ore.defaultBlockState().setValue(OreBlock.STONE, OreHostStone.GRANITE);
        helper.assertTrue(Block.getDrops(grass.defaultBlockState(), level, pos, null).get(0).is(Items.DIRT)
                        && Block.getDrops(grass.defaultBlockState(), level, pos, null, null, silk).get(0).is(grass.asItem()),
                "grass silk touch predicate");
        var normal = Block.getDrops(granite, level, pos, null);
        var silken = Block.getDrops(granite, level, pos, null, null, silk);
        helper.assertTrue(normal.size() == 1 && normal.get(0).is(GTItems.getStack(MaterialPrefix.oreRaw, ((OreBlock) ore).material()).getItem())
                        && silken.size() == 1 && silken.get(0).is(ore.asItem())
                        && OreBlock.stoneOfStack(silken.get(0)) == OreHostStone.GRANITE && decays(level, pos, granite, null),
                "ore lost its custom drop rules or ignored explosion decay: " + normal + " / " + silken);
        for (var entry : GTItemBarrels.ALL) {
            var barrel = entry.get();
            var resource = Mc.gregtechId(Mc.lootTableRoot() + "/blocks/" + barrel.spec().id() + ".json");
            var source = level.getServer().getResourceManager().getResource(resource).orElseThrow().sourcePackId();
            helper.assertTrue(source.equals("gt6ce:block_loot"), resource + " shadowed by " + source);
            level.setBlockAndUpdate(pos, barrel.defaultBlockState());
            var storage = (MassStorageBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(storage.insert(new ItemStack(Items.IRON_INGOT, 4)) == 4, "load " + resource);
            var loose = Block.getDrops(storage.getBlockState(), level, pos, storage);
            helper.assertTrue(loose.size() == 2 && loose.stream().anyMatch(s -> s.is(barrel.asItem()))
                            && loose.stream().anyMatch(s -> s.is(Items.IRON_INGOT) && s.getCount() == 4)
                            && decays(level, pos, storage.getBlockState(), storage),
                    resource + " lost its contents or bypassed the roll: " + loose);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "block_loot")
    public static void failedLootRollCannotSpillAgainOnRemoval(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var state = GTSandwich.SANDWICH_BLOCK.get().defaultBlockState();
        level.setBlockAndUpdate(pos, state);
        var sandwich = (SandwichBlockEntity) level.getBlockEntity(pos);
        var explosion = new Explosion(level, null, pos.getX(), pos.getY(), pos.getZ(), 2, false, Explosion.BlockInteraction.DESTROY_WITH_DECAY);
        helper.assertTrue(state.canDropFromExplosion(level, pos, explosion), "missing sandwich");
        for (int i = 0; i < 6; ++i) {
            sandwich.seedBase(new ItemStack(Items.BREAD));
            var drops = state.getDrops(loot(level, pos, sandwich, ItemStack.EMPTY)
                    .withParameter(LootContextParams.EXPLOSION_RADIUS, 128f));
            if (drops.isEmpty()) break;
            helper.assertTrue(i < 5, "sandwich never decayed");
        }
        state.onBlockExploded(level, pos, explosion);
        helper.assertTrue(level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(),
                "removal reissued an unsuccessful sandwich roll");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "block_loot", timeoutTicks = 100)
    public static void portableSettingsRoundTripBeforeAndAfterRemoval(GameTestHelper helper) {
        var player = ToolParityRegressionTests.survivalPlayer(helper);
        var pos = helper.absolutePos(new BlockPos(3, 2, 3));
        player.setPos(Vec3.atBottomCenterOf(pos.offset(2, 0, 2)));
        try {
            var boiler = BuiltInRegistries.BLOCK.stream()
                    .filter(b -> b instanceof OriginalLargeBoilerControllerBlock lb && lb.variant().originalId() == 17201)
                    .findFirst().orElseThrow();
            var mold = BuiltInRegistries.BLOCK.stream().filter(MoldBlock.class::isInstance).findFirst().orElseThrow();
            for (boolean dynamite : List.of(false, true)) {
                for (var block : List.of(boiler, mold, Mc.block(Mc.gregtechId("heat_exchanger_main")),
                        Mc.block(Mc.gregtechId("advanced_crafting_table")), Mc.block(Mc.gregtechId("charging_crafting_table")),
                        Mc.block(Mc.gregtechId("drum_steel")), Mc.block(Mc.gregtechId("logistics_tank")),
                        Mc.block(Mc.gregtechId("creative_fluid_tank")),
                        Mc.block(Mc.gregtechId("reactor_core")), Mc.block(Mc.gregtechId("reactor_core_2x2")),
                        Mc.block(Mc.gregtechId("anvil_bronze")), Mc.block(Mc.gregtechId("dust_funnel")),
                        Mc.block(Mc.gregtechId("filter_items_fluids")), Mc.block(Mc.gregtechId("zpm_discharger_advanced")))) {
                    roundTrip(helper, player, pos, block, dynamite);
                }
            }
        } finally {
            player.discard();
        }
        helper.succeed();
    }

    private static void roundTrip(GameTestHelper helper, ServerPlayer player, BlockPos pos, Block block, boolean dynamite) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var name = Mc.blockId(block).getPath();
        var label = name + (dynamite ? " (GT dynamite)" : " (player)");
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var owner = level.getBlockEntity(pos);
        var saved = NbtCompat.saveWithoutMetadata(owner, lookup);
        var reactor = block.defaultBlockState().hasProperty(ReactorPorts.HOT);
        if (reactor) {
            level.setBlockAndUpdate(pos, block.defaultBlockState()
                    .setValue(ReactorPorts.HOT, Direction.EAST).setValue(ReactorPorts.COLD, Direction.NORTH));
        } else if (owner instanceof MoldBlockEntity mold) {
            helper.assertTrue(mold.setDungeonShape(MoldBlockEntity.randomDungeonShape(level.random)), "carve mold");
        } else if (owner instanceof ZpmDischargerBlockEntity zpm) {
            helper.assertTrue(zpm.inventory().insertItem(0, ZpmEnergy.charged(), false).isEmpty(), "load ZPM");
        } else if (owner instanceof CreativeFluidTankBlockEntity creative) {
            creative.setLockedFluid(FluidAmount.of(Fluids.WATER, 1000));
            creative.toggleAutoOutput();
        } else if (owner instanceof TankBlockEntity tank) {
            saved.putLong("gt.temperature", 340);
            NbtCompat.loadBlockEntityWithComponents(owner, saved, lookup);
            helper.assertTrue(tank.fill(FluidAmount.of(Fluids.WATER, 360), GTFluidHandler.FluidAction.EXECUTE) == 360, label);
            tank.toggleAutoOutput();
            tank.toggleSoftHammerState();
        } else if (owner instanceof FilterBlockEntity filter) {
            filter.toggleMode();
            filter.setTemplate(0, new ItemStack(Items.PAPER));
        } else {
            switch (name) {
                case "dust_funnel" -> saved.putInt("gt.mode", 3);
                case "anvil_bronze" -> saved.putLong("gt.durability", 128);
                case "heat_exchanger_main" -> {
                    saved.putShort("gt.eff", (short) 8700);
                    saved.putLong("gt.energy", 100);
                }
                case "advanced_crafting_table", "charging_crafting_table" -> {
                    var refunds = new ListTag();
                    refunds.add(NbtCompat.saveFluid(FluidAmount.of(Fluids.WATER, 360), lookup));
                    saved.put("gt.crafting.refunds", refunds);
                }
                default -> saved.putInt("gt.efficiency", 8700);
            }
            NbtCompat.loadBlockEntityWithComponents(owner, saved, lookup);
        }
        var state = level.getBlockState(pos);
        var preview = Block.getDrops(state, level, pos, owner).get(0);
        var expected = BlockEntityData.readOrEmpty(preview);
        expected.remove("id");
        // Reactors retain their ports as block state, never in a block entity payload.
        helper.assertTrue((reactor ? expected.isEmpty() : !expected.isEmpty())
                        && expected.getAllKeys().stream().noneMatch(BlockLootTests::runtimeKey),
                label + " invalid portable data: " + expected);
        if (owner instanceof CreativeFluidTankBlockEntity)
            helper.assertTrue(expected.size() == 1
                            && CreativeFluidTankData.read(preview, lookup).equals(FluidAmount.of(Fluids.WATER, 1000)), label + ": " + expected);
        if (owner instanceof TankBlockEntity tank) {
            // Logistics tanks cannot be sealed. A false flag must stay absent on the item.
            helper.assertTrue(tank.getSoftHammerState() == name.equals("drum_steel")
                            && (tank.getSoftHammerState() ? expected.getBoolean("gt.soft_hammer") : !expected.contains("gt.soft_hammer"))
                            && expected.getBoolean("gt.auto_output") && expected.getLong("gt.temperature") == 340
                            && expected.contains("gt.tank"), label + ": " + expected);
        }
        if (owner instanceof FilterBlockEntity)
            helper.assertTrue(expected.getBoolean("gt.blacklist") && expected.getList("gt.filter_templates", 10).size() == 1,
                    label + ": " + expected);
        if (name.equals("heat_exchanger_main"))
            helper.assertTrue(expected.getShort("gt.eff") == 8700, label + ": " + expected);
        var box = new AABB(pos).inflate(1.5);
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        if (dynamite) {
            // Test GT loot, not item tiers: the anvil and creative tank exceed ordinary dynamite resistance limits.
            DynamiteExplosion.detonate(level, pos.west(), block.getExplosionResistance(), 0);
            helper.assertTrue(level.getBlockState(pos).isAir(), label + " was not destroyed");
        } else {
            // Enter after the tool has qualified for harvest. The entity retires before playerDestroy.
            var pick = new ItemStack(Items.DIAMOND_PICKAXE);
            player.setItemInHand(InteractionHand.MAIN_HAND, pick);
            helper.assertTrue(state.onDestroyedByPlayer(level, pos, player, true, level.getFluidState(pos)), label);
            block.playerDestroy(level, player, pos, state, owner, pick);
        }
        var entities = level.getEntitiesOfClass(ItemEntity.class, box, it -> it.getItem().is(block.asItem()));
        helper.assertTrue(entities.size() == 1, label + " expected one shell, got " + entities);
        var stack = entities.get(0).getItem().copy();
        level.getEntitiesOfClass(ItemEntity.class, box).forEach(ItemEntity::discard);
        helper.assertTrue(stack.getCount() == 1 && StackCompat.sameItem(preview, stack),
                label + " expected " + expected + " but dropped " + BlockEntityData.read(stack));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        var result = player.gameMode.useItemOn(player, level, stack, InteractionHand.MAIN_HAND, hit);
        helper.assertTrue(result.consumesAction() && level.getBlockState(pos).is(block), label + " placement failed: " + result);
        var placed = level.getBlockState(pos);
        if (reactor)
            helper.assertTrue(placed.getValue(ReactorPorts.HOT) == Direction.EAST && placed.getValue(ReactorPorts.COLD) == Direction.NORTH,
                    label + " lost its outlet directions: " + placed);
        var restored = Block.getDrops(placed, level, pos, level.getBlockEntity(pos)).get(0);
        helper.assertTrue(StackCompat.sameItem(preview, restored),
                label + " expected " + expected + " but placed " + BlockEntityData.read(restored));
        level.removeBlock(pos, false);
    }
}
