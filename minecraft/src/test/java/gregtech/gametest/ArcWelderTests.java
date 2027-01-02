package gregtech.gametest;

import gregtech.bootstrap.registration.OriginCreativeContents;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.recipe.ArcWelderRecipes;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTMultiblocks;
import gregtech.content.registry.GTTechnological;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end runtime verification for Phase 3: LV–IV EU Arc Welder, dual-tier gases, and recipe boundaries. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ArcWelderTests {
    private static final String BATCH = "arc_welder";
    private static final List<String> TIERS = List.of(
            "arcwelder_galvanized_steel",
            "arcwelder_aluminium",
            "arcwelder_stainless_steel",
            "arcwelder_chromium",
            "arcwelder_titanium");

    private ArcWelderTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void allFiveArcWelderTiersRegisteredWithCraftingRecipes(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = RecipeLookupCompat.entries(level.getRecipeManager());
        for (int i = 0; i < TIERS.size(); i++) {
            String path = TIERS.get(i);
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", path);
            Block block = BuiltInRegistries.BLOCK.get(id);
            helper.assertTrue(block != net.minecraft.world.level.block.Blocks.AIR, "missing block: " + path);

            BlockPos pos = helper.absolutePos(new BlockPos(1 + (i % 3), 2, 1 + (i / 3)));
            level.setBlockAndUpdate(pos, block.defaultBlockState());
            var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
            helper.assertTrue(machine != null, "missing block entity for " + path);
            helper.assertTrue(machine.recipeMap() == MachineRecipeMaps.ArcWelder, path + " binds ArcWelder map");
            helper.assertTrue(
                    GregTechTags.Energy.EU.equals(machine.spec().energyTag()), path + " runs on EU");
            helper.assertTrue(
                    machine.spec().parallelLimit() == (1 << i),
                    path + " parallel limit is " + (1 << i));

            var targetItem = block.asItem();
            boolean hasRecipe = recipes.stream()
                    .anyMatch(entry -> entry.recipe().getResultItem(level.registryAccess()).is(targetItem));
            helper.assertTrue(hasRecipe, "missing crafting recipe for " + path);
        }

        // Creative tab orders the five Arc Welders strictly LV -> MV -> HV -> EV -> IV.
        List<String> creativeArcWelders = OriginCreativeContents.contents("basic_machines").stream()
                .map(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath())
                .filter(path -> path.startsWith("arcwelder_"))
                .toList();
        helper.assertTrue(
                TIERS.equals(creativeArcWelders),
                "creative basic_machines tab must order arcwelder LV->IV, got " + creativeArcWelders);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void arcWelderRequiresShieldingGasAndEnforcesDualGasTiers(GameTestHelper helper) {
        var level = helper.getLevel();
        var steel = GTMaterialRegistry.get("Steel");
        var aluminium = GTMaterialRegistry.get("Aluminium");
        var titanium = GTMaterialRegistry.get("Titanium");
        var tag2 = new ItemStack(GTTechnological.selectorTag(2));

        // 1) LV Arc Welder (default facing NORTH: RIGHT = WEST, BACK = SOUTH, TOP = UP):
        // refuses Steel plates without CO2; welds with CO2 and auto-outputs plateDouble Steel into RIGHT chest.
        var lvPos = helper.absolutePos(new BlockPos(2, 2, 1));
        var lvChest = placeOutputChest(helper, lvPos.west());
        var lv = placeArcWelder(helper, lvPos, "arcwelder_galvanized_steel");
        helper.assertTrue(
                lv.isEnergyAcceptingFrom(GregTechTags.Energy.EU, Direction.SOUTH, true)
                        && !lv.isEnergyAcceptingFrom(GregTechTags.Energy.EU, Direction.NORTH, true),
                "arc welder accepts EU on BACK only");
        var lvItems = lv.autoIOInventory().items();
        lvItems.setStackInSlot(0, GTItems.getStack(MaterialPrefix.plate, steel, 2));
        lvItems.setStackInSlot(1, tag2.copy());

        lv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, lv.spec().energyInMax(), 1, true);
        BasicMachineBlockEntity.serverTick(level, lvPos, lv.getBlockState(), lv);
        helper.assertTrue(lv.recipeDetails() == null, "arc welder must not run without shielding gas");

        GTFluidHandler lvTop = BlockCapabilities.fluidHandler(lv, Direction.UP);
        helper.assertTrue(lvTop != null, "arc welder exposes fluid input on TOP");
        FluidAmount co2 = GTFluids.amount("CarbonDioxide", 1000);
        helper.assertTrue(
                lvTop.fill(co2, GTFluidHandler.FluidAction.EXECUTE) == 1000, "top tank accepts CO2");

        for (int t = 0; t < 140; t++) {
            lv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, lv.spec().energyInMax(), 2, true);
            BasicMachineBlockEntity.serverTick(level, lvPos, lv.getBlockState(), lv);
            if (!lvChest.getItem(0).isEmpty()) break;
        }
        helper.assertTrue(
                lvChest.getItem(0).is(GTItems.getStack(MaterialPrefix.plateDouble, steel).getItem()),
                "LV arc welder welds 2x Steel plate + CO2 -> plateDouble Steel into RIGHT output chest");
        helper.assertTrue(
                lv.getTanksInput()[0].getAmount() < 1000, "CO2 shielding gas was consumed");

        // 2) MV Arc Welder: refuses CO2 for Aluminium; welds Aluminium with Argon into RIGHT chest.
        var mvPos = helper.absolutePos(new BlockPos(2, 2, 3));
        var mvChest = placeOutputChest(helper, mvPos.west());
        var mv = placeArcWelder(helper, mvPos, "arcwelder_aluminium");
        var mvItems = mv.autoIOInventory().items();
        mvItems.setStackInSlot(0, GTItems.getStack(MaterialPrefix.plate, aluminium, 2));
        mvItems.setStackInSlot(1, tag2.copy());
        GTFluidHandler mvTop = BlockCapabilities.fluidHandler(mv, Direction.UP);
        mvTop.fill(co2, GTFluidHandler.FluidAction.EXECUTE);
        mv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, mv.spec().energyInMax(), 2, true);
        BasicMachineBlockEntity.serverTick(level, mvPos, mv.getBlockState(), mv);
        helper.assertTrue(
                mv.recipeDetails() == null, "reactive Aluminium must NOT weld with CO2 shielding gas");

        mv.getTanksInput()[0].setEmpty();
        FluidAmount argon = GTFluids.amount("Argon", 1000);
        helper.assertTrue(
                mvTop.fill(argon, GTFluidHandler.FluidAction.EXECUTE) == 1000, "top tank accepts Argon");
        for (int t = 0; t < 60; t++) {
            mv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, mv.spec().energyInMax(), 2, true);
            BasicMachineBlockEntity.serverTick(level, mvPos, mv.getBlockState(), mv);
            if (!mvChest.getItem(0).isEmpty()) break;
        }
        helper.assertTrue(
                mvChest.getItem(0).is(GTItems.getStack(MaterialPrefix.plateDouble, aluminium).getItem()),
                "MV arc welder welds 2x Aluminium plate + Argon -> plateDouble Aluminium");

        // 3) IV Arc Welder: Helium also satisfies #gt6ce:inert_shielding_gases for Titanium.
        var ivPos = helper.absolutePos(new BlockPos(4, 2, 3));
        var ivChest = placeOutputChest(helper, ivPos.west());
        var iv = placeArcWelder(helper, ivPos, "arcwelder_titanium");
        var ivItems = iv.autoIOInventory().items();
        ivItems.setStackInSlot(0, GTItems.getStack(MaterialPrefix.plate, titanium, 2));
        ivItems.setStackInSlot(1, tag2.copy());
        GTFluidHandler ivTop = BlockCapabilities.fluidHandler(iv, Direction.UP);
        FluidAmount helium = GTFluids.amount("Helium", 1000);
        helper.assertTrue(
                ivTop.fill(helium, GTFluidHandler.FluidAction.EXECUTE) == 1000, "top tank accepts Helium");
        for (int t = 0; t < 160; t++) {
            iv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, iv.spec().energyInMax(), 2, true);
            BasicMachineBlockEntity.serverTick(level, ivPos, iv.getBlockState(), iv);
            if (!ivChest.getItem(0).isEmpty()) break;
        }
        helper.assertTrue(
                ivChest.getItem(0).is(GTItems.getStack(MaterialPrefix.plateDouble, titanium).getItem()),
                "IV arc welder welds 2x Titanium plate + Helium -> plateDouble Titanium");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void arcWelderRecipeBoundariesAndLaserWelderPreservation(GameTestHelper helper) {
        var arc = MachineRecipeMaps.ArcWelder;
        var laser = MachineRecipeMaps.Welder;
        var steel = GTMaterialRegistry.get("Steel");
        var stainless = GTMaterialRegistry.get("StainlessSteel");
        var titanium = GTMaterialRegistry.get("Titanium");
        var tungsten = GTMaterialRegistry.get("Tungsten");
        var adamantium = GTMaterialRegistry.get("Adamantium");
        var co2 = GTFluids.amount("CarbonDioxide", 10_000);
        var argon = GTFluids.amount("Argon", 10_000);
        var helium = GTFluids.amount("Helium", 10_000);

        // 1) All 4 casing grades exist on ArcWelder (Steel with CO2 & Inert; Titanium with Inert only).
        for (var grade : List.of(
                MaterialPrefix.plate,
                MaterialPrefix.plateDouble,
                MaterialPrefix.plateQuadruple,
                MaterialPrefix.plateDense)) {
            var steelPlates = GTItems.getStack(grade, steel, 6);
            var steelRod = GTItems.getStack(MaterialPrefix.stickLong, steel, 2);
            Recipe steelCo2 = find(arc, List.of(steelPlates, steelRod), List.of(co2));
            Recipe steelInert = find(arc, List.of(steelPlates, steelRod), List.of(argon));
            Recipe steelLaser = find(laser, List.of(steelPlates, steelRod), List.of());
            helper.assertTrue(steelCo2 != null, "ArcWelder missing Steel CO2 casing for " + grade);
            helper.assertTrue(steelInert != null, "ArcWelder missing Steel Inert casing for " + grade);
            helper.assertTrue(steelLaser != null, "Laser Welder missing Steel casing for " + grade);
            helper.assertTrue(
                    steelCo2.durationTicks < steelLaser.durationTicks
                            && steelInert.durationTicks < steelCo2.durationTicks,
                    "ArcWelder casing faster than Laser Welder for " + grade);

            var tiPlates = GTItems.getStack(grade, titanium, 6);
            var tiRod = GTItems.getStack(MaterialPrefix.stickLong, titanium, 2);
            helper.assertTrue(
                    find(arc, List.of(tiPlates, tiRod), List.of(co2)) == null,
                    "Titanium casing must reject CO2 for " + grade);
            helper.assertTrue(
                    find(arc, List.of(tiPlates, tiRod), List.of(helium)) != null,
                    "Titanium casing must accept Helium for " + grade);
        }

        // 2) Standard pipes exist on ArcWelder (Steel plateCurved x3 + circuit 3 -> medium pipe).
        Recipe steelPipe = find(
                arc,
                List.of(
                        GTItems.getStack(MaterialPrefix.plateCurved, steel, 3),
                        new ItemStack(GTTechnological.selectorTag(3))),
                List.of(co2));
        helper.assertTrue(steelPipe != null, "ArcWelder welds standard Steel medium pipe with CO2");

        // 3) Non-dense walls exist on ArcWelder; dense walls stay strictly Laser-exclusive.
        var tag10 = new ItemStack(GTTechnological.selectorTag(10));
        Recipe stainlessWall =
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plate, stainless, 4), tag10), List.of(argon));
        helper.assertTrue(
                stainlessWall != null
                        && stainlessWall.itemOutputs[0].is(GTMultiblocks.TANK_WALL.get().asItem()),
                "ArcWelder welds non-dense StainlessSteel tank wall with Argon");
        var namedWallPlates = GTItems.getStack(MaterialPrefix.plate, stainless, 4);
        gregtech.bridge.platform.Mc.setCustomName(namedWallPlates, net.minecraft.network.chat.Component.literal("Wall stock"));
        helper.assertTrue(find(arc, List.of(namedWallPlates, tag10), List.of(argon)) == stainlessWall,
                "Named plate stock selects the same static wall recipe");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plate, stainless, 4), tag10), List.of(co2)) == null,
                "StainlessSteel tank wall must reject CO2");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plateDense, stainless, 4), tag10), List.of(argon))
                        == null,
                "dense StainlessSteel tank wall must stay excluded from ArcWelder");
        helper.assertTrue(
                find(laser, List.of(GTItems.getStack(MaterialPrefix.plateDense, stainless, 4), tag10), List.of())
                        != null,
                "dense StainlessSteel tank wall remains intact on Laser Welder");

        // 4) Rotors stay strictly Laser-exclusive.
        var steelRotorIn = List.of(
                GTItems.getStack(MaterialPrefix.plateCurved, steel, 4), GTItems.getStack(MaterialPrefix.ring, steel, 1));
        helper.assertTrue(find(arc, steelRotorIn, List.of(co2)) == null, "rotor excluded from ArcWelder (CO2)");
        helper.assertTrue(find(arc, steelRotorIn, List.of(argon)) == null, "rotor excluded from ArcWelder (Argon)");
        helper.assertTrue(find(laser, steelRotorIn, List.of()) != null, "rotor remains intact on Laser Welder");

        // 5) Ultra-refractory metals (Tungsten, Adamantium) stay strictly Laser-exclusive.
        var tag2 = new ItemStack(GTTechnological.selectorTag(2));
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plate, tungsten, 2), tag2), List.of(argon)) == null,
                "Tungsten multi-plate excluded from ArcWelder");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plate, tungsten, 4), tag10), List.of(argon)) == null,
                "Tungsten wall excluded from ArcWelder");
        helper.assertTrue(
                find(
                                arc,
                                List.of(
                                        GTItems.getStack(MaterialPrefix.plate, adamantium, 6),
                                        GTItems.getStack(MaterialPrefix.stickLong, adamantium, 2)),
                                List.of(argon))
                        == null,
                "Adamantium casing excluded from ArcWelder");
        Recipe tungstenWallLaser =
                find(laser, List.of(GTItems.getStack(MaterialPrefix.plate, tungsten, 4), tag10), List.of());
        helper.assertTrue(
                tungstenWallLaser != null
                        && tungstenWallLaser.itemOutputs[0].is(LargeMachineParts.block(18004).asItem()),
                "Tungsten wall remains intact on Laser Welder");
        helper.assertTrue(
                !GTBlocks.getStack(BlockMaterialPrefix.casingMachine, tungsten).isEmpty()
                        && find(
                                        laser,
                                        List.of(
                                                GTItems.getStack(MaterialPrefix.plate, tungsten, 6),
                                                GTItems.getStack(MaterialPrefix.stickLong, tungsten, 2)),
                                        List.of())
                                != null,
                "Tungsten casing remains intact on Laser Welder");

        // 6) Dynamic resolution keeps static rows tiny (only explicit non-dense walls),
        // builds compact aggregated viewer templates covering every weldable material, resolves arbitrary
        // materials at runtime, and supports JEI focus lookup for items, circuits, and shielding gases.
        helper.assertTrue(arc.hasDynamicRecipes() && !arc.hasDynamicEnumeration(), "ArcWelder uses dynamic recipes");
        helper.assertTrue(
                arc.recipeRows.size() > 0 && arc.recipeRows.size() <= 20,
                "ArcWelder static rows stay limited to explicit walls (got " + arc.recipeRows.size() + " rows)");
        var templates = ArcWelderRecipes.viewerTemplates();
        helper.assertTrue(
                templates.size() >= 40 && templates.size() <= 60,
                "ArcWelder aggregated viewer templates stay compact (got " + templates.size() + ")");
        helper.assertTrue(
                ArcWelderRecipes.viewerRepresentativeRecipes().size() == templates.size(),
                "JEI unfocused representative rows match aggregated templates");
        var copper = GTMaterialRegistry.get("Copper");
        var brass = GTMaterialRegistry.get("Brass");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plate, copper, 4), new ItemStack(GTTechnological.selectorTag(4))), List.of(co2)) != null,
                "dynamic lookup welds Copper quadruple plate with CO2");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.ingot, copper, 9), new ItemStack(GTTechnological.selectorTag(9))), List.of(co2)) != null,
                "dynamic lookup welds 9x Copper ingot -> solid block");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.bolt, copper, 4), new ItemStack(GTTechnological.selectorTag(4))), List.of(co2)) != null,
                "dynamic lookup welds 4x Copper bolt -> stick");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plate, copper, 6), GTItems.getStack(MaterialPrefix.stick, copper, 4)), List.of(co2)) != null,
                "dynamic lookup welds Copper casing with 4x stick");
        helper.assertTrue(
                find(arc, List.of(GTItems.getStack(MaterialPrefix.plateCurved, brass, 3), new ItemStack(GTTechnological.selectorTag(3))), List.of(co2)) != null,
                "dynamic lookup welds Brass medium item pipe");
        helper.assertTrue(
                !ArcWelderRecipes.recipesForOutput(GTItems.getStack(MaterialPrefix.plateDouble, copper, 1)).isEmpty()
                        && !ArcWelderRecipes.recipesForInput(GTItems.getStack(MaterialPrefix.plate, copper, 1)).isEmpty()
                        && !ArcWelderRecipes.recipesForFluid(co2).isEmpty()
                        && !ArcWelderRecipes.recipesForFluid(argon).isEmpty(),
                "JEI focus helpers resolve dynamic Copper items and shielding gases on demand");
        // Dual-fluid volume fallback: 1 mB Argon (insufficient) + 1000 mB CO2 must fall back cleanly to CO2.
        Recipe fallbackCo2 = find(
                arc,
                List.of(GTItems.getStack(MaterialPrefix.plate, steel, 2), tag2),
                List.of(GTFluids.amount("Argon", 1), co2));
        helper.assertTrue(
                fallbackCo2 != null && fallbackCo2.fluidInputs[0].fluid() == co2.fluid(),
                "insufficient inert gas falls back to CO2 when CO2 is also available");

        var plates = List.of(GTItems.getStack(MaterialPrefix.plate, steel, 2), tag2);
        var mixed = find(arc, plates, List.of(argon.withAmount(10), helium.withAmount(10), co2.withAmount(50)));
        var split = find(arc, plates, List.of(argon.withAmount(10), argon.withAmount(10), co2.withAmount(50)));
        helper.assertTrue(mixed != null && mixed.fluidInputs[0].fluid() == co2.fluid(),
                "two different 10 mB gases cannot mask a complete CO2 charge: " + mixed);
        helper.assertTrue(split != null && split.matchesFluidInput(0, argon) && split.fluidInputs[0].amount() == 20,
                "two 10 mB argon tanks still take precedence over CO2: " + split);

        var markedPlate = GTItems.getStack(MaterialPrefix.plate, steel, 2);
        gregtech.bridge.stack.StackData.putBoolean(markedPlate, "marked", true);
        helper.assertTrue(!fallbackCo2.matchesItemInput(0, markedPlate),
                "slot consumption must skip marked plates even after finding a plain stack");

        var named = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        gregtech.bridge.platform.Mc.setCustomName(named, net.minecraft.network.chat.Component.literal("Lucky"));
        var plain = GTItems.getStack(MaterialPrefix.plate, steel, 1);
        var namedWeld = find(arc, List.of(named, named.copy(), tag2), List.of(co2));
        helper.assertTrue(arc.containsInput(named) && namedWeld != null
                        && namedWeld.durationTicks == fallbackCo2.durationTicks
                        && ItemStack.matches(namedWeld.getOutput(0), fallbackCo2.getOutput(0))
                        && ArcWelderRecipes.recipesForInput(named).stream().anyMatch(row -> row.matchesItemInput(0, named)),
                "equally named plates weld across slots without changing cost or output");
        helper.assertTrue(find(arc, List.of(plain, named, tag2), List.of(co2)) == null
                        && !fallbackCo2.matchesItemInput(0, named) && !namedWeld.matchesItemInput(0, plain),
                "different stack data must not be pooled or consumed by another batch");

        // 7) Every ArcWelder row requires shielding gas; no Laser Welder row gained a shielding gas requirement.
        for (Recipe row : arc.recipeRows) {
            helper.assertTrue(row.fluidInputs.length == 1, "every ArcWelder recipe requires 1 shielding gas input");
        }
        helper.assertTrue(
                laser.recipeRows.stream().noneMatch(row -> row.fluidInputs.length > 0),
                "Laser Welder recipes remain gas-free");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void ivArcWelderRunsSixteenParallelOnDynamicRecipe(GameTestHelper helper) {
        var level = helper.getLevel();
        var steel = GTMaterialRegistry.get("Steel");
        var ivPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var chest = placeOutputChest(helper, ivPos.west());
        var iv = placeArcWelder(helper, ivPos, "arcwelder_titanium");

        var items = iv.autoIOInventory().items();
        items.setStackInSlot(0, GTItems.getStack(MaterialPrefix.plate, steel, 32));
        items.setStackInSlot(1, new ItemStack(GTTechnological.selectorTag(2)));
        GTFluidHandler top = BlockCapabilities.fluidHandler(iv, Direction.UP);
        int filled = top.fill(GTFluids.amount("CarbonDioxide", 10_000), GTFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filled >= 800, "IV dynamic fluid tank scales above 800 mB CO2 (filled=" + filled + ")");

        for (int t = 0; t < 120; t++) {
            iv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, iv.spec().energyInMax(), 2, true);
            BasicMachineBlockEntity.serverTick(level, ivPos, iv.getBlockState(), iv);
            if (chest.getItem(0).getCount() >= 16) break;
        }
        helper.assertTrue(
                chest.getItem(0).is(GTItems.getStack(MaterialPrefix.plateDouble, steel).getItem())
                        && chest.getItem(0).getCount() == 16,
                "IV Arc Welder produces 16x double Steel plates in parallel from dynamic recipe (got "
                        + chest.getItem(0).getCount()
                        + ")");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void arcWelderHandlesMultiSlotCrossStackAndSixteenParallelCasings(GameTestHelper helper) {
        var level = helper.getLevel();
        var steel = GTMaterialRegistry.get("Steel");
        var copper = GTMaterialRegistry.get("Copper");

        // 1) IV 8x parallel Steel Machine Casing (maxStackSize == 8) across 4 non-empty slots:
        //    30 + 18 plates (neither slot alone covers 8x6=48) + 8 + 8 stickLong (neither alone covers 8x2=16).
        var casingPos = helper.absolutePos(new BlockPos(2, 2, 2));
        var casingChest = placeOutputChest(helper, casingPos.west());
        var casingIv = placeArcWelder(helper, casingPos, "arcwelder_titanium");
        var casingItems = casingIv.autoIOInventory().items();
        casingItems.setStackInSlot(0, GTItems.getStack(MaterialPrefix.plate, steel, 30));
        casingItems.setStackInSlot(1, GTItems.getStack(MaterialPrefix.plate, steel, 18));
        casingItems.setStackInSlot(2, GTItems.getStack(MaterialPrefix.stickLong, steel, 8));
        casingItems.setStackInSlot(3, GTItems.getStack(MaterialPrefix.stickLong, steel, 8));
        GTFluidHandler casingTop = BlockCapabilities.fluidHandler(casingIv, Direction.UP);
        int filledCasing = casingTop.fill(GTFluids.amount("CarbonDioxide", 10_000), GTFluidHandler.FluidAction.EXECUTE);
        helper.assertTrue(filledCasing >= 1600, "IV tank scales for 8x Steel casing CO2 (filled=" + filledCasing + ")");

        for (int t = 0; t < 260; t++) {
            casingIv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, casingIv.spec().energyInMax(), 2, true);
            BasicMachineBlockEntity.serverTick(level, casingPos, casingIv.getBlockState(), casingIv);
            if (casingChest.getItem(0).getCount() >= 8) break;
        }
        helper.assertTrue(
                casingChest.getItem(0).is(GTBlocks.getStack(BlockMaterialPrefix.casingMachine, steel).getItem())
                        && casingChest.getItem(0).getCount() == 8
                        && casingItems.getStackInSlot(0).isEmpty()
                        && casingItems.getStackInSlot(1).isEmpty()
                        && casingItems.getStackInSlot(2).isEmpty()
                        && casingItems.getStackInSlot(3).isEmpty(),
                "IV Arc Welder produces 8x Steel Machine Casing across 4 input slots (got "
                        + casingChest.getItem(0).getCount()
                        + ")");

        // 2) 4 non-empty slots: 1x Copper plate (insufficient) + 64 + 16 Steel plates + Circuit #5 -> 16x quintuple plate.
        var platePos = helper.absolutePos(new BlockPos(4, 2, 2));
        var plateChest = placeOutputChest(helper, platePos.west());
        var plateIv = placeArcWelder(helper, platePos, "arcwelder_titanium");
        var plateItems = plateIv.autoIOInventory().items();
        plateItems.setStackInSlot(0, GTItems.getStack(MaterialPrefix.plate, copper, 1));
        plateItems.setStackInSlot(1, GTItems.getStack(MaterialPrefix.plate, steel, 64));
        plateItems.setStackInSlot(2, GTItems.getStack(MaterialPrefix.plate, steel, 16));
        plateItems.setStackInSlot(3, new ItemStack(GTTechnological.selectorTag(5)));
        GTFluidHandler plateTop = BlockCapabilities.fluidHandler(plateIv, Direction.UP);
        plateTop.fill(GTFluids.amount("CarbonDioxide", 10_000), GTFluidHandler.FluidAction.EXECUTE);

        for (int t = 0; t < 300; t++) {
            plateIv.doInject(GregTechTags.Energy.EU, Direction.SOUTH, plateIv.spec().energyInMax(), 2, true);
            BasicMachineBlockEntity.serverTick(level, platePos, plateIv.getBlockState(), plateIv);
            if (plateChest.getItem(0).getCount() >= 16) break;
        }
        helper.assertTrue(
                plateChest.getItem(0).is(GTItems.getStack(MaterialPrefix.plateQuintuple, steel).getItem())
                        && plateChest.getItem(0).getCount() == 16,
                "IV Arc Welder skips insufficient Copper slot and welds 16x Steel quintuple plate across 4 slots (got "
                        + plateChest.getItem(0).getCount()
                        + ")");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 40)
    public static void calciteAndLimestoneCalcinationProduceQuicklimeAndCo2(GameTestHelper helper) {
        var drying = MachineRecipeMaps.Drying;
        var quicklime = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Quicklime"), 2);
        var co2 = GTFluids.amount("CarbonDioxide", 3000);

        for (String name : List.of("Calcite", "Limestone")) {
            var dust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get(name), 5);
            Recipe recipe = drying.findRecipe(List.of(dust), List.of(), false, drying.itemInputSlots, drying.itemOutputSlots);
            helper.assertTrue(recipe != null, "Dryer missing calcination recipe for " + name);
            helper.assertTrue(
                    recipe.itemOutputs.length == 1
                            && recipe.itemOutputs[0].is(quicklime.getItem())
                            && recipe.itemOutputs[0].getCount() == 2,
                    name + " calcination outputs 2x dust Quicklime");
            helper.assertTrue(
                    recipe.fluidOutputs.length == 1
                            && recipe.fluidOutputs[0].fluid() == co2.fluid()
                            && recipe.fluidOutputs[0].amount() == 3000,
                    name + " calcination outputs 3000 mB CarbonDioxide");
        }
        helper.succeed();
    }

    private static BasicMachineBlockEntity placeArcWelder(GameTestHelper helper, BlockPos pos, String path) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
        helper.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return (BasicMachineBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static ChestBlockEntity placeOutputChest(GameTestHelper helper, BlockPos pos) {
        helper.getLevel().setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
        return (ChestBlockEntity) helper.getLevel().getBlockEntity(pos);
    }

    private static Recipe find(
            gregtech.engine.recipe.RecipeMap map, List<ItemStack> items, List<FluidAmount> fluids) {
        return map.findRecipe(items, fluids, false, map.itemInputSlots, map.itemOutputSlots);
    }
}
