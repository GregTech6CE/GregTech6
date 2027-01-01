package gregtech.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.block.misc.FilterBlockEntity;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.logistics.FilterRules;
import gregtech.content.logistics.LogisticsCoverHost;
import gregtech.content.logistics.LogisticsItemRouter;
import gregtech.content.logistics.LogisticsNetwork;
import gregtech.content.material.Materials;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.menu.FilterMenu;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.minecraft.world.item.alchemy.PotionContents;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraft.world.item.alchemy.PotionUtils;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ItemFilterTests {
    private ItemFilterTests() {}

    private static void mirrorMenu(FilterMenu menu, FilterMenu view) {
        menu.addSlotListener(new ContainerListener() {
            @Override
            public void slotChanged(AbstractContainerMenu source, int slot, ItemStack stack) {
                if (slot < view.templateSlots()) view.setItem(slot, source.getStateId(), stack.copy());
            }

            @Override
            public void dataChanged(AbstractContainerMenu source, int key, int value) {
                view.setData(key, (short) value);
            }
        });
    }

    @GameTest(template = "test_empty")
    public static void fluidGhostsSyncWithoutStoringContainers(GameTestHelper helper) {
        var filter = placeFilter(helper, "filter_fluids");
        var player = GameTestPlayers.menuPlayer(helper);
        player.setPos(filter.getBlockPos().getCenter());
        var menu = new FilterMenu(1, player.getInventory(), filter);
        var view = new FilterMenu(1, player.getInventory(), false);
        mirrorMenu(menu, view);
        var water = FluidAmount.of(Fluids.WATER, 1);
        var lava = FluidAmount.of(Fluids.LAVA, 500);
        var lookup = helper.getLevel().registryAccess();
        var bucket = new ItemStack(Items.WATER_BUCKET);
        menu.setCarried(bucket);
        menu.clicked(53, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.getCarried() == bucket && bucket.is(Items.WATER_BUCKET) && bucket.getCount() == 1
                        && filter.templates().isEmpty() && !view.getSlot(53).hasItem()
                        && view.fluidTemplate(53).sameFluid(water) && filter.permitsFluid(water)
                        && !filter.permitsFluid(lava),
                "only the sampled fluid reaches the last ghost slot, without consuming the bucket");
        menu.setCarried(new ItemStack(Items.PAPER));
        menu.clicked(53, 0, ClickType.PICKUP, player);
        helper.assertTrue(filter.permitsFluid(water), "a non-container cannot erase the fluid rule");
        menu.setCarried(CreativeFluidTankData.createStack(lava, lookup));
        menu.clicked(53, 0, ClickType.PICKUP, player);
        menu.setCarried(FluidCompat.waterBottle());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        helper.assertTrue(view.fluidTemplate(53).sameFluid(lava) && view.fluidTemplate(0).sameFluid(water),
                "a creative tank replaces the bucket and a water bottle supplies the other slot");
        menu.clicked(0, 1, ClickType.PICKUP, player);
        helper.assertTrue(view.fluidTemplate(0).isEmpty() && !filter.permitsFluid(water) && filter.permitsFluid(lava),
                "right click removes just the sampled bottle rule");
        menu.clickMenuButton(player, 0);
        var saved = NbtCompat.saveWithoutMetadata(filter, lookup);
        var rows = saved.getList("gt.filter_templates", 10);
        var row = rows.getCompound(0);
        helper.assertTrue(rows.size() == 1 && row.getInt("Slot") == 53 && !row.contains("id")
                        && "minecraft:lava".equals(row.getString("Fluid")),
                "fluid-only saves contain a registry name, not the creative tank");
        filter.clearFilter();
        helper.assertTrue(!filter.permitsFluid(lava), "clearing removes all native templates");
        NbtCompat.loadBlockEntity(filter, saved, lookup);
        helper.assertTrue(filter.blacklist() && !filter.permitsFluid(lava) && filter.permitsFluid(water),
                "blacklist survives reload without any item template");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void legacyFluidRulesSurviveMissingMixedItems(GameTestHelper helper) {
        var lookup = helper.getLevel().registryAccess();
        var water = FluidAmount.of(Fluids.WATER, 1);
        var lava = FluidAmount.of(Fluids.LAVA, 1);
        var bucket = new ItemStack(Items.WATER_BUCKET);
        var old = new CompoundTag();
        var rows = new ListTag();
        var entry = (CompoundTag) NbtCompat.saveItem(bucket, lookup);
        entry.putInt("Slot", 17);
        entry.putBoolean("IgnoreItemData", true);
        rows.add(entry);
        old.put("gt.filter_templates", rows);
        var pure = placeFilter(helper, "filter_fluids");
        NbtCompat.loadBlockEntity(pure, old, lookup);
        var migrated = NbtCompat.saveWithoutMetadata(pure, lookup);
        helper.assertTrue(pure.permitsFluid(water) && !pure.permitsFluid(lava) && pure.templates().isEmpty()
                        && !migrated.getList("gt.filter_templates", 10).getCompound(0).contains("id"),
                "legacy fluid slots migrate to native identities on first save");
        var tank = (CompoundTag) NbtCompat.saveItem(CreativeFluidTankData.createStack(lava, lookup), lookup);
        tank.putInt("Slot", 53);
        rows.add(tank);
        var loading = MachineDefinition.finish(new FilterBlockEntity(pure.getBlockPos(), pure.getBlockState()));
        NbtCompat.loadBlockEntity(loading, old, lookup);
        helper.assertTrue(loading.fluidTemplate(17) == Fluids.WATER && loading.fluidTemplate(53) == Fluids.LAVA,
                "legacy creative tanks migrate with the load lookup before the level is attached");
        rows.remove(1);

        var mixed = placeFilter(helper, "filter_items_fluids");
        NbtCompat.loadBlockEntity(mixed, old, lookup);
        helper.assertTrue(mixed.ignoresItemData(17) && mixed.permitsItem(bucket) && mixed.permitsFluid(water),
                "the same legacy slot keeps both the item mode and the fluid in a mixed filter");
        var saved = NbtCompat.saveWithoutMetadata(mixed, lookup);
        var row = saved.getList("gt.filter_templates", 10).getCompound(0);
        row.putString("id", "minecraft:lava_bucket");
        NbtCompat.loadBlockEntity(mixed, saved, lookup);
        helper.assertTrue(mixed.permitsItem(new ItemStack(Items.LAVA_BUCKET)) && mixed.permitsFluid(water)
                        && !mixed.permitsFluid(lava),
                "a changed item must not resample or replace the stored fluid");
        row.putString("id", "removed_mod:missing_tank");
        NbtCompat.loadBlockEntity(mixed, saved, lookup);
        var orphan = NbtCompat.saveWithoutMetadata(mixed, lookup);
        mixed.clearFilter();
        var player = GameTestPlayers.menuPlayer(helper);
        var menu = new FilterMenu(1, player.getInventory(), mixed);
        var view = new FilterMenu(1, player.getInventory(), false);
        mirrorMenu(menu, view);
        NbtCompat.loadBlockEntity(mixed, orphan, lookup);
        menu.broadcastChanges();
        helper.assertTrue(mixed.templates().isEmpty() && !mixed.ignoresItemData(17) && !mixed.permitsItem(bucket)
                        && view.fluidTemplate(17).sameFluid(water) && mixed.permitsFluid(water) && !mixed.permitsFluid(lava),
                "losing the item leaves a visible fluid rule that survives another save");
        mixed.setTemplate(17, new ItemStack(Items.PAPER));
        helper.assertTrue(!mixed.permitsFluid(water) && mixed.permitsItem(new ItemStack(Items.PAPER)),
                "replacing a mixed slot with an ordinary item removes the previous fluid");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void ghostSlotModesSyncAndSurviveReload(GameTestHelper helper) {
        var filter = placeFilter(helper, "filter_items_fluids");
        var player = GameTestPlayers.menuPlayer(helper);
        player.setPos(filter.getBlockPos().getCenter());
        var menu = new FilterMenu(1, player.getInventory(), filter);
        var view = new FilterMenu(1, player.getInventory(), false);
        mirrorMenu(menu, view);
//? if >=1.21.1 {
        /*var healing = PotionContents.createItemStack(Items.POTION, Potions.HEALING);
        var swiftness = PotionContents.createItemStack(Items.POTION, Potions.SWIFTNESS);
*///?} else {
        var healing = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING);
        var swiftness = PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.SWIFTNESS);
//?}
        var pick = new ItemStack(Items.IRON_PICKAXE);
        var worn = pick.copy();
        worn.setDamageValue(7);
        menu.setCarried(pick);
        menu.clicked(53, 0, ClickType.PICKUP, player);
        menu.clicked(53, 1, ClickType.QUICK_MOVE, player);
        helper.assertTrue(filter.permitsItem(pick) && !filter.permitsItem(worn) && menu.getCarried() == pick,
                "a fresh tool is exact and a non-empty cursor cannot toggle its mode");
        menu.setCarried(healing);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(53, 1, ClickType.QUICK_MOVE, player);
        helper.assertTrue(view.supportsFluids() && view.supportsItemMatchModes() && view.ignoresItemData(53)
                        && !view.ignoresItemData(0) && StackCompat.sameItem(view.getSlot(53).getItem(), pick),
                "the other menu receives the last slot's mode without changing the template");
        helper.assertTrue(filter.permitsItem(worn) && !filter.permitsItem(new ItemStack(Items.STONE_PICKAXE)),
                "type-only matching accepts wear but not another tool");
        helper.assertTrue(filter.permitsItem(healing) && !filter.permitsItem(swiftness),
                "the other slot still requires the sampled potion effect");

        var handle = GTToolHelper.defaultHandle(Materials.Steel);
        var steel = GTToolHelper.write(GTToolItems.empty(GTToolType.PICKAXE), Materials.Steel, handle);
        var bronze = GTToolHelper.write(GTToolItems.empty(GTToolType.PICKAXE), Materials.Bronze, handle);
        menu.setCarried(steel);
        menu.clicked(45, 0, ClickType.PICKUP, player);
        menu.setCarried(ItemStack.EMPTY);
        helper.assertTrue(filter.permitsItem(steel) && !filter.permitsItem(bronze),
                "exact matching distinguishes tool heads at the same wear");
        menu.clicked(45, 1, ClickType.QUICK_MOVE, player);
        helper.assertTrue(view.ignoresItemData(45) && view.ignoresItemData(53) && filter.permitsItem(bronze),
                "both ends of a single row can be set to type-only independently");

        var lookup = helper.getLevel().registryAccess();
        var saved = NbtCompat.saveWithoutMetadata(filter, lookup);
        filter.clearFilter();
        NbtCompat.loadBlockEntity(filter, saved, lookup);
        var reservation = filter.logisticsItemFilter();
        helper.assertTrue(reservation.matches(worn) && reservation.matches(healing) && !reservation.matches(swiftness),
                "sparse whitelist reservations use the saved modes");
        menu.clicked(53, 1, ClickType.QUICK_MOVE, player);
        helper.assertTrue(!filter.permitsItem(worn) && !view.ignoresItemData(53) && view.ignoresItemData(45)
                        && reservation.matches(worn),
                "reverting to exact leaves a previously collected routing pass intact");
        menu.clicked(53, 1, ClickType.QUICK_MOVE, player);
        menu.clicked(53, 1, ClickType.PICKUP, player);
        helper.assertTrue(!filter.permitsItem(pick) && !view.ignoresItemData(53) && !view.getSlot(53).hasItem(),
                "ordinary right click clears the template and its mode");
        menu.setCarried(pick);
        menu.clicked(53, 0, ClickType.PICKUP, player);
        helper.assertTrue(menu.clickMenuButton(player, 0) && view.blacklist() && !filter.permitsItem(pick)
                        && filter.permitsItem(worn) && filter.logisticsItemFilter() == null,
                "a new template starts exact, and a blacklist inverts it without reserving items");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void legacyModesSurviveUpgradeAndBlockPlacement(GameTestHelper helper) throws CommandSyntaxException {
        var level = helper.getLevel();
        var filter = placeFilter(helper, "filter_items");
        var old = TagParser.parseTag("""
                {"gt.blacklist":1b,"gt.filter_templates":[
                  {Slot:0,id:"minecraft:paper",Count:1b},
                  {Slot:53,id:"minecraft:iron_pickaxe",Count:1b,tag:{Damage:0}}
                ]}
                """);
//? if >=1.21.1 {
        /*old.getList("gt.filter_templates", 10).add(TagParser.parseTag(
                "{Slot:8,id:\"minecraft:diamond_pickaxe\",count:1}"));
*///?}
        var paper = new ItemStack(Items.PAPER, 32);
        var marked = paper.copy();
        StackData.putInt(marked, "batch", 2);
        var worn = new ItemStack(Items.IRON_PICKAXE);
        worn.setDamageValue(1);
        NbtCompat.loadBlockEntity(filter, old, level.registryAccess());
//? if >=1.21.1 {
        /*helper.assertTrue(filter.ignoresItemData(8), "a legacy NeoForge tool with an empty patch stays type-only");
*///?}
        helper.assertTrue(filter.blacklist() && !filter.permitsItem(marked) && filter.permitsItem(worn)
                        && !filter.permitsItem(new ItemStack(Items.IRON_PICKAXE)),
                "old untagged paper is type-only, while a Forge Damage:0 sample stays exact after conversion");
        filter.toggleItemMatchMode(0);
        filter.toggleItemMatchMode(53);
        var pos = filter.getBlockPos();
        var dropped = Block.getDrops(filter.getBlockState(), level, pos, filter).get(0);
        level.removeBlock(pos, false);
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        var player = GameTestPlayers.menuPlayer(helper);
        player.setItemInHand(InteractionHand.MAIN_HAND, dropped);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()), Direction.UP, pos.below(), false);
        var context = new BlockPlaceContext(level, player, InteractionHand.MAIN_HAND, dropped, hit);
        helper.assertTrue(((BlockItem) dropped.getItem()).place(context).consumesAction(), "place the saved filter");
        var restored = (FilterBlockEntity) level.getBlockEntity(pos);
        helper.assertTrue(restored.blacklist() && !restored.permitsItem(paper) && restored.permitsItem(marked)
                        && !restored.permitsItem(worn),
                "explicit exact and type-only modes override legacy inference, and count is ignored");
        restored.clearFilter();
        helper.assertTrue(!restored.blacklist() && !restored.ignoresItemData(53) && restored.templates().isEmpty(),
                "clearing the block resets modes and blacklist");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void sidedRelayUsesLiveModesWithoutChangingTheFluidRule(GameTestHelper helper) {
        var level = helper.getLevel();
        var filter = placeFilter(helper, "filter_items_fluids");
        var pos = filter.getBlockPos();
        level.setBlockAndUpdate(pos.north(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.south(), Blocks.BARREL.defaultBlockState());
        var input = BlockCapabilities.itemHandler(filter, Direction.SOUTH);
        var front = BlockCapabilities.itemHandler(filter, Direction.NORTH);
        var marked = new ItemStack(Items.PAPER, 4);
        StackData.putString(marked, "batch", "new");
        filter.setTemplate(0, new ItemStack(Items.PAPER));
        helper.assertTrue(input.insertItem(0, marked, false).getCount() == 4 && input.getStackInSlot(0).isEmpty(),
                "an untagged new template is exact on the filtered side");
        helper.assertTrue(front.insertItem(0, marked, false).isEmpty(), "the main face still bypasses the filter");
        filter.toggleItemMatchMode(0);
        helper.assertTrue(input.insertItem(0, marked, true).isEmpty() && input.getStackInSlot(0).isEmpty()
                        && input.insertItem(0, marked, false).isEmpty() && ItemStack.matches(input.getStackInSlot(0), marked),
                "the same port sees a mode change and transfers the offered stack unchanged");
        filter.setTemplate(0, new ItemStack(Items.WATER_BUCKET));
        helper.assertTrue(!filter.ignoresItemData(0), "overwriting a template resets its mode");
        filter.toggleItemMatchMode(0);
        helper.assertTrue(filter.permitsFluid(FluidAmount.of(Fluids.WATER, 1))
                        && !filter.permitsFluid(FluidAmount.of(Fluids.LAVA, 1)),
                "the item mode does not broaden fluid matching");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void prefixFilterKeepsOneRecognizedFamily(GameTestHelper helper) {
        var filter = placeFilter(helper, "filter_oredict");
        var player = GameTestPlayers.menuPlayer(helper);
        player.setPos(filter.getBlockPos().getCenter());
        var menu = new FilterMenu(1, player.getInventory(), filter);
        menu.setCarried(new ItemStack(Items.IRON_INGOT));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.setCarried(new ItemStack(Items.IRON_PICKAXE));
        menu.clicked(0, 0, ClickType.PICKUP, player);
        menu.setCarried(ItemStack.EMPTY);
        menu.clicked(0, 1, ClickType.QUICK_MOVE, player);
        helper.assertTrue(menu.prefixMode() && !menu.supportsItemMatchModes() && "ingot".equals(filter.selectedPrefix()),
                "unrecognized samples and mode clicks leave the selected prefix intact");
        helper.assertTrue(filter.permitsItem(new ItemStack(Items.GOLD_INGOT))
                        && !filter.permitsItem(new ItemStack(Items.IRON_NUGGET)),
                "a prefix spans materials and still distinguishes forms");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void prefixFilterAdmitsAliasesWithoutBridgingItsSample(GameTestHelper helper) {
        var filter = placeFilter(helper, "filter_oredict");
        var crystals = new ItemStack(Items.PRISMARINE_CRYSTALS);
        var shard = new ItemStack(Items.PRISMARINE_SHARD);
        filter.setTemplate(0, new ItemStack(Items.DIAMOND));
        helper.assertTrue(filter.permitsItem(crystals) && !filter.permitsItem(shard),
                "a gem filter accepts prismarine crystals but not shards");
        filter.setTemplate(0, new ItemStack(Items.REDSTONE));
        helper.assertTrue(filter.permitsItem(shard) && !filter.permitsItem(crystals),
                "a dust filter accepts prismarine shards but not crystals");

        var gemPlate = GTItems.getStack(MaterialPrefix.plateGem, Materials.Ruby);
        var pane = new ItemStack(Items.GLASS_PANE);
        filter.setTemplate(0, gemPlate);
        helper.assertTrue("plateGem".equals(filter.selectedPrefix())
                        && filter.permitsItem(pane) && filter.logisticsItemFilter().matches(pane),
                "both the relay and dump reservation accept a pane's secondary plateGem form");
        filter.setTemplate(0, pane);
        helper.assertTrue("plate".equals(filter.selectedPrefix())
                        && !filter.permitsItem(gemPlate) && !filter.logisticsItemFilter().matches(gemPlate),
                "a pane sample selects only its primary plate prefix");
        helper.assertTrue("blockIngot".equals(FilterRules.prefix(new ItemStack(Items.IRON_BLOCK)))
                        && "capcellcon".equals(FilterRules.prefix(item("fluid_cell_tin")))
                        && "pipeTiny".equals(FilterRules.prefix(item("pipe_tiny_steel")))
                        && "pipeMedium".equals(FilterRules.prefix(item("item_pipe_medium_brass"))),
                "declared blocks and the logistics-only cell and pipe shapes keep their prefixes");
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void prefixFilterKeepsEmptyProjectileTemplatesAcrossReloads(GameTestHelper helper) {
        var level = helper.getLevel();
        var lookup = level.registryAccess();
        var filter = placeFilter(helper, "filter_oredict");
        var target = filter.getBlockPos().north();
        level.setBlockAndUpdate(target, Blocks.BARREL.defaultBlockState());
        var barrel = (Container) level.getBlockEntity(target);
        var input = BlockCapabilities.itemHandler(filter, Direction.SOUTH);
        var player = GameTestPlayers.menuPlayer(helper);
        player.setPos(filter.getBlockPos().getCenter());
        var menu = new FilterMenu(1, player.getInventory(), filter);
        for (var prefix : new MaterialPrefix[] {MaterialPrefix.arrowGtWood, MaterialPrefix.bulletGtSmall}) {
            var carrier = GTItems.getStack(prefix, Materials.Empty);
            var ammo = GTItems.getStack(prefix, Materials.Iron);
            filter.clearFilter();
            menu.setCarried(carrier);
            menu.clicked(0, 0, ClickType.PICKUP, player);
            helper.assertTrue(!carrier.isEmpty() && !ammo.isEmpty() && prefix.getName().equals(filter.selectedPrefix())
                            && filter.logisticsItemFilter().matches(carrier)
                            && ItemMaterialForms.usableFormOf(carrier) == null,
                    "the menu reserves the carrier's family without making it usable ammunition: " + prefix);

            var old = new CompoundTag();
            var rows = new ListTag();
            var entry = (CompoundTag) NbtCompat.saveItem(carrier, lookup);
            entry.putInt("Slot", 0);
            rows.add(entry);
            old.put("gt.filter_templates", rows);
            for (boolean blacklist : new boolean[] {false, true}) {
                old.putBoolean("gt.blacklist", blacklist);
                filter.clearFilter();
                NbtCompat.loadBlockEntity(filter, old, lookup);
                var saved = NbtCompat.saveWithoutMetadata(filter, lookup);
                helper.assertTrue(saved.getList("gt.filter_templates", 10).size() == 1,
                        "resaving the old filter keeps its carrier: " + prefix);
                filter.clearFilter();
                NbtCompat.loadBlockEntity(filter, saved, lookup);
                helper.assertTrue(filter.blacklist() == blacklist
                                && ItemStack.matches(filter.templates().getItem(0), carrier),
                        "the mode and original carrier survive a second load: " + prefix);

                var cobble = new ItemStack(Items.COBBLESTONE);
                var denied = blacklist ? ammo : cobble;
                var allowed = blacklist ? cobble : ammo;
                helper.assertTrue(ItemStack.matches(input.insertItem(0, denied.copy(), false), denied)
                                && barrel.isEmpty(),
                        "the filtered side must return " + denied + " unchanged for " + prefix);
                helper.assertTrue(input.insertItem(0, allowed.copy(), false).isEmpty()
                                && ItemStack.matches(barrel.getItem(0), allowed),
                        "the filtered side must transfer " + allowed + " to the barrel for " + prefix);
                barrel.clearContent();
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty")
    public static void dumpRoutesOnlyUnreservedStacks(GameTestHelper helper) {
        var level = helper.getLevel();
        var filter = placeFilter(helper, "filter_items");
        var pos = filter.getBlockPos().north();
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId("logistics_wire")).defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(pos.west(), Blocks.BARREL.defaultBlockState());
        var covers = ((LogisticsCoverHost) level.getBlockEntity(pos)).logisticsCovers();
        helper.assertTrue(covers.attach(Direction.EAST, item("generic_logistics_storage_bus"))
                        && covers.attach(Direction.WEST, item("logistics_dump_bus_item"))
                        && covers.attach(Direction.SOUTH, item("generic_logistics_export_bus")),
                "wire has storage, dump and whitelist endpoints");
        var storage = (Container) level.getBlockEntity(pos.east());
        var dump = (Container) level.getBlockEntity(pos.west());
        var selected = new ItemStack(Items.PAPER);
        StackData.putString(selected, "batch", "selected");
        var other = new ItemStack(Items.PAPER);
        StackData.putString(other, "batch", "other");
        storage.setItem(0, selected.copy());
        storage.setItem(1, other.copy());
        filter.setTemplate(0, selected);
        var network = new LogisticsNetwork.Snapshot(Set.of(pos), 0);
        filter.toggleItemMatchMode(0);
        helper.assertTrue(LogisticsItemRouter.collect(level, network).tryDump(1) == 0 && dump.isEmpty(),
                "type-only whitelist reserves both variants from Dump");
        filter.toggleItemMatchMode(0);
        helper.assertTrue(LogisticsItemRouter.collect(level, network).tryDump(1) == 1
                        && StackCompat.sameItem(storage.getItem(0), selected) && storage.getItem(1).isEmpty()
                        && StackCompat.sameItem(dump.getItem(0), other),
                "exact whitelist reserves only the sampled variant");
        var fluids = placeFilter(helper, "filter_fluids");
        fluids.setTemplate(0, selected);
        fluids.toggleItemMatchMode(0);
        helper.assertTrue(!fluids.ignoresItemData(0) && fluids.logisticsItemFilter() == null
                        && LogisticsItemRouter.collect(level, network).tryDump(1) == 1 && storage.isEmpty()
                        && StackCompat.sameItem(dump.getItem(1), selected),
                "a fluid-only filter does not reserve items");
        helper.succeed();
    }

    private static FilterBlockEntity placeFilter(GameTestHelper helper, String name) {
        var pos = helper.absolutePos(new BlockPos(2, 1, 2));
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos, Mc.block(Mc.gregtechId(name)).defaultBlockState());
        return (FilterBlockEntity) level.getBlockEntity(pos);
    }

    private static ItemStack item(String path) {
        return new ItemStack(Mc.item(Mc.gregtechId(path)));
    }
}
