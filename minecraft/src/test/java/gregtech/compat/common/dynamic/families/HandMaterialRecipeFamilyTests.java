package gregtech.compat.common.dynamic.families;

import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.SlotSpec;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.item.GTToolItem;
import gregtech.content.material.Materials;
import gregtech.content.recipe.HandMaterialCraftingRecipe;
import gregtech.content.recipe.HandMaterialRules;
import gregtech.content.recipe.WireSizeRules;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/**
 * GameTests for dynamic {@link HandMaterialCraftingRecipe}, {@link HandMaterialRules}, and
 * {@link HandMaterialRecipeFamily} under live registries and tags.
 */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class HandMaterialRecipeFamilyTests {
    private static final String BATCH = "hand_material_dynamic";

    private HandMaterialRecipeFamilyTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void backendDynamicCraftingMatchesHandMaterialRulesAndAppliesWear(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();

        // Single dynamic gt6ce:hand_material custom recipe replaces ~5,400 static hand_material/* rows.
        helper.assertTrue(
                RecipeLookupCompat.byKey(manager, HandMaterialRules.RECIPE_ID) instanceof HandMaterialCraftingRecipe,
                "gt6ce:hand_material dynamic recipe is registered");
        long staticHandMaterialCount = RecipeLookupCompat.craftingEntries(manager).stream()
                .filter(e -> "gt6ce".equals(e.id().getNamespace()) && e.id().getPath().startsWith("hand_material/"))
                .count();
        helper.assertTrue(
                staticHandMaterialCount == 0,
                "expected 0 static hand_material/* recipes in RecipeManager, got " + staticHandMaterialCount);

        var allEntries = HandMaterialRules.allEntries();
        helper.assertTrue(
                allEntries.size() > 4000,
                "HandMaterialRules compiles full material hand-crafting catalog, got " + allEntries.size());
        var seenIds = new HashSet<ResourceLocation>(allEntries.size());
        for (var entry : allEntries) {
            helper.assertTrue(seenIds.add(entry.id()), "duplicate HandMaterialRules id: " + entry.id());
        }

        // 1) Shaped with tool wear + unmirrored enforcement: saw + copper plate -> 8x plateTiny copper.
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        var copperPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Copper, 1);
        var copperPlateTiny = GTItems.getStack(MaterialPrefix.plateTiny, Materials.Copper, 8);
        var validTinyGrid = grid(2, 2, saw, ItemStack.EMPTY, ItemStack.EMPTY, copperPlate);
        var tinyQuery = RecipeLookupCompat.craftingQuery(validTinyGrid);
        var tinyMatch = tinyQuery.find(manager, level);
        helper.assertTrue(
                tinyMatch != null && HandMaterialRules.RECIPE_ID.equals(tinyMatch.id()),
                "saw + copper plate matches gt6ce:hand_material");
        var tinyOut = tinyQuery.assemble(tinyMatch, access);
        helper.assertTrue(
                tinyOut.is(copperPlateTiny.getItem()) && tinyOut.getCount() == 8,
                "saw + copper plate assembles 8x plate_tiny_copper, got " + tinyOut);
        var tinyRemains = tinyQuery.positionedRemainingItems(tinyMatch);
        helper.assertTrue(
                tinyRemains.get(0).is(saw.getItem())
                        && tinyRemains.get(0).getDamageValue() == GTToolHelper.craftDamage(saw),
                "saw returns worn with GT craftDamage");
        helper.assertTrue(tinyRemains.get(3).isEmpty(), "copper plate is consumed");

        // Mirrored layout [" s", "P "] must NOT match (allow_mirror = false).
        var mirroredTinyGrid = grid(2, 2, ItemStack.EMPTY, saw, copperPlate, ItemStack.EMPTY);
        var mirroredMatch = RecipeLookupCompat.craftingQuery(mirroredTinyGrid).find(manager, level);
        helper.assertTrue(
                mirroredMatch == null || !HandMaterialRules.RECIPE_ID.equals(mirroredMatch.id()),
                "mirrored saw + copper plate must not match hand_material");

        // Unusable bare tool (no material/stats) must be rejected.
        var bareSaw = new ItemStack(GTToolItems.get(GTToolType.SAW));
        var bareSawGrid = grid(2, 2, bareSaw, ItemStack.EMPTY, ItemStack.EMPTY, copperPlate);
        var bareSawMatch = RecipeLookupCompat.craftingQuery(bareSawGrid).find(manager, level);
        helper.assertTrue(
                bareSawMatch == null || !HandMaterialRules.RECIPE_ID.equals(bareSawMatch.id()),
                "bare uninitialized saw must not craft hand_material recipe");

        // 2) Multi-slot same-material shaped: bolt + file -> screw, rejecting cross-material bolts.
        var file = GTToolHelper.displayTool(GTToolType.FILE);
        var ironBolt = GTItems.getStack(MaterialPrefix.bolt, Materials.Iron, 1);
        var copperBolt = GTItems.getStack(MaterialPrefix.bolt, Materials.Copper, 1);
        var ironScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Iron, 1);
        var screwGrid = grid(2, 2, file, ironBolt, ironBolt.copy(), ItemStack.EMPTY);
        var screwQuery = RecipeLookupCompat.craftingQuery(screwGrid);
        var screwMatch = screwQuery.find(manager, level);
        helper.assertTrue(
                screwMatch != null
                        && HandMaterialRules.RECIPE_ID.equals(screwMatch.id())
                        && screwQuery.assemble(screwMatch, access).is(ironScrew.getItem()),
                "file + 2x iron bolt crafts iron screw");
        var mixedBoltGrid = grid(2, 2, file, ironBolt, copperBolt, ItemStack.EMPTY);
        var mixedMatch = RecipeLookupCompat.craftingQuery(mixedBoltGrid).find(manager, level);
        helper.assertTrue(
                mixedMatch == null || !HandMaterialRules.RECIPE_ID.equals(mixedMatch.id()),
                "mixed iron + copper bolts must not craft screw");

        // 3) 3x3 shaped: copper gear (4 sticks, 4 plates, wrench) & wooden hammer head (saw or axe).
        var wrench = GTToolHelper.displayTool(GTToolType.WRENCH);
        var copperStick = GTItems.getStack(MaterialPrefix.stick, Materials.Copper, 1);
        var copperGear = GTItems.getStack(MaterialPrefix.gearGt, Materials.Copper, 1);
        var gearGrid = grid(
                3,
                3,
                copperStick,
                copperPlate,
                copperStick,
                copperPlate,
                wrench,
                copperPlate,
                copperStick,
                copperPlate,
                copperStick);
        var gearQuery = RecipeLookupCompat.craftingQuery(gearGrid);
        var gearMatch = gearQuery.find(manager, level);
        helper.assertTrue(
                gearMatch != null
                        && HandMaterialRules.RECIPE_ID.equals(gearMatch.id())
                        && gearQuery.assemble(gearMatch, access).is(copperGear.getItem()),
                "copper gear 3x3 matches gt6ce:hand_material");

        var woodMat = GTMaterialRegistry.get("Wood");
        var woodPlate = GTItems.getStack(MaterialPrefix.plate, woodMat, 1);
        var woodHammerHead = GTItems.getStack(MaterialPrefix.toolHeadHammer, woodMat, 1);
        var handDrill = GTToolHelper.displayTool(GTToolType.HAND_DRILL);
        var axe = GTToolHelper.displayTool(GTToolType.AXE);
        if (!woodPlate.isEmpty() && !woodHammerHead.isEmpty()) {
            var woodHeadGrid = grid(
                    3,
                    3,
                    woodPlate,
                    woodPlate,
                    ItemStack.EMPTY,
                    woodPlate,
                    woodPlate,
                    handDrill,
                    woodPlate,
                    woodPlate,
                    axe);
            var woodHeadQuery = RecipeLookupCompat.craftingQuery(woodHeadGrid);
            var woodHeadMatch = woodHeadQuery.find(manager, level);
            helper.assertTrue(
                    woodHeadMatch != null
                            && HandMaterialRules.RECIPE_ID.equals(woodHeadMatch.id())
                            && woodHeadQuery.assemble(woodHeadMatch, access).is(woodHammerHead.getItem()),
                    "wooden hammer head accepts GT axe in cutting slot");
        }

        // 4) Shapeless recipes: cable (1x copper wire + rubber plate) & 1-slot clay bend.
        Item copper1x = WireSizeRules.wireItem("copper", 1);
        Item rubberPlate = GTItems.getStack(MaterialPrefix.plate, GTMaterialRegistry.get("Rubber"), 1).getItem();
        Item copperCable1x = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "cable_01_copper"));
        var cableGrid = grid(2, 2, new ItemStack(copper1x), new ItemStack(rubberPlate), ItemStack.EMPTY, ItemStack.EMPTY);
        var cableQuery = RecipeLookupCompat.craftingQuery(cableGrid);
        var cableMatch = cableQuery.find(manager, level);
        helper.assertTrue(
                cableMatch != null
                        && HandMaterialRules.RECIPE_ID.equals(cableMatch.id())
                        && cableQuery.assemble(cableMatch, access).is(copperCable1x),
                "1x copper wire + rubber plate crafts 1x copper cable via hand_material");

        var clayMat = GTMaterialRegistry.get("Clay");
        var clayPlate = GTItems.getStack(MaterialPrefix.plate, clayMat, 1);
        var clayCurved = GTItems.getStack(MaterialPrefix.plateCurved, clayMat, 1);
        var clayBendGrid = grid(2, 2, clayPlate, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        var clayBendQuery = RecipeLookupCompat.craftingQuery(clayBendGrid);
        var clayBendMatch = clayBendQuery.find(manager, level);
        helper.assertTrue(
                clayBendMatch != null
                        && HandMaterialRules.RECIPE_ID.equals(clayBendMatch.id())
                        && clayBendQuery.assemble(clayBendMatch, access).is(clayCurved.getItem()),
                "1-slot clay plate bends into curved clay plate");

        // 5) Rocks 2x2 -> cobblestone; coated SteelGalvanized excluded from bolt/screw/plate_tiny.
        var stoneRock = GTItems.getStack(MaterialPrefix.rockGt, GTMaterialRegistry.get("Stone"), 1);
        var cobbleGrid = grid(2, 2, stoneRock, stoneRock, stoneRock, stoneRock);
        var cobbleQuery = RecipeLookupCompat.craftingQuery(cobbleGrid);
        var cobbleMatch = cobbleQuery.find(manager, level);
        helper.assertTrue(
                cobbleMatch != null
                        && HandMaterialRules.RECIPE_ID.equals(cobbleMatch.id())
                        && cobbleQuery.assemble(cobbleMatch, access).is(Items.COBBLESTONE),
                "4x stone rocks craft cobblestone via hand_material");

        // Positive controls for un-coated CraftFrom rule paths and saw+stick -> 2x bolt.
        helper.assertTrue(
                HandMaterialRules.entryByPath("craft/plate_tiny/copper") != null
                        && HandMaterialRules.entryByPath("craft/bolt/copper") != null
                        && HandMaterialRules.entryByPath("craft/screw/iron") != null,
                "un-coated copper/iron CraftFrom paths must be present as positive controls");
        var copperBoltFromStickGrid = grid(2, 2, saw, ItemStack.EMPTY, ItemStack.EMPTY, copperStick);
        var copperBoltFromStickQuery = RecipeLookupCompat.craftingQuery(copperBoltFromStickGrid);
        var copperBoltFromStickMatch = copperBoltFromStickQuery.find(manager, level);
        helper.assertTrue(
                copperBoltFromStickMatch != null
                        && HandMaterialRules.RECIPE_ID.equals(copperBoltFromStickMatch.id())
                        && copperBoltFromStickQuery.assemble(copperBoltFromStickMatch, access).is(copperBolt.getItem())
                        && copperBoltFromStickQuery.assemble(copperBoltFromStickMatch, access).getCount() == 2,
                "saw + copper stick crafts 2x copper bolt as positive control");

        // Coated SteelGalvanized uses slug "steelgalvanized" and must be excluded from CraftFrom rules
        // both in rule lookup and via the real crafting grid.
        helper.assertTrue(
                HandMaterialRules.entryByPath("craft/plate_tiny/steelgalvanized") == null
                        && HandMaterialRules.entryByPath("craft/screw/steelgalvanized") == null
                        && HandMaterialRules.entryByPath("craft/bolt/steelgalvanized") == null,
                "coated SteelGalvanized is excluded from CraftFrom hand_material rules");

        var galvanizedPlate = GTItems.getStack(MaterialPrefix.plate, Materials.SteelGalvanized, 1);
        var galvanizedStick = GTItems.getStack(MaterialPrefix.stick, Materials.SteelGalvanized, 1);
        var galvanizedBolt = GTItems.getStack(MaterialPrefix.bolt, Materials.SteelGalvanized, 1);
        helper.assertTrue(
                !galvanizedPlate.isEmpty() && !galvanizedStick.isEmpty() && !galvanizedBolt.isEmpty(),
                "SteelGalvanized plate, stick, and bolt must exist for coated crafting-grid negative tests");

        var galvanizedTinyGrid = grid(2, 2, saw, ItemStack.EMPTY, ItemStack.EMPTY, galvanizedPlate);
        var galvanizedTinyMatch = RecipeLookupCompat.craftingQuery(galvanizedTinyGrid).find(manager, level);
        helper.assertTrue(
                galvanizedTinyMatch == null || !HandMaterialRules.RECIPE_ID.equals(galvanizedTinyMatch.id()),
                "saw + galvanized steel plate must not match hand_material plate_tiny");

        var galvanizedBoltGrid = grid(2, 2, saw, ItemStack.EMPTY, ItemStack.EMPTY, galvanizedStick);
        var galvanizedBoltMatch = RecipeLookupCompat.craftingQuery(galvanizedBoltGrid).find(manager, level);
        helper.assertTrue(
                galvanizedBoltMatch == null || !HandMaterialRules.RECIPE_ID.equals(galvanizedBoltMatch.id()),
                "saw + galvanized steel stick must not match hand_material bolt");

        var galvanizedScrewGrid = grid(2, 2, file, galvanizedBolt, galvanizedBolt.copy(), ItemStack.EMPTY);
        var galvanizedScrewMatch = RecipeLookupCompat.craftingQuery(galvanizedScrewGrid).find(manager, level);
        helper.assertTrue(
                galvanizedScrewMatch == null || !HandMaterialRules.RECIPE_ID.equals(galvanizedScrewMatch.id()),
                "file + 2x galvanized steel bolt must not match hand_material screw");

        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void viewerFamilyProvidesCompactSummariesAndExactFocusLookups(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var access = level.registryAccess();
        var family = new HandMaterialRecipeFamily();

        helper.assertTrue(
                family.hidesNativeRecipe(HandMaterialRules.RECIPE_ID, manager)
                        && family.hidesNativeRecipeInJei(HandMaterialRules.RECIPE_ID, manager),
                "HandMaterialRecipeFamily hides native gt6ce:hand_material in EMI and JEI");

        // Compact EMI static summaries (one per template, << 100 instead of ~5,400).
        var statics = family.staticEmiSpecs(manager, access);
        helper.assertTrue(
                statics.size() >= 25 && statics.size() < 80,
                "expected ~35-50 compact static EMI summaries, got " + statics.size());
        var staticIds = new HashSet<ResourceLocation>(statics.size());
        for (CraftingDisplaySpec summary : statics) {
            helper.assertTrue(staticIds.add(summary.id()), "duplicate static summary id: " + summary.id());
            helper.assertTrue(
                    summary.transferPolicy() == TransferPolicy.DISPLAY_ONLY && !summary.effectiveSupportsRecipeTree(),
                    "static summary must be DISPLAY_ONLY without BoM: " + summary.id());
        }

        var boltSummary = statics.stream()
                .filter(spec -> spec.id().equals(HandMaterialRecipeFamily.summaryId("craft/bolt")))
                .findFirst().orElseThrow();
        var ironRod = GTItems.getStack(MaterialPrefix.stick, Materials.Iron);
        var ironBolt = GTItems.getStack(MaterialPrefix.bolt, Materials.Iron, 2);
        var rods = (SlotSpec.Cycled) boltSummary.inputs().get(4);
        helper.assertTrue(rods.indexStacks().stream().anyMatch(stack -> stack.is(ironRod.getItem()))
                        && rods.indexStacks().stream().noneMatch(stack -> stack.is(Items.STICK)),
                "bolt summary indexes iron rods, never a mistagged wooden stick");
        var frames = (CycleSpec.CorrelatedFrames) boltSummary.cycle();
        helper.assertTrue(frames.frames().stream().anyMatch(frame -> ItemStack.matches(ironBolt, frame.output())
                        && frame.inputAt(rods.cycleSlotIndex()).is(ironRod.getItem())),
                "bolt summary pairs iron bolts with their iron rod");

        // Output R lookup on plate_tiny_copper -> exact shaped spec with remainder and summary binding.
        var copperPlateTiny = GTItems.getStack(MaterialPrefix.plateTiny, Materials.Copper, 1);
        var tinyR = family.lookup(FocusQuery.outputItem(copperPlateTiny), manager, access);
        helper.assertTrue(tinyR.replaceStaticSummaries() && tinyR.specs().size() == 1, "plate_tiny_copper R returns 1 exact spec");
        var tinySpec = tinyR.specs().get(0);
        helper.assertTrue(
                tinySpec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && !tinySpec.effectiveSupportsRecipeTree()
                        && tinySpec.hasRemainderSlots()
                        && tinySpec.remainder() != null
                        && tinySpec.requiredStaticSummaryId() != null
                        && staticIds.contains(tinySpec.requiredStaticSummaryId()),
                "plate_tiny_copper exact spec carries FULL_CRAFTING_AND_PATTERN, remainder, and valid requiredStaticSummaryId");
        var tinyBacking = SyntheticRecipeFactory.create(tinySpec);
        helper.assertTrue(
                tinyBacking instanceof ShapedRecipe shaped
                        && shaped.getWidth() == 2
                        && shaped.getHeight() == 2
                        && shaped.getResultItem(access).is(copperPlateTiny.getItem())
                        && shaped.getResultItem(access).getCount() == 8,
                "plate_tiny_copper synthesizes 2x2 ShapedRecipe producing 8x plate_tiny_copper");

        // Output R lookup on 1x copper cable -> exact shapeless spec preserving any_rubber_plate tag.
        Item copperCable1x = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "cable_01_copper"));
        var cableR = family.lookup(FocusQuery.outputItem(new ItemStack(copperCable1x)), manager, access);
        helper.assertTrue(cableR.specs().size() == 1, "cable_01_copper R returns 1 exact spec");
        var cableSpec = cableR.specs().get(0);
        helper.assertTrue(
                cableSpec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                        && cableSpec.inputs().stream()
                                .anyMatch(slot -> slot instanceof SlotSpec.Tag tag
                                        && "gt6ce:technology/any_rubber_plate"
                                                .equals(tag.tag().location().toString())),
                "cable_01_copper preserves gt6ce:technology/any_rubber_plate tag slot");
        var cableBacking = SyntheticRecipeFactory.create(cableSpec);
        helper.assertTrue(cableBacking instanceof ShapelessRecipe && cableBacking.getIngredients().stream()
                        .anyMatch(ingredient -> CraftingRecipeCompat.inspectPlainIngredient(ingredient, id -> false)
                                instanceof CraftingRecipeCompat.PlainIngredientKind.SingleTag tag
                                && tag.tagId().toString().equals("gt6ce:technology/any_rubber_plate")),
                "cable_01_copper preserves the complete ordinary tag for transfer");

        // Input U lookup on concrete copper plate -> exact FULL_CRAFTING_AND_PATTERN recipes (plate_tiny, gear, gear_small).
        var copperPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Copper, 1);
        var plateU = family.lookup(FocusQuery.inputItem(copperPlate), manager, access);
        helper.assertTrue(
                plateU.specs().size() >= 3
                        && plateU.specs().stream()
                                .allMatch(s -> s.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN),
                "copper plate U resolves exact craftable specs, got " + plateU.specs().size());

        // Input U lookup on shared saw tool -> compact DISPLAY_ONLY summaries with saw pinned, not hundreds of rows.
        var saw = GTToolHelper.displayTool(GTToolType.SAW);
        var sawU = family.lookup(FocusQuery.inputItem(saw), manager, access);
        helper.assertTrue(
                !sawU.isEmpty() && sawU.specs().size() < 40,
                "saw U resolves compact summaries (<40), got " + sawU.specs().size());
        for (CraftingDisplaySpec spec : sawU.specs()) {
            helper.assertTrue(
                    spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                            && spec.requiredStaticSummaryId() != null
                            && staticIds.contains(spec.requiredStaticSummaryId()),
                    "saw U summary is DISPLAY_ONLY and bound to a live static summary ID: " + spec.id());
            boolean hasPinnedSaw = spec.inputs().stream()
                    .anyMatch(slot -> slot instanceof SlotSpec.Exact exact && exact.stack().is(saw.getItem()));
            helper.assertTrue(hasPinnedSaw, "saw U pins queried saw in tool slot: " + spec.id());
        }

        // Input U lookup on a damaged Copper saw pins the saw slot to a pristine Copper saw (not default Steel).
        var copperSaw = GTToolItem.create(GTToolType.SAW, Materials.Copper, GTMaterialRegistry.get("Wood"));
        helper.assertFalse(copperSaw.isEmpty(), "copper saw must be creatable");
        copperSaw.setDamageValue(Math.min(100, Math.max(1, copperSaw.getMaxDamage() - 1)));
        var copperSawU = family.lookup(FocusQuery.inputItem(copperSaw), manager, access);
        helper.assertTrue(
                !copperSawU.isEmpty() && copperSawU.specs().size() == sawU.specs().size(),
                "copper saw U resolves the same compact summaries as steel saw");
        for (CraftingDisplaySpec spec : copperSawU.specs()) {
            boolean hasPinnedCopperSaw = spec.inputs().stream()
                    .anyMatch(slot -> slot instanceof SlotSpec.Exact exact
                            && exact.stack().is(copperSaw.getItem())
                            && GTToolHelper.getHead(exact.stack()) == Materials.Copper
                            && exact.stack().getDamageValue() == 0);
            helper.assertTrue(
                    hasPinnedCopperSaw,
                    "copper saw U must pin queried Copper material with reset damage: " + spec.id());
        }

        // Bare uninitialized saw falls back to a usable display saw rather than rendering a broken bare item.
        var bareSaw = new ItemStack(GTToolItems.get(GTToolType.SAW));
        var bareSawU = family.lookup(FocusQuery.inputItem(bareSaw), manager, access);
        helper.assertFalse(bareSawU.isEmpty(), "bare saw U still resolves summaries");
        for (CraftingDisplaySpec spec : bareSawU.specs()) {
            boolean hasUsableSaw = spec.inputs().stream()
                    .anyMatch(slot -> slot instanceof SlotSpec.Exact exact
                            && exact.stack().is(bareSaw.getItem())
                            && GTToolHelper.isUsable(exact.stack()));
            helper.assertTrue(hasUsableSaw, "bare saw U falls back to a usable display saw: " + spec.id());
        }

        // Unpowered empty electric tool chassis must not match hand-material tool catalyst slots.
        var emptyChainsaw = GTElectricItems.get(ElectricToolAssembly.CHAINSAW.id).emptyChassis();
        helper.assertTrue(
                family.lookup(FocusQuery.inputItem(emptyChainsaw), manager, access).isEmpty(),
                "unpowered empty electric chassis returns empty on hand_material U");

        // Inactive RecipeManager (gt6ce:hand_material disabled) yields zero static and dynamic specs.
        var emptyManager = CraftingRecipeCompat.newScratchRecipeManager(access);
        emptyManager.replaceRecipes(List.of());
        helper.assertTrue(
                family.staticEmiSpecs(emptyManager, access).isEmpty()
                        && family.lookup(FocusQuery.outputItem(copperPlateTiny), emptyManager, access)
                                .isEmpty()
                        && family.lookup(FocusQuery.inputItem(copperPlate), emptyManager, access)
                                .isEmpty(),
                "inactive RecipeManager suppresses all hand_material viewer specs");

        helper.succeed();
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... items) {
        var container = new TransientCraftingContainer(
                new AbstractContainerMenu(null, -1) {
                    @Override
                    public ItemStack quickMoveStack(Player player, int index) {
                        return ItemStack.EMPTY;
                    }

                    @Override
                    public boolean stillValid(Player player) {
                        return true;
                    }
                },
                width,
                height);
        for (int i = 0; i < items.length; i++) {
            if (items[i] != null && !items[i].isEmpty()) {
                container.setItem(i, items[i].copy());
            }
        }
        return container;
    }
}
