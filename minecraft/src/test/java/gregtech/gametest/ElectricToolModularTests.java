package gregtech.gametest;

import gregtech.api.material.GTMaterial;
import gregtech.bootstrap.registration.OriginCreativeContents;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.EnchantmentCompat;
import gregtech.bridge.stack.StackCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.ElectricToolModularCatalog;
import gregtech.compat.common.MaterialAtlas;
import gregtech.compat.common.MaterialAtlasTestFixtures;
import gregtech.compat.common.dynamic.CraftingDisplaySpec;
import gregtech.compat.common.dynamic.CycleSpec;
import gregtech.compat.common.dynamic.FocusQuery;
import gregtech.compat.common.dynamic.GridShape;
import gregtech.compat.common.dynamic.SyntheticRecipeFactory;
import gregtech.compat.common.dynamic.TransferPolicy;
import gregtech.compat.common.dynamic.families.ElectricToolRecipeFamily;
import gregtech.content.data.GregTechTags;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.energy.ChemicalBatterySpec;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.GTToolItem;
import gregtech.content.item.GunToolItem;
import gregtech.content.item.MaterialItem;
import gregtech.content.item.behavior.BehaviorPlaceDynamite;
import gregtech.content.item.behavior.BehaviorPlugLeak;
import gregtech.content.material.Materials;
import gregtech.content.recipe.CraftingTools;
import gregtech.content.recipe.ElectricToolDirectAssemblyRecipe;
import gregtech.content.recipe.ElectricToolModularRecipe;
import gregtech.content.recipe.ToolShapedRecipe;
import gregtech.content.registry.GTChemicalBatteries;
import gregtech.content.registry.GTElectricItems;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTToolItems;
import gregtech.content.tool.ElectricToolAssembly;
import gregtech.content.tool.ElectricToolWear;
import gregtech.content.tool.MaterialToolEnchantments;
import gregtech.content.tool.OriginalToolFlags;
import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemFormTags;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialGeneration;
import gregtech.engine.material.MaterialTagNames;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.engine.tool.MaterialEnchantmentStacks;
import gregtech.engine.tool.ToolRepairGuard;
import gregtech.testcompat.TestGameCompat;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

/** End-to-end GameTests for modular electric tool chassis, swapping, direct assembly, and viewers. */
@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class ElectricToolModularTests {
    private static final String BATCH = "electric_tool_modular";

    private ElectricToolModularTests() {}

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void publishedRecipesCollapseToNineChassisAndTwoDynamic(GameTestHelper helper) {
        var manager = helper.getLevel().getRecipeManager();
        Set<ResourceLocation> expectedChassisIds = Arrays.stream(ElectricToolAssembly.values())
                .filter(ElectricToolAssembly::isChassisCarrier)
                .map(ElectricToolAssembly::chassisRecipeId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<ResourceLocation> foundChassisIds = new LinkedHashSet<>();
        ElectricToolModularRecipe modular = null;
        ElectricToolDirectAssemblyRecipe direct = null;

        for (var entry : RecipeLookupCompat.entries(manager)) {
            if (!(entry.recipe() instanceof CraftingRecipe recipe)) continue;
            ResourceLocation id = entry.id();
            if (!"gt6ce".equals(id.getNamespace())) continue;
            String path = id.getPath();
            if (path.startsWith("electric_tools/chassis/")) {
                foundChassisIds.add(id);
                helper.assertTrue(recipe instanceof ToolShapedRecipe, "chassis recipe must be ToolShapedRecipe: " + id);
                var result = RecipeLookupCompat.resultItem(recipe, helper.getLevel().registryAccess());
                helper.assertTrue(
                        result.getItem() instanceof ElectricToolItem electric
                                && !electric.hasHead(result)
                                && !electric.hasBatteryOrCapacity(result),
                        "chassis recipe must output bare empty chassis: " + id);
            } else if (ElectricToolAssembly.MODULAR_RECIPE_ID.equals(id)
                    && recipe instanceof ElectricToolModularRecipe found) {
                modular = found;
            } else if (ElectricToolAssembly.DIRECT_RECIPE_ID.equals(id)
                    && recipe instanceof ElectricToolDirectAssemblyRecipe found) {
                direct = found;
            }
        }

        helper.assertTrue(
                !expectedChassisIds.isEmpty() && foundChassisIds.equals(expectedChassisIds),
                "published chassis recipes must match canonical chassis carriers 1:1, expected "
                        + expectedChassisIds + ", found " + foundChassisIds);
        helper.assertTrue(modular != null && modular.isSpecial(), "dynamic modular recipe is active");
        helper.assertTrue(direct != null && direct.isSpecial(), "dynamic direct assembly recipe is active");

        // Verify all canonical chassis recipes exist, valid material lists satisfy catalog eligibility
        // invariants, and dead dedicated electric tool heads (e.g. Copper/Aluminium/Superconductor) are pruned.
        var wood = GTMaterialRegistry.get("Wood");
        for (var assembly : ElectricToolAssembly.values()) {
            if (assembly.isChassisCarrier()) {
                helper.assertTrue(
                        RecipeLookupCompat.byKey(manager, assembly.chassisRecipeId()) instanceof ToolShapedRecipe,
                        "missing canonical chassis recipe " + assembly.chassisRecipeId());
            }
            var validMaterials = assembly.validMaterials();
            var uniqueMaterials = new LinkedHashSet<>(validMaterials);
            helper.assertTrue(
                    !validMaterials.isEmpty()
                            && uniqueMaterials.size() == validMaterials.size()
                            && uniqueMaterials.contains(Materials.Steel)
                            && uniqueMaterials.contains(Materials.Bronze)
                            && !uniqueMaterials.contains(wood)
                            && !uniqueMaterials.contains(Materials.Plastic)
                            && validMaterials.stream().allMatch(assembly::supportsMaterial),
                    assembly.id + " validMaterials must be non-empty, deduplicated, include Steel/Bronze,"
                            + " exclude Wood/Plastic, and satisfy supportsMaterial");
        }
        for (var prunedMaterial : new GTMaterial[] {
            Materials.Copper,
            Materials.Aluminium,
            Materials.Brass,
            GTMaterialRegistry.get("Superconductor")
        }) {
            for (var dedicatedHead : new MaterialPrefix[] {
                MaterialPrefix.toolHeadDrill,
                MaterialPrefix.toolHeadChainsaw,
                MaterialPrefix.toolHeadWrench,
                MaterialPrefix.toolHeadBuzzSaw
            }) {
                helper.assertTrue(
                        GTItems.getStack(dedicatedHead, prunedMaterial, 1).isEmpty(),
                        "dead dedicated head " + dedicatedHead.getName() + "/" + prunedMaterial.getName()
                                + " must be pruned");
            }
        }
        helper.assertFalse(
                GTItems.getStack(MaterialPrefix.toolHeadScrewdriver, Materials.Copper, 1).isEmpty(),
                "manual-compatible Copper screwdriver head must remain registered");

        // Pruned tool_heads/wrench recipe must reject Aluminium (head item pruned), keep Steel,
        // and leave manual Aluminium wrench crafting (tools/wrench) intact.
        var hammer = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var screwdriver = GTToolHelper.displayTool(GTToolType.SCREWDRIVER);
        var alPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Aluminium, 1);
        var alScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Aluminium, 1);
        var alRing = GTItems.getStack(MaterialPrefix.ring, Materials.Aluminium, 1);
        var alWrenchHeadGrid = grid(3, 3, hammer, alPlate, alScrew, alPlate, alRing, alPlate, alScrew, alPlate, screwdriver);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(alWrenchHeadGrid).find(manager, helper.getLevel()) == null,
                "tool_heads/wrench must return matches()==false for pruned Aluminium wrench head");
        var steelPlate = GTItems.getStack(MaterialPrefix.plate, Materials.Steel, 1);
        var steelScrew = GTItems.getStack(MaterialPrefix.screw, Materials.Steel, 1);
        var steelRing = GTItems.getStack(MaterialPrefix.ring, Materials.Steel, 1);
        var steelWrenchHeadGrid =
                grid(3, 3, hammer, steelPlate, steelScrew, steelPlate, steelRing, steelPlate, steelScrew, steelPlate, screwdriver);
        var steelHeadQuery = RecipeLookupCompat.craftingQuery(steelWrenchHeadGrid);
        var steelHeadMatch = steelHeadQuery.find(manager, helper.getLevel());
        helper.assertTrue(
                steelHeadMatch != null
                        && steelHeadQuery
                                .assemble(steelHeadMatch, helper.getLevel().registryAccess())
                                .is(GTItems.getStack(MaterialPrefix.toolHeadWrench, Materials.Steel, 1).getItem()),
                "tool_heads/wrench must still craft Steel wrench head");
        var alManualWrenchGrid = grid(
                3,
                3,
                alPlate,
                hammer,
                alPlate,
                ItemStack.EMPTY,
                alPlate,
                ItemStack.EMPTY,
                ItemStack.EMPTY,
                alPlate,
                ItemStack.EMPTY);
        var alManualWrenchQuery = RecipeLookupCompat.craftingQuery(alManualWrenchGrid);
        var alManualWrenchMatch = alManualWrenchQuery.find(manager, helper.getLevel());
        helper.assertTrue(
                alManualWrenchMatch != null
                        && GTToolHelper.matchesTool(
                                alManualWrenchQuery.assemble(
                                        alManualWrenchMatch, helper.getLevel().registryAccess()),
                                GTToolType.WRENCH),
                "manual Aluminium wrench crafting (tools/wrench) must remain unaffected");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void modularSwappingHandlesHeadsBatteriesEnchantmentsAndLegacyTools(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var drill = ElectricToolAssembly.MINING_DRILL.item();
        var nicd = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1);
        var liCo = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 1);
        var mvBattery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 2);

        // 1. Empty chassis & neutral power-unit invariants.
        var powerUnitLv = GTElectricItems.powerUnit(1);
        var powerUnitMv = GTElectricItems.powerUnit(2);
        var powerUnitHv = GTElectricItems.powerUnit(3);
        helper.assertTrue(
                Mc.gregtechId(GTElectricItems.POWER_UNIT_LV_ID).equals(Mc.itemId(powerUnitLv))
                        && Mc.gregtechId(GTElectricItems.POWER_UNIT_MV_ID).equals(Mc.itemId(powerUnitMv))
                        && Mc.gregtechId(GTElectricItems.POWER_UNIT_HV_ID).equals(Mc.itemId(powerUnitHv)),
                "LV/MV/HV power units use neutral electric_tool_power_unit_{lv,mv,hv} registry IDs");
        for (var unit : new ElectricToolItem[] {powerUnitLv, powerUnitMv, powerUnitHv}) {
            var displayName = unit.getName(unit.emptyChassis());
            helper.assertTrue(
                    displayName.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents outer
                            && "item.gt6ce.electric_tool.empty".equals(outer.getKey())
                            && outer.getArgs().length == 1
                            && outer.getArgs()[0] instanceof net.minecraft.network.chat.Component inner
                            && inner.getContents()
                                    instanceof net.minecraft.network.chat.contents.TranslatableContents innerKey
                            && innerKey.getKey().startsWith("item.gt6ce.electric_tool_power_unit_"),
                    "power unit name must wrap electric_tool.empty exactly once without duplicating Empty: "
                            + displayName);
        }
        boolean rejectedCrossTierOnUnit = false;
        try {
            powerUnitLv.installBattery(powerUnitLv.emptyChassis(), mvBattery, 0L);
        } catch (IllegalArgumentException expected) {
            rejectedCrossTierOnUnit = true;
        }
        helper.assertTrue(
                rejectedCrossTierOnUnit,
                "power unit installBattery must throw IllegalArgumentException on incompatible tier");
        var empty = ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis();
        helper.assertTrue(empty.is(powerUnitLv), "LV canonical empty chassis is electric_tool_power_unit_lv");
        helper.assertFalse(powerUnitLv.hasHead(empty), "empty power unit has no head");
        helper.assertFalse(powerUnitLv.hasBattery(empty), "empty power unit has no battery");
        helper.assertTrue(
                powerUnitLv.getEnergyCapacity(empty, GregTechTags.Energy.EU) == 0L,
                "empty power unit has 0 EU capacity");
        helper.assertFalse(
                powerUnitLv.canEnergyInjection(empty, GregTechTags.Energy.EU, 32L),
                "empty power unit rejects charging");
        helper.assertFalse(powerUnitLv.isPoweredUsable(empty), "empty power unit is not usable");
        helper.assertFalse(powerUnitLv.hasEnergyForUse(empty), "empty power unit has no energy for use");
        helper.assertFalse(
                GTToolHelper.matchesTool(GTElectricItems.ELECTRIC_WRENCH.get().emptyChassis(), GTToolType.WRENCH),
                "empty wrench does not match crafting/interaction tool checks");
        helper.assertTrue(
                GTToolHelper.isInteractionTool(GTElectricItems.ELECTRIC_WRENCH.get().emptyChassis()),
                "empty wrench keeps interaction-tool identity so machines do not open GUI");
        helper.assertTrue(
                GTToolHelper.isInteractionTool(ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis())
                        && GTToolHelper.isInteractionTool(ElectricToolAssembly.MINING_DRILL_MV.canonicalEmptyChassis())
                        && GTToolHelper.isInteractionTool(ElectricToolAssembly.MINING_DRILL_HV.canonicalEmptyChassis())
                        && GTToolHelper.isInteractionTool(ElectricToolAssembly.MIXER.canonicalEmptyChassis()),
                "all canonical empty power units and empty mixer keep interaction-tool identity");

        // 1b. Installing a battery onto an LV power unit keeps electric_tool_power_unit_lv,
        // and installing a battery onto a legacy headless chainsaw normalizes to electric_tool_power_unit_lv.
        var batteryOnUnit = new ItemStack(nicd);
        nicd.setCharge(batteryOnUnit, 25_000L);
        var unitBatQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, empty, batteryOnUnit));
        var unitBatMatch = unitBatQuery.find(manager, level);
        helper.assertTrue(unitBatMatch != null, "2x2 battery install onto LV power unit matches");
        var chargedUnit = unitBatQuery.assemble(unitBatMatch, level.registryAccess());
        helper.assertTrue(
                chargedUnit.is(powerUnitLv)
                        && !powerUnitLv.hasHead(chargedUnit)
                        && powerUnitLv.batteryItem(chargedUnit) == nicd
                        && powerUnitLv.getEnergyStored(chargedUnit, GregTechTags.Energy.EU) == 25_000L,
                "battery-only install on LV power unit preserves electric_tool_power_unit_lv and 25,000 EU");
        var legacyHeadlessChainsaw = GTElectricItems.ELECTRIC_CHAINSAW.get().emptyChassis();
        var normBatQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, legacyHeadlessChainsaw, batteryOnUnit));
        var normBatMatch = normBatQuery.find(manager, level);
        helper.assertTrue(normBatMatch != null, "2x2 battery install onto legacy headless chainsaw matches");
        var normalizedUnit = normBatQuery.assemble(normBatMatch, level.registryAccess());
        helper.assertTrue(
                normalizedUnit.is(powerUnitLv)
                        && powerUnitLv.batteryItem(normalizedUnit) == nicd
                        && powerUnitLv.getEnergyStored(normalizedUnit, GregTechTags.Energy.EU) == 25_000L,
                "battery-only install on legacy headless chainsaw normalizes to electric_tool_power_unit_lv");

        // 2. 2x2 head install alone yields headed tool with 0 EU capacity.
        var steelDrillHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Steel, 1);
        var headOnlyGrid = grid(2, 2, empty, steelDrillHead);
        var headOnlyQuery = RecipeLookupCompat.craftingQuery(headOnlyGrid);
        var headOnlyMatch = headOnlyQuery.find(manager, level);
        helper.assertTrue(headOnlyMatch != null, "2x2 head install matches");
        var headOnly = headOnlyQuery.assemble(headOnlyMatch, level.registryAccess());
        helper.assertTrue(
                drill.hasHead(headOnly) && drill.headMaterial(headOnly).resolve() == Materials.Steel.resolve(),
                "2x2 head install writes Steel head");
        helper.assertTrue(
                drill.getEnergyCapacity(headOnly, GregTechTags.Energy.EU) == 0L,
                "headed tool without battery still has 0 EU capacity");

        // 3. 2x2 battery install preserves incoming charge and records gt.battery.
        var chargedNicd = new ItemStack(nicd);
        nicd.setCharge(chargedNicd, 50_000L);
        var batGrid = grid(2, 2, headOnly, chargedNicd);
        var batQuery = RecipeLookupCompat.craftingQuery(batGrid);
        var batMatch = batQuery.find(manager, level);
        helper.assertTrue(batMatch != null, "2x2 battery install matches");
        var powered = batQuery.assemble(batMatch, level.registryAccess());
        helper.assertTrue(drill.batteryItem(powered) == nicd, "gt.battery records installed NiCd battery");
        helper.assertTrue(
                drill.getEnergyStored(powered, GregTechTags.Energy.EU) == 50_000L,
                "battery install preserves incoming EU charge");
        helper.assertTrue(drill.isPoweredUsable(powered), "headed charged tool is usable");
        helper.assertTrue(
                batQuery.remainingItems(batMatch).stream().allMatch(ItemStack::isEmpty),
                "installing first battery returns no old battery");

        // Cross-tier battery must be rejected.
        var wrongTierGrid = grid(2, 2, headOnly, new ItemStack(mvBattery));
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(wrongTierGrid).find(manager, level) == null,
                "LV tool rejects MV battery");

        // 4. 2x2 battery swap returns old battery with remaining charge and maxStackSize == 1.
        var chargedLiCo = new ItemStack(liCo);
        liCo.setCharge(chargedLiCo, 120_000L);
        var swapGrid = grid(2, 2, powered, chargedLiCo);
        var swapQuery = RecipeLookupCompat.craftingQuery(swapGrid);
        var swapMatch = swapQuery.find(manager, level);
        helper.assertTrue(swapMatch != null, "2x2 battery swap matches");
        var swapped = swapQuery.assemble(swapMatch, level.registryAccess());
        helper.assertTrue(drill.batteryItem(swapped) == liCo, "battery swap records new Li-Co battery");
        helper.assertTrue(
                drill.getEnergyStored(swapped, GregTechTags.Energy.EU) == 120_000L,
                "battery swap adopts new battery charge");
        var returnedOld = swapQuery.remainingItems(swapMatch).stream()
                .filter(s -> !s.isEmpty())
                .findFirst()
                .orElse(ItemStack.EMPTY);
        helper.assertTrue(
                returnedOld.is(nicd) && nicd.stored(returnedOld) == 50_000L && returnedOld.getMaxStackSize() == 1,
                "battery swap returns old NiCd battery with 50,000 EU and max stack size 1");

        // 5. Head swap resets wear, clears previous material enchantments, and recomputes new ones.
        GTMaterial enchantedMat = findEnchantedMiningMaterial(ElectricToolAssembly.MINING_DRILL);
        helper.assertTrue(enchantedMat != null, "catalog has an enchanted mining tool material");
        var enchantedHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, enchantedMat, 1);
        var enchGrid = grid(2, 2, swapped, enchantedHead);
        var enchQuery = RecipeLookupCompat.craftingQuery(enchGrid);
        var enchMatch = enchQuery.find(manager, level);
        helper.assertTrue(enchMatch != null, "2x2 head swap to enchanted material matches");
        var enchantedTool = enchQuery.assemble(enchMatch, level.registryAccess());
        String firstEnchId = MaterialToolEnchantments.id(
                MaterialToolEnchantments.of(
                                OriginalToolFlags.of(drill.definition().original()).mining(),
                                OriginalToolFlags.of(drill.definition().original()).weapon(),
                                OriginalToolFlags.of(drill.definition().original()).ranged(),
                                enchantedMat)
                        .keySet()
                        .iterator()
                        .next());
        helper.assertTrue(
                EnchantmentCompat.level(enchantedTool, firstEnchId, level) > 0,
                "swapped enchanted head applies material enchantment " + firstEnchId);
        // Add artificial wear, then replace head back to Steel (no material enchantments).
        StackData.update(enchantedTool, tag -> {
            var stats = tag.getCompound(GTToolHelper.ROOT);
            stats.putLong("k", 500L);
            tag.put(GTToolHelper.ROOT, stats);
        });
        var reheadGrid = grid(2, 2, enchantedTool, steelDrillHead);
        var reheadQuery = RecipeLookupCompat.craftingQuery(reheadGrid);
        var reheadMatch = reheadQuery.find(manager, level);
        helper.assertTrue(reheadMatch != null, "2x2 head swap back to Steel matches");
        var reheaded = reheadQuery.assemble(reheadMatch, level.registryAccess());
        helper.assertTrue(ElectricToolWear.damage(reheaded) == 0L, "head swap resets wear to 0");
        helper.assertTrue(
                EnchantmentCompat.level(reheaded, firstEnchId, level) == 0,
                "head swap clears previous head material enchantment");
        helper.assertTrue(
                drill.batteryItem(reheaded) == liCo
                        && drill.getEnergyStored(reheaded, GregTechTags.Energy.EU) == 120_000L,
                "head swap keeps battery and remaining EU");

        // 6. Multi-input head swaps in 2x2: mixer (3x stick) and trimmer (2x toolHeadSword).
        var mixer = ElectricToolAssembly.MIXER.item();
        var steelStick = GTItems.getStack(MaterialPrefix.stick, Materials.Steel, 1);
        var bronzeStick = GTItems.getStack(MaterialPrefix.stick, Materials.Bronze, 1);
        var mixerOk = RecipeLookupCompat.craftingQuery(
                grid(2, 2, mixer.emptyChassis(), steelStick, steelStick, steelStick));
        helper.assertTrue(mixerOk.find(manager, level) != null, "mixer 3x same-material stick head install matches");
        var mixerMixed = RecipeLookupCompat.craftingQuery(
                grid(2, 2, mixer.emptyChassis(), steelStick, steelStick, bronzeStick));
        helper.assertTrue(mixerMixed.find(manager, level) == null, "mixer rejects mixed-material sticks");
        var mixerShort = RecipeLookupCompat.craftingQuery(grid(2, 2, mixer.emptyChassis(), steelStick, steelStick));
        helper.assertTrue(mixerShort.find(manager, level) == null, "mixer rejects fewer than 3 sticks");

        var trimmer = ElectricToolAssembly.TRIMMER.item();
        var steelBlade = GTItems.getStack(MaterialPrefix.toolHeadSword, Materials.Steel, 1);
        var bronzeBlade = GTItems.getStack(MaterialPrefix.toolHeadSword, Materials.Bronze, 1);
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, trimmer.emptyChassis(), steelBlade, steelBlade))
                                .find(manager, level)
                        != null,
                "trimmer 2x same-material sword blades head install matches");
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, trimmer.emptyChassis(), steelBlade, bronzeBlade))
                                .find(manager, level)
                        == null,
                "trimmer rejects mixed-material blades");

        // 7. 3x3 modular one-step assembly (chassis + head + battery).
        var mod3x3 = RecipeLookupCompat.craftingQuery(grid(3, 3, empty, steelDrillHead, chargedNicd));
        var mod3x3Match = mod3x3.find(manager, level);
        helper.assertTrue(mod3x3Match != null, "3x3 modular assembly (chassis + head + battery) matches");
        var mod3x3Out = mod3x3.assemble(mod3x3Match, level.registryAccess());
        helper.assertTrue(
                drill.hasHead(mod3x3Out)
                        && drill.batteryItem(mod3x3Out) == nicd
                        && drill.getEnergyStored(mod3x3Out, GregTechTags.Energy.EU) == 50_000L,
                "3x3 modular assembly installs both head and charged battery");

        // 8. Same-tier power-unit family cross-head switching preserves battery and remaining EU.
        var steelChainsawHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Steel, 1);
        var toChainsawQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, reheaded, steelChainsawHead));
        var toChainsawMatch = toChainsawQuery.find(manager, level);
        helper.assertTrue(toChainsawMatch != null, "LV drill switches to LV chainsaw on chainsaw head install");
        var asChainsaw = toChainsawQuery.assemble(toChainsawMatch, level.registryAccess());
        var chainsawItem = GTElectricItems.ELECTRIC_CHAINSAW.get();
        helper.assertTrue(
                asChainsaw.is(chainsawItem)
                        && chainsawItem.hasHead(asChainsaw)
                        && chainsawItem.headMaterial(asChainsaw).resolve() == Materials.Steel.resolve()
                        && chainsawItem.batteryItem(asChainsaw) == liCo
                        && chainsawItem.getEnergyStored(asChainsaw, GregTechTags.Energy.EU) == 120_000L,
                "cross-head switch produces LV chainsaw while keeping Li-Co battery and 120,000 EU");

        var bronzeWrenchHead = GTItems.getStack(MaterialPrefix.toolHeadWrench, Materials.Bronze, 1);
        var toWrenchQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, empty, bronzeWrenchHead, chargedNicd));
        var toWrenchMatch = toWrenchQuery.find(manager, level);
        helper.assertTrue(toWrenchMatch != null, "LV empty power unit + wrench head + battery produces LV wrench");
        var asWrench = toWrenchQuery.assemble(toWrenchMatch, level.registryAccess());
        var wrenchItem = GTElectricItems.ELECTRIC_WRENCH.get();
        helper.assertTrue(
                asWrench.is(wrenchItem)
                        && wrenchItem.hasHead(asWrench)
                        && wrenchItem.headMaterial(asWrench).resolve() == Materials.Bronze.resolve()
                        && wrenchItem.batteryItem(asWrench) == nicd
                        && wrenchItem.getEnergyStored(asWrench, GregTechTags.Energy.EU) == 50_000L,
                "power unit transforms directly into Bronze LV wrench with NiCd battery and 50,000 EU");

        // 9. Legacy assembled tool without gt.battery remains usable and upgrades cleanly on first battery swap.
        var legacy = drill.assembledCharged(Materials.Steel, 128_000L);
        helper.assertFalse(drill.hasBattery(legacy), "legacy tool has no gt.battery");
        helper.assertTrue(drill.hasBatteryOrCapacity(legacy), "legacy tool keeps gt.capacity");
        helper.assertTrue(drill.isPoweredUsable(legacy), "legacy tool remains usable");
        var legacySwapQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, legacy, chargedNicd));
        var legacySwapMatch = legacySwapQuery.find(manager, level);
        helper.assertTrue(legacySwapMatch != null, "legacy tool accepts first battery upgrade");
        var upgraded = legacySwapQuery.assemble(legacySwapMatch, level.registryAccess());
        helper.assertTrue(drill.batteryItem(upgraded) == nicd, "first upgrade records gt.battery");
        helper.assertTrue(
                legacySwapQuery.remainingItems(legacySwapMatch).stream().allMatch(ItemStack::isEmpty),
                "legacy tool without gt.battery does not conjure an old battery on first swap");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void directThreeByThreeAssemblyAndHeadlessSurvivalWork(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var miningDrill = ElectricToolAssembly.MINING_DRILL;
        var nicd = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1);
        var chargedNicd = new ItemStack(nicd);
        nicd.setCharge(chargedNicd, 77_000L);

        var chassisMat = GTMaterialRegistry.get(miningDrill.definition().chassisMaterial());
        var screwdriver = GTToolItem.create(GTToolType.SCREWDRIVER, Materials.Steel, Materials.Steel);
        var drillHead = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Bronze, 1);
        var chassisScrew = GTItems.getStack(MaterialPrefix.screw, chassisMat, 1);
        var curvedPlate = GTItems.getStack(MaterialPrefix.plateCurved, chassisMat, 1);
        var motor = new ItemStack(miningDrill.motorOrPistonItem());

        // STANDARD_ASSEMBLY: "dAT", "XWX", "XVX"
        var directGrid = grid(
                3,
                3,
                screwdriver,
                drillHead,
                chassisScrew,
                curvedPlate,
                motor,
                curvedPlate,
                curvedPlate,
                chargedNicd,
                curvedPlate);
        var directQuery = RecipeLookupCompat.craftingQuery(directGrid);
        var directMatch = directQuery.find(manager, level);
        helper.assertTrue(
                directMatch != null && ElectricToolAssembly.DIRECT_RECIPE_ID.equals(directMatch.id()),
                "3x3 direct assembly matches dynamic direct recipe");
        var directOut = directQuery.assemble(directMatch, level.registryAccess());
        var drillItem = miningDrill.item();
        helper.assertTrue(
                directOut.is(drillItem)
                        && drillItem.hasHead(directOut)
                        && drillItem.headMaterial(directOut).resolve() == Materials.Bronze.resolve()
                        && drillItem.batteryItem(directOut) == nicd
                        && drillItem.getEnergyStored(directOut, GregTechTags.Energy.EU) == 77_000L,
                "3x3 direct assembly installs Bronze head, records gt.battery, and retains 77,000 EU");
        var remains = directQuery.positionedRemainingItems(directMatch);
        helper.assertTrue(
                remains.get(0).is(screwdriver.getItem()) && remains.get(0).getDamageValue() > 0,
                "3x3 direct assembly returns damaged screwdriver in slot 0");

        // 3x3 direct assembly also accepts robot_arm_*_tip and single_use_* crafting tools.
        for (String toolId : new String[] {"robot_arm_screwdriver_tip", "single_use_screwdriver"}) {
            var altTool = new ItemStack(Mc.item(Mc.gregtechId(toolId)));
            var altGrid = grid(
                    3,
                    3,
                    altTool,
                    drillHead,
                    chassisScrew,
                    curvedPlate,
                    motor,
                    curvedPlate,
                    curvedPlate,
                    chargedNicd,
                    curvedPlate);
            var altQuery = RecipeLookupCompat.craftingQuery(altGrid);
            var altMatch = altQuery.find(manager, level);
            helper.assertTrue(
                    altMatch != null && ElectricToolAssembly.DIRECT_RECIPE_ID.equals(altMatch.id()),
                    "3x3 direct assembly accepts " + toolId);
        }

        // Empty chassis static crafting (same layout with A and V empty).
        var chassisGrid = grid(
                3,
                3,
                screwdriver,
                ItemStack.EMPTY,
                chassisScrew,
                curvedPlate,
                motor,
                curvedPlate,
                curvedPlate,
                ItemStack.EMPTY,
                curvedPlate);
        var chassisQuery = RecipeLookupCompat.craftingQuery(chassisGrid);
        var chassisMatch = chassisQuery.find(manager, level);
        helper.assertTrue(
                chassisMatch != null && miningDrill.chassisRecipeId().equals(chassisMatch.id()),
                "3x3 empty chassis recipe matches");
        var powerUnitLv = GTElectricItems.powerUnit(1);
        var chassisOut = chassisQuery.assemble(chassisMatch, level.registryAccess());
        helper.assertTrue(
                chassisOut.is(powerUnitLv)
                        && !powerUnitLv.hasHead(chassisOut)
                        && powerUnitLv.getEnergyCapacity(chassisOut, GregTechTags.Energy.EU) == 0L,
                "static chassis crafting outputs bare neutral LV power unit");

        // Crafting-grid entry check: a usable electric screwdriver matches the real static chassis
        // recipe, consumes crafting energy, and returns itself in getRemainingItems.
        var electricScrewdriver = GTElectricItems.ELECTRIC_SCREWDRIVER.get();
        var usableScrewdriver = electricScrewdriver.assembled(Materials.Steel, nicd, 40_000L);
        var chassisWithElectric = grid(
                3,
                3,
                usableScrewdriver,
                ItemStack.EMPTY,
                chassisScrew,
                curvedPlate,
                motor,
                curvedPlate,
                curvedPlate,
                ItemStack.EMPTY,
                curvedPlate);
        var electricChassisQuery = RecipeLookupCompat.craftingQuery(chassisWithElectric);
        var electricChassisMatch = electricChassisQuery.find(manager, level);
        helper.assertTrue(electricChassisMatch != null, "usable electric screwdriver matches static chassis recipe");
        var electricChassisOut = electricChassisQuery.assemble(electricChassisMatch, level.registryAccess());
        helper.assertTrue(
                electricChassisOut.is(powerUnitLv) && !powerUnitLv.hasHead(electricChassisOut),
                "chassis recipe with electric screwdriver outputs bare neutral LV power unit");
        var electricRemains = electricChassisQuery.remainingItems(electricChassisMatch);
        var returnedScrewdriver = electricRemains.get(0);
        long expectedAfterCraft = 40_000L - ElectricToolWear.craftEnergy(electricScrewdriver);
        helper.assertTrue(
                returnedScrewdriver.is(electricScrewdriver)
                        && electricScrewdriver.hasHead(returnedScrewdriver)
                        && electricScrewdriver.getEnergyStored(returnedScrewdriver, GregTechTags.Energy.EU)
                                == expectedAfterCraft,
                "static chassis recipe consumes screwdriver craftEnergy and returns headed screwdriver");

        // Deterministic wear-exhaustion check: wearing a head to its maximum via ElectricToolWear
        // causes normalizedHeadless to produce a clean canonical chassis identical to a fresh one.
        var electricChainsaw = GTElectricItems.ELECTRIC_CHAINSAW.get();
        var wornChainsaw = electricChainsaw.assembled(Materials.Steel, nicd, 40_000L);
        long chainsawMaxWear = ElectricToolWear.maximum(electricChainsaw, wornChainsaw);
        StackData.update(wornChainsaw, tag -> {
            var stats = tag.getCompound(GTToolHelper.ROOT);
            stats.putLong("k", chainsawMaxWear - 1L);
            tag.put(GTToolHelper.ROOT, stats);
        });
        ElectricToolWear.apply(electricChainsaw, wornChainsaw, 100L, bound -> 0);
        helper.assertTrue(
                ElectricToolWear.broken(electricChainsaw, wornChainsaw),
                "deterministic wear roll reaches broken threshold");
        var normalizedFromChainsaw = electricChainsaw.normalizedHeadless(wornChainsaw);
        var expectedHeadlessPowerUnit = ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis();
        powerUnitLv.installBattery(expectedHeadlessPowerUnit, nicd, 40_000L);
        helper.assertTrue(
                sameStackData(normalizedFromChainsaw, expectedHeadlessPowerUnit),
                "worn chainsaw normalizes to exact canonical LV power unit data");

        // World headless survival via inventoryTick: worn-out LV chainsaw normalizes to canonical LV power unit
        // and awards old Bronze head scrapGt to the player.
        var survivalPlayer = mockPlayer(helper, false);
        var worldBrokenChainsaw = electricChainsaw.assembled(Materials.Bronze, nicd, 40_000L);
        long bronzeMax = ElectricToolWear.maximum(electricChainsaw, worldBrokenChainsaw);
        StackData.update(worldBrokenChainsaw, tag -> {
            var stats = tag.getCompound(GTToolHelper.ROOT);
            stats.putLong("k", bronzeMax);
            tag.put(GTToolHelper.ROOT, stats);
        });
        survivalPlayer.getInventory().setItem(0, worldBrokenChainsaw);
        electricChainsaw.inventoryTick(worldBrokenChainsaw, level, survivalPlayer, 0, true);
        var slotAfterBreak = survivalPlayer.getInventory().getItem(0);
        helper.assertTrue(
                slotAfterBreak.is(powerUnitLv)
                        && !powerUnitLv.hasHead(slotAfterBreak)
                        && powerUnitLv.batteryItem(slotAfterBreak) == nicd
                        && powerUnitLv.getEnergyStored(slotAfterBreak, GregTechTags.Energy.EU) == 40_000L,
                "world break normalizes LV chainsaw slot to canonical LV power unit with battery and 40,000 EU");
        var expectedScrap = GTItems.getStack(MaterialPrefix.scrapGt, Materials.Bronze, 1).getItem();
        boolean receivedScrap = false;
        for (int i = 0; i < survivalPlayer.getInventory().getContainerSize(); i++) {
            if (survivalPlayer.getInventory().getItem(i).is(expectedScrap)) {
                receivedScrap = true;
                break;
            }
        }
        helper.assertTrue(receivedScrap, "world break awards old head Bronze scrapGt to player");

        // BehaviorPlaceDynamite blocks headless hand drill in both survival and creative modes.
        var handDrill = GTElectricItems.ELECTRIC_DRILL.get();
        var dynamite = new ItemStack(Mc.item(Mc.gregtechId("dynamite")));
        BlockPos supportRel = new BlockPos(1, 2, 1);
        helper.setBlock(supportRel, Blocks.STONE);
        BlockPos supportAbs = helper.absolutePos(supportRel);
        var hit = new BlockHitResult(Vec3.atCenterOf(supportAbs), Direction.UP, supportAbs, false);
        for (boolean creative : new boolean[] {false, true}) {
            var tester = mockPlayer(helper, creative);
            var headlessDrill = handDrill.emptyChassis();
            handDrill.installBattery(headlessDrill, nicd, 50_000L);
            tester.getInventory().setItem(0, headlessDrill);
            tester.getInventory().setItem(1, dynamite.copy());
            var ctx = new UseOnContext(level, tester, InteractionHand.MAIN_HAND, headlessDrill, hit);
            helper.assertTrue(
                    BehaviorPlaceDynamite.use(handDrill, headlessDrill, ctx) == InteractionResult.PASS,
                    "BehaviorPlaceDynamite rejects headless hand drill (creative=" + creative + ")");

            var noBatteryDrill = handDrill.installHead(handDrill.emptyChassis(), Materials.Steel);
            tester.getInventory().setItem(0, noBatteryDrill);
            var noBatCtx = new UseOnContext(level, tester, InteractionHand.MAIN_HAND, noBatteryDrill, hit);
            helper.assertTrue(
                    BehaviorPlaceDynamite.use(handDrill, noBatteryDrill, noBatCtx) == InteractionResult.PASS
                            && !handDrill.consumeEnergy(noBatteryDrill, tester),
                    "BehaviorPlaceDynamite and consumeEnergy reject no-battery hand drill (creative=" + creative + ")");

            var brokenDrill = handDrill.assembled(Materials.Steel, nicd, 50_000L);
            long drillMax = ElectricToolWear.maximum(handDrill, brokenDrill);
            StackData.update(brokenDrill, tag -> {
                var stats = tag.getCompound(GTToolHelper.ROOT);
                stats.putLong("k", drillMax);
                tag.put(GTToolHelper.ROOT, stats);
            });
            tester.getInventory().setItem(0, brokenDrill);
            var brokenCtx = new UseOnContext(level, tester, InteractionHand.MAIN_HAND, brokenDrill, hit);
            helper.assertTrue(
                    BehaviorPlaceDynamite.use(handDrill, brokenDrill, brokenCtx) == InteractionResult.PASS
                            && !handDrill.consumeEnergy(brokenDrill, tester),
                    "BehaviorPlaceDynamite and consumeEnergy reject broken-head hand drill (creative=" + creative
                            + ")");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 200)
    public static void viewerCatalogMaterialAtlasAndCreativeContentsStayConsistent(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        helper.assertTrue(
                ElectricToolModularCatalog.isModularActive(manager)
                        && ElectricToolModularCatalog.isDirectActive(manager),
                "both modular and direct dynamic electric tool recipes are active");
        for (var assembly : ElectricToolAssembly.values()) {
            var validMaterials = assembly.validMaterials();
            helper.assertTrue(
                    !validMaterials.isEmpty()
                            && validMaterials.contains(Materials.Steel)
                            && validMaterials.contains(Materials.Bronze),
                    "assembly " + assembly.id + " must retain eligible representative materials");
            var batteries = assembly.compatibleBatteries();
            helper.assertTrue(
                    !batteries.isEmpty()
                            && batteries.contains(assembly.defaultBattery())
                            && batteries.stream().allMatch(b -> b.spec().energyType() == GregTechTags.Energy.EU
                                    && b.spec().tier() == assembly.definition().tier()
                                    && b.spec().capacity() > 0),
                    "assembly " + assembly.id + " compatible batteries must match tier, EU type, and include default");
            var modularDisplay = assembly.modularDisplayRecipe(Materials.Steel);
            var directDisplay = assembly.directDisplayRecipe(Materials.Steel);
            helper.assertTrue(
                    modularDisplay != null && directDisplay != null,
                    "both modular and direct vanilla display recipes build for " + assembly.id);
            helper.assertTrue(
                    modularDisplay.getIngredients().size() == assembly.headInputCount() + 2,
                    "modular display recipe ingredient count matches chassis + heads + battery for " + assembly.id);
        }

        // Neither empty chassis nor assembled electric tools may combine via vanilla RepairItemRecipe.
        var drill = ElectricToolAssembly.MINING_DRILL.item();
        var trimmer = ElectricToolAssembly.TRIMMER.item();
        var emptyTrimmer = trimmer.emptyChassis();
        helper.assertTrue(!trimmer.isRepairable(emptyTrimmer), "empty electric chassis is not vanilla-repairable");
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, emptyTrimmer, emptyTrimmer)).find(manager, level) == null,
                "two empty electric chassis must not match any vanilla repair/combine crafting recipe");
        var assembledDrill = drill.assembled(Materials.Steel, 32_000L);
        helper.assertTrue(!drill.isRepairable(assembledDrill), "assembled electric tool is not vanilla-repairable");
        helper.assertTrue(
                RecipeLookupCompat.craftingQuery(grid(2, 2, assembledDrill, assembledDrill)).find(manager, level)
                        == null,
                "two assembled electric tools must not match any vanilla repair/combine crafting recipe");

        helper.assertTrue(
                "empty".equals(ElectricToolModularCatalog.viewerSubtype(drill.emptyChassis())),
                "empty chassis subtype is 'empty'");
        helper.assertTrue(
                "headed_unpowered".equals(ElectricToolModularCatalog.viewerSubtype(assembledDrill)),
                "0 EU headed tool gets unpowered subtype so EMI '+' will not fill dead tools into crafting grids");
        helper.assertTrue(
                "headed_powered".equals(
                        ElectricToolModularCatalog.viewerSubtype(drill.assembledCharged(Materials.Steel, 32_000L))),
                "powered headed tool gets usable subtype matching crafting-tool catalyst slots across materials");

        // Unpowered headed tools resolve a full-charge lookup twin for R/U queries while keeping
        // their "headed_unpowered" subtype so '+' transfer never fills dead tools into grids.
        var chargedLookup = ElectricToolModularCatalog.chargedLookupStack(assembledDrill);
        helper.assertTrue(
                !chargedLookup.isEmpty()
                        && drill.isPoweredUsable(chargedLookup)
                        && "headed_powered".equals(ElectricToolModularCatalog.viewerSubtype(chargedLookup))
                        && drill.headMaterial(chargedLookup) == Materials.Steel,
                "0 EU headed tool resolves a full-charge lookup twin");
        helper.assertTrue(
                ElectricToolModularCatalog.chargedLookupStack(drill.emptyChassis()).isEmpty(),
                "empty chassis does not redirect to a charged headed tool");
        helper.assertTrue(
                ElectricToolModularCatalog.chargedLookupStack(drill.assembledCharged(Materials.Steel, 32_000L))
                        .isEmpty(),
                "already-powered tool does not need a lookup twin");

        // Unpowered electric wrench in monkey-wrench mode preserves gt.monkey_wrench on its lookup twin.
        var electricWrench = ElectricToolAssembly.WRENCH.item();
        var unpoweredMonkey = electricWrench.assembled(Materials.Steel, 32_000L);
        gregtech.bridge.stack.StackData.putBoolean(unpoweredMonkey, "gt.monkey_wrench", true);
        var chargedMonkey = ElectricToolModularCatalog.chargedLookupStack(unpoweredMonkey);
        helper.assertTrue(
                !chargedMonkey.isEmpty()
                        && electricWrench.isPoweredUsable(chargedMonkey)
                        && electricWrench.monkeyWrenchMode(chargedMonkey),
                "0 EU monkey-wrench electric wrench preserves monkey-wrench mode on charged lookup twin");

        // Bar visibility & color contract: brand-new uncharged or full-charge tools hide bars (so
        // creative/EMI/REMI group icons stay clean); partial-charge or worn tools show green durability
        // bar at bottom (+ blue EU bar via decorator); headless charged chassis shows blue EU bar.
        helper.assertTrue(!drill.isBarVisible(drill.emptyChassis()), "empty chassis hides bar");
        helper.assertTrue(!drill.isBarVisible(assembledDrill), "fresh uncharged electric tool hides bar");
        var fullChargedDrill = drill.assembledCharged(Materials.Steel, 32_000L);
        helper.assertTrue(
                !drill.isBarVisible(fullChargedDrill) && !drill.showsDualBars(fullChargedDrill),
                "brand-new 100% charged electric tool hides bars for clean EMI/creative icons");
        var partialDrill = drill.assembled(Materials.Steel, ElectricToolAssembly.MINING_DRILL.defaultBattery(), 16_000L);
        helper.assertTrue(
                drill.isBarVisible(partialDrill)
                        && drill.showsDualBars(partialDrill)
                        && drill.getBarWidth(partialDrill) == 13
                        && drill.getBarColor(partialDrill) != ElectricToolItem.ENERGY_BAR_COLOR,
                "partially charged electric tool shows full green durability bar plus blue EU bar");
        var headlessCharged = drill.stripBrokenHead(fullChargedDrill.copy());
        helper.assertTrue(
                drill.isBarVisible(headlessCharged)
                        && drill.getBarWidth(headlessCharged) == 13
                        && drill.getBarColor(headlessCharged) == ElectricToolItem.ENERGY_BAR_COLOR,
                "headless charged chassis shows blue EU bar");

        helper.assertTrue(
                MaterialAtlas.toolMaterial(drill.emptyChassis()) == null,
                "empty chassis has no MaterialAtlas tool material");
        var atlas = MaterialAtlasTestFixtures.sharedReadOnlyAtlas(level);
        var materialPages = atlas.pages(MaterialAtlas.Kind.MATERIAL);
        var steelPage = materialPages.stream()
                .filter(p -> p.entry().material.resolve() == Materials.Steel.resolve())
                .findFirst()
                .orElse(null);
        helper.assertTrue(steelPage != null, "Steel atlas page exists");
        for (var tool : steelPage.entry().tools) {
            if (tool.output().getItem() instanceof ElectricToolItem electric) {
                helper.assertTrue(
                        electric.hasHead(tool.output())
                                && electric.headMaterial(tool.output()).resolve() == Materials.Steel.resolve()
                                && tool.id().getPath().startsWith("/electric_tools/"),
                        "Steel atlas electric tool previews must carry headed Steel output and EMI leading slash ID");
            }
        }
        var bronzePage = materialPages.stream()
                .filter(p -> p.entry().material.resolve() == Materials.Bronze.resolve())
                .findFirst()
                .orElse(null);
        long expectedBronzeElectric = Arrays.stream(ElectricToolAssembly.values())
                .filter(a -> a.supportsMaterial(Materials.Bronze))
                .count();
        long bronzeElectric = bronzePage == null
                ? 0
                : bronzePage.entry().tools.stream()
                        .filter(t -> t.output().getItem() instanceof ElectricToolItem)
                        .count();
        helper.assertTrue(
                expectedBronzeElectric > 0 && bronzeElectric == expectedBronzeElectric,
                "Bronze atlas must retain all eligible electric tool previews, expected "
                        + expectedBronzeElectric + ", found " + bronzeElectric);

        var creativeTools = OriginCreativeContents.contents("tools");
        long expectedEmptyCreative = Arrays.stream(ElectricToolAssembly.values())
                .filter(ElectricToolAssembly::isChassisCarrier)
                .count();
        long expectedPowerUnitsCreative = Arrays.stream(ElectricToolAssembly.values())
                .filter(ElectricToolAssembly::isPowerUnit)
                .mapToInt(a -> a.definition().tier())
                .distinct()
                .count();
        long expectedAssembledCreative = ElectricToolAssembly.values().length;
        long emptyCreative = creativeTools.stream()
                .filter(s -> s.getItem() instanceof ElectricToolItem e && !e.hasHead(s))
                .count();
        long powerUnitsCreative = creativeTools.stream()
                .filter(s -> s.getItem() instanceof ElectricToolItem e && e.isPowerUnitItem())
                .count();
        long assembledCreative = creativeTools.stream()
                .filter(s -> s.getItem() instanceof ElectricToolItem e && e.hasHead(s) && e.hasBattery(s))
                .count();
        helper.assertTrue(
                emptyCreative == expectedEmptyCreative,
                "creative tab includes every canonical empty chassis, expected "
                        + expectedEmptyCreative + ", found " + emptyCreative);
        helper.assertTrue(
                powerUnitsCreative == expectedPowerUnitsCreative,
                "creative tab includes every dedicated power unit tier, expected "
                        + expectedPowerUnitsCreative + ", found " + powerUnitsCreative);
        helper.assertTrue(
                assembledCreative == expectedAssembledCreative,
                "creative tab includes every assembled electric tool, expected "
                        + expectedAssembledCreative + ", found " + assembledCreative);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void electricToolEnchantmentSuspensionAndGrindstoneGuards(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var nicd = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1);

        // No-battery and 0-EU Steel chainsaw must not carry material Sharpness and must cancel melee left-clicks.
        var lvPowerUnit = ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis();
        var steelChainsawHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Steel, 1);
        var noBatQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, lvPowerUnit, steelChainsawHead));
        var noBatMatch = noBatQuery.find(manager, level);
        helper.assertTrue(noBatMatch != null, "2x2 power unit + chainsaw head matches");
        var noBatChainsaw = noBatQuery.assemble(noBatMatch, level.registryAccess());
        var chainsawItem = ElectricToolAssembly.CHAINSAW.item();
        helper.assertTrue(
                noBatChainsaw.is(chainsawItem)
                        && !chainsawItem.hasBattery(noBatChainsaw)
                        && EnchantmentCompat.level(noBatChainsaw, "sharpness", level) == 0,
                "no-battery Steel chainsaw must not carry Sharpness");

        var survival = mockPlayer(helper, false);
        chainsawItem.inventoryTick(noBatChainsaw, level, survival, 0, true);
        var golem = net.minecraft.world.entity.EntityType.IRON_GOLEM.create(level);
        helper.assertTrue(golem != null, "iron golem spawns for melee guard check");
        helper.assertTrue(
                chainsawItem.onLeftClickEntity(noBatChainsaw, survival, golem),
                "no-battery chainsaw cancels melee attack via onLeftClickEntity");
        helper.assertTrue(
                EnchantmentCompat.damageBonus(noBatChainsaw, golem, level.damageSources().playerAttack(survival))
                        == 0.0F,
                "no-battery Steel chainsaw deals zero enchantment bonus damage");
        chainsawItem.hurtEnemy(noBatChainsaw, golem, survival);
        helper.assertTrue(ElectricToolWear.damage(noBatChainsaw) == 0L, "no-battery chainsaw takes no wear on hit");

        // Charging applies material Sharpness; draining suspends only material Sharpness while
        // preserving external non-material enchantments (Fortune I) and restoring Sharpness on recharge.
        var unchargedQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, noBatChainsaw, new ItemStack(nicd)));
        var unchargedMatch = unchargedQuery.find(manager, level);
        helper.assertTrue(unchargedMatch != null, "2x2 battery install on headed chainsaw matches");
        var chainsaw = unchargedQuery.assemble(unchargedMatch, level.registryAccess());
        helper.assertTrue(
                EnchantmentCompat.level(chainsaw, "sharpness", level) == 0
                        && chainsawItem.onLeftClickEntity(chainsaw, survival, golem),
                "0-EU Steel chainsaw has no Sharpness and cancels melee attacks");
        EnchantmentCompat.enchantFortune(chainsaw, 1, level);
        long injected = chainsawItem.doEnergyInjection(
                GregTechTags.Energy.EU, chainsaw, 32L, 1L, level, helper.absolutePos(BlockPos.ZERO), true);
        helper.assertTrue(
                injected > 0
                        && !chainsawItem.onLeftClickEntity(chainsaw, survival, golem)
                        && EnchantmentCompat.level(chainsaw, "sharpness", level) > 0
                        && EnchantmentCompat.fortune(chainsaw, level) == 1,
                "charging applies Sharpness, enables melee, and preserves external Fortune I");

        chainsawItem.consumeInteractionEnergy(chainsaw, 32L, survival);
        helper.assertTrue(
                chainsawItem.getEnergyStored(chainsaw, GregTechTags.Energy.EU) == 0L
                        && EnchantmentCompat.level(chainsaw, "sharpness", level) == 0
                        && EnchantmentCompat.fortune(chainsaw, level) == 1
                        && chainsawItem.onLeftClickEntity(chainsaw, survival, golem),
                "draining to 0 EU suspends Sharpness without erasing external Fortune I");

        chainsawItem.doEnergyInjection(
                GregTechTags.Energy.EU, chainsaw, 32L, 1L, level, helper.absolutePos(BlockPos.ZERO), true);
        helper.assertTrue(
                EnchantmentCompat.level(chainsaw, "sharpness", level) > 0
                        && EnchantmentCompat.fortune(chainsaw, level) == 1,
                "recharging restores suspended Sharpness while keeping Fortune I");

        // Steady-state inventoryTick fast paths preserve enchantments on powered tools, stay no-op
        // on 0-EU tools and empty chassis, and never resurrect cleared enchantments.
        for (int tick = 0; tick < 8; tick++) {
            chainsawItem.inventoryTick(chainsaw, level, survival, 0, true);
            chainsawItem.inventoryTick(noBatChainsaw, level, survival, 1, false);
            GTElectricItems.powerUnit(1).inventoryTick(lvPowerUnit, level, survival, 2, false);
        }
        helper.assertTrue(
                EnchantmentCompat.level(chainsaw, "sharpness", level) > 0
                        && EnchantmentCompat.fortune(chainsaw, level) == 1
                        && EnchantmentCompat.level(noBatChainsaw, "sharpness", level) == 0,
                "repeated steady-state inventoryTick preserves powered enchantments and keeps unpowered tools clear");

        // External disenchanting simulation: clearing enchantments while powered must NOT be
        // resurrected by draining and recharging (gt.material_enchantments.v2 stays set).
        EnchantmentCompat.clear(chainsaw);
        chainsawItem.consumeInteractionEnergy(chainsaw, 32L, survival);
        chainsawItem.doEnergyInjection(
                GregTechTags.Energy.EU, chainsaw, 32L, 1L, level, helper.absolutePos(BlockPos.ZERO), true);
        helper.assertTrue(
                EnchantmentCompat.level(chainsaw, "sharpness", level) == 0,
                "externally disenchanted powered tool must not regenerate material Sharpness on drain/recharge");
        golem.discard();

        // Vanilla grindstone and GT grindstone guard must exclude electric tools and enchanted ammo.
        var chargedChainsaw = chainsawItem.assembledCharged(Materials.Steel, nicd);
        var enchantedBullet = GTItems.getStack(MaterialPrefix.bulletGtSmall, Materials.Steel, 1);
        MaterialEnchantmentStacks.applyAmmo(enchantedBullet, level);
        helper.assertTrue(
                ToolRepairGuard.blocksDisenchant(chargedChainsaw)
                        && ToolRepairGuard.blocksGrindstone(chargedChainsaw, ItemStack.EMPTY)
                        && ToolRepairGuard.blocksDisenchant(enchantedBullet)
                        && ToolRepairGuard.blocksGrindstone(enchantedBullet, ItemStack.EMPTY),
                "grindstone and disenchant guards exclude both electric tools and material ammunition");
        var pistol = (GunToolItem) GTToolItems.get(GTToolType.PISTOL);
        var casing = GTItems.getStack(MaterialPrefix.bulletGtSmall, Materials.Empty);
        MaterialEnchantmentStacks.applyAmmo(casing, level);
        MaterialItem.consumeAmmoOnAttack(casing, survival, survival);
        helper.assertTrue(pistol.accepts(enchantedBullet)
                        && !pistol.accepts(GTItems.getStack(MaterialPrefix.bulletGtMedium, Materials.Steel))
                        && !pistol.accepts(casing) && !ToolRepairGuard.blocksDisenchant(casing)
                        && casing.getCount() == 1 && !StackData.hasAnyData(casing),
                "a pistol requires a complete bullet of its caliber; an empty casing has no ammunition effects");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void leakPlugProtectsNativeStorageBlocksButAllowsGravel(GameTestHelper helper) {
        var player = mockPlayer(helper, false);
        var level = helper.getLevel();
        var base = helper.absolutePos(new BlockPos(1, 1, 1));
        level.setBlockAndUpdate(base, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(base.above(), Blocks.WATER.defaultBlockState());
        var inventory = player.getInventory();
        inventory.setItem(32, new ItemStack(Blocks.GRAVEL));
        inventory.setItem(33, new ItemStack(Blocks.COBBLESTONE));
        inventory.setItem(34, new ItemStack(Blocks.STONE));
        inventory.setItem(35, new ItemStack(Mc.item(Mc.gregtechId("sand_magnetite"))));
        var hit = new BlockHitResult(Vec3.atCenterOf(base), Direction.UP, base, false);
        var overrides = new PackFormOverrides(Map.of(
                Blocks.STONE.asItem(), Optional.of(FormIdentity.block(BlockMaterialPrefix.blockIngot, Materials.Iron)),
                Blocks.COBBLESTONE.asItem(), Optional.of(FormIdentity.item(MaterialPrefix.oreDense, Materials.Iron))));
        try (var generation = MaterialGeneration.begin(overrides)) {
            ItemMaterialForms.publishTags(new ItemFormTags.Import(Map.of(), Map.of()));
            var result = BehaviorPlugLeak.use(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            helper.assertTrue(result.consumesAction() && level.getBlockState(base.above()).is(Blocks.GRAVEL)
                            && inventory.getItem(32).isEmpty() && inventory.getItem(33).getCount() == 1
                            && inventory.getItem(34).getCount() == 1 && inventory.getItem(35).getCount() == 1,
                    "a leak plug skips black sand and pack-bound material blocks but may use the vanilla gravel alias");
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void electricToolWrenchModeNormalizationAndCustomName(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();
        var nicd = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.NICKEL_CADMIUM, 1);
        var liCo = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 1);
        var survival = mockPlayer(helper, false);

        // Electric wrench without battery or with 0 EU must not toggle monkey-wrench mode.
        var wrenchItem = ElectricToolAssembly.WRENCH.item();
        var stonePos = helper.absolutePos(new BlockPos(1, 2, 1));
        level.setBlockAndUpdate(stonePos, Blocks.STONE.defaultBlockState());
        survival.setShiftKeyDown(true);
        var noBatWrench = wrenchItem.installHead(wrenchItem.emptyChassis(), Materials.Steel);
        var zeroEuWrench = wrenchItem.assembled(Materials.Steel, nicd, 0L);
        var chargedWrench = wrenchItem.assembled(Materials.Steel, nicd, 1_000L);
        var stoneHit = new BlockHitResult(Vec3.atCenterOf(stonePos), Direction.UP, stonePos, false);

        survival.setItemInHand(InteractionHand.MAIN_HAND, noBatWrench);
        helper.assertTrue(
                wrenchItem.useOn(new UseOnContext(survival, InteractionHand.MAIN_HAND, stoneHit))
                                == InteractionResult.PASS
                        && !wrenchItem.monkeyWrenchMode(noBatWrench),
                "no-battery electric wrench cannot toggle monkey-wrench mode");
        survival.setItemInHand(InteractionHand.MAIN_HAND, zeroEuWrench);
        helper.assertTrue(
                wrenchItem.useOn(new UseOnContext(survival, InteractionHand.MAIN_HAND, stoneHit))
                                == InteractionResult.PASS
                        && !wrenchItem.monkeyWrenchMode(zeroEuWrench),
                "0-EU electric wrench cannot toggle monkey-wrench mode");
        survival.setItemInHand(InteractionHand.MAIN_HAND, chargedWrench);
        helper.assertTrue(
                wrenchItem.useOn(new UseOnContext(survival, InteractionHand.MAIN_HAND, stoneHit)).consumesAction()
                        && wrenchItem.monkeyWrenchMode(chargedWrench),
                "charged electric wrench toggles monkey-wrench mode");

        // Cross-tool head swap and headless normalization preserve custom name & external Fortune I,
        // clear monkey-wrench mode, and produce identical canonical data for drill and chainsaw.
        Mc.setCustomName(chargedWrench, net.minecraft.network.chat.Component.literal("Precision Driver"));
        EnchantmentCompat.enchantFortune(chargedWrench, 1, level);
        var steelChainsawHead = GTItems.getStack(MaterialPrefix.toolHeadChainsaw, Materials.Steel, 1);
        var crossSwapQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, chargedWrench, steelChainsawHead));
        var crossSwapMatch = crossSwapQuery.find(manager, level);
        helper.assertTrue(crossSwapMatch != null, "2x2 cross-tool swap from renamed wrench to chainsaw matches");
        var renamedChainsaw = crossSwapQuery.assemble(crossSwapMatch, level.registryAccess());
        var chainsawItem = ElectricToolAssembly.CHAINSAW.item();
        helper.assertTrue(
                renamedChainsaw.is(chainsawItem)
                        && "Precision Driver".equals(renamedChainsaw.getHoverName().getString())
                        && EnchantmentCompat.fortune(renamedChainsaw, level) == 1,
                "cross-tool head swap preserves custom name and external Fortune I");

        var powerUnitLv = GTElectricItems.powerUnit(1);
        var normalizedChainsaw = chainsawItem.normalizedHeadless(renamedChainsaw.copy());
        helper.assertTrue(
                normalizedChainsaw.is(powerUnitLv)
                        && "Precision Driver".equals(normalizedChainsaw.getHoverName().getString())
                        && EnchantmentCompat.fortune(normalizedChainsaw, level) == 1,
                "headless normalization produces LV power unit while preserving custom name and external Fortune I");

        var drillItem = ElectricToolAssembly.MINING_DRILL.item();
        var plainDrill = drillItem.assembled(Materials.Steel, nicd, 1_000L);
        var plainChainsaw = chainsawItem.assembled(Materials.Steel, nicd, 1_000L);
        var strippedDrill = drillItem.normalizedHeadless(plainDrill);
        var strippedChainsaw = chainsawItem.normalizedHeadless(plainChainsaw);
        var monkeyWrenchToStrip = wrenchItem.assembled(Materials.Steel, nicd, 1_000L);
        StackData.putBoolean(monkeyWrenchToStrip, "gt.monkey_wrench", true);
        helper.assertTrue(wrenchItem.monkeyWrenchMode(monkeyWrenchToStrip), "precondition: monkey-wrench mode enabled");
        var strippedWrench = wrenchItem.stripBrokenHead(monkeyWrenchToStrip);
        helper.assertTrue(
                sameStackData(strippedDrill, strippedChainsaw),
                "normalized headless mining drill and chainsaw produce identical item data");
        helper.assertFalse(
                wrenchItem.monkeyWrenchMode(strippedWrench),
                "stripBrokenHead clears gt.monkey_wrench mode flag");

        // Battery-only swap on a non-canonical headless chassis normalizes it to the canonical power unit.
        var nonCanonicalHeadless = chainsawItem.emptyChassis();
        chainsawItem.installBattery(nonCanonicalHeadless, nicd, 500L);
        var chargedLiCo = new ItemStack(liCo);
        liCo.setCharge(chargedLiCo, 120_000L);
        var normSwapQuery = RecipeLookupCompat.craftingQuery(grid(2, 2, nonCanonicalHeadless, chargedLiCo));
        var normSwapMatch = normSwapQuery.find(manager, level);
        helper.assertTrue(normSwapMatch != null, "battery swap on non-canonical headless chainsaw matches");
        var normalizedAfterBattery = normSwapQuery.assemble(normSwapMatch, level.registryAccess());
        var expectedCanonical = ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis();
        powerUnitLv.installBattery(expectedCanonical, liCo, 120_000L);
        helper.assertTrue(
                sameStackData(normalizedAfterBattery, expectedCanonical),
                "battery-only swap on non-canonical headless chassis normalizes to clean canonical power unit");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = BATCH, timeoutTicks = 60)
    public static void electricToolViewerTagsAndJeiLookupConsistency(GameTestHelper helper) {
        var level = helper.getLevel();
        var manager = level.getRecipeManager();

        // Canonical tag agreement across head forms, curved plates, long rods, and Aluminium chassis parts.
        String longRodTag = MaterialTagNames.canonicalRecipeTag(
                MaterialPrefix.stickLong.getName(), MaterialTagNames.materialName(Materials.SteelGalvanized));
        helper.assertTrue(
                "gt6ce:crafting_inputs/long_rods/steel_galvanized".equals(longRodTag),
                "SteelGalvanized stickLong uses canonical consumer tag");
        helper.assertTrue(
                "gt6ce:tool_head_drill/steel".equals(MaterialTagNames.canonicalRecipeTag(
                        MaterialPrefix.toolHeadDrill.getName(), MaterialTagNames.materialName(Materials.Steel))),
                "toolHeadDrill uses canonical gt6ce tag");
        helper.assertTrue(
                "gt6ce:plate_curved/steel_galvanized".equals(MaterialTagNames.canonicalRecipeTag(
                        MaterialPrefix.plateCurved.getName(),
                        MaterialTagNames.materialName(Materials.SteelGalvanized))),
                "plateCurved uses canonical gt6ce tag");

        for (var assembly : ElectricToolAssembly.values()) {
            for (String row : assembly.rows()) {
                for (int c = 0; c < row.length(); c++) {
                    char symbol = row.charAt(c);
                    if (symbol == ' '
                            || symbol == 'A'
                            || symbol == 'S'
                            || symbol == 'V'
                            || assembly.isCraftingToolSymbol(symbol)) continue;
                    var items = assembly.fixedDisplayIngredient(symbol).getItems();
                    helper.assertTrue(
                            items.length > 0, assembly.id + " fixed display slot '" + symbol + "' has resolved items");
                    for (var candidate : items) {
                        helper.assertTrue(
                                assembly.matchesFixedSlot(symbol, candidate),
                                assembly.id + " runtime fixed slot '" + symbol + "' must accept display item "
                                        + candidate);
                    }
                }
            }
        }

        // CraftingToolIngredient rejects headless and unpowered electric tools while accepting any
        // charged non-steel electric tool (protects vanilla RecipeManager and AE2 crafting transfers
        // such as integrated-circuit reconfiguration recipes).
        var integratedCircuit8 = RecipeLookupCompat.byKey(
                manager, Mc.gregtechId("hand_components/integrated_circuit_8"));
        helper.assertTrue(
                integratedCircuit8 instanceof ToolShapedRecipe,
                "integrated_circuit_8 recipe must be present in RecipeManager");
        var screwdriverSlot = ((ToolShapedRecipe) integratedCircuit8).getIngredients().get(0);
        var electricScrewdriver = GTElectricItems.ELECTRIC_SCREWDRIVER.get();
        var bronzeScrewdriver = electricScrewdriver.assembledCharged(
                Materials.Bronze, ElectricToolAssembly.SCREWDRIVER.defaultBattery());
        var unpoweredBronzeScrewdriver = electricScrewdriver.assembled(
                Materials.Bronze, ElectricToolAssembly.SCREWDRIVER.defaultBattery(), 0L);
        helper.assertFalse(
                screwdriverSlot.test(electricScrewdriver.emptyChassis()),
                "CraftingToolIngredient must reject bare empty electric screwdriver chassis");
        helper.assertFalse(
                screwdriverSlot.test(unpoweredBronzeScrewdriver),
                "CraftingToolIngredient must reject 0-EU electric screwdriver");
        helper.assertTrue(
                screwdriverSlot.test(bronzeScrewdriver),
                "CraftingToolIngredient must accept charged non-steel electric screwdriver");

        // CraftingToolIngredient display samples for manual GTToolItem (and PocketToolItem) must
        // carry GT.ToolStats and pass real ToolShapedRecipe crafting matching on power_unit_lv.
        var powerUnitRecipe = RecipeLookupCompat.byKey(
                manager, ElectricToolAssembly.MINING_DRILL.chassisRecipeId());
        helper.assertTrue(
                powerUnitRecipe instanceof ToolShapedRecipe,
                "power_unit_lv chassis recipe must be present in RecipeManager");
        var powerUnitScrewdriverSlot = ((ToolShapedRecipe) powerUnitRecipe).getIngredients().get(0);
        ItemStack manualDisplayScrewdriver = ItemStack.EMPTY;
        ItemStack pocketDisplayScrewdriver = ItemStack.EMPTY;
        for (var candidate : powerUnitScrewdriverSlot.getItems()) {
            if (candidate.getItem() instanceof gregtech.content.item.PocketToolItem) {
                pocketDisplayScrewdriver = candidate;
            } else if (candidate.getItem() instanceof GTToolItem) {
                manualDisplayScrewdriver = candidate;
            }
        }
        helper.assertTrue(
                GTToolHelper.isUsable(manualDisplayScrewdriver) && GTToolHelper.isUsable(pocketDisplayScrewdriver),
                "CraftingToolIngredient.getItems() must emit usable manual and pocket GTToolItem samples with GT.ToolStats");
        var lvChassisMat = GTMaterialRegistry.get(ElectricToolAssembly.MINING_DRILL.definition().chassisMaterial());
        var lvScrew = GTItems.getStack(MaterialPrefix.screw, lvChassisMat, 1);
        var lvCurved = GTItems.getStack(MaterialPrefix.plateCurved, lvChassisMat, 1);
        var lvMotorItem = new ItemStack(ElectricToolAssembly.MINING_DRILL.motorOrPistonItem());
        for (var toolSample : new ItemStack[] {manualDisplayScrewdriver, pocketDisplayScrewdriver}) {
            var sampleChassisGrid = grid(
                    3,
                    3,
                    toolSample,
                    ItemStack.EMPTY,
                    lvScrew,
                    lvCurved,
                    lvMotorItem,
                    lvCurved,
                    lvCurved,
                    ItemStack.EMPTY,
                    lvCurved);
            var sampleMatch = RecipeLookupCompat.craftingQuery(sampleChassisGrid).find(manager, level);
            helper.assertTrue(
                    sampleMatch != null
                            && ElectricToolAssembly.MINING_DRILL.chassisRecipeId().equals(sampleMatch.id()),
                    "CraftingToolIngredient display sample must pass real power_unit_lv crafting match: "
                            + toolSample);
        }

        // Matching original GT6 Loader_Tools, charged electric wrenches satisfy both wrench and
        // monkey-wrench crafting slots regardless of mode while still rejecting 0-EU tools.
        var expandedMonkey = CraftingTools.expand(
                net.minecraft.world.item.crafting.Ingredient.of(GTToolHelper.displayTool(GTToolType.MONKEY_WRENCH)));
        var expandedWrench = CraftingTools.expand(
                net.minecraft.world.item.crafting.Ingredient.of(GTToolHelper.displayTool(GTToolType.WRENCH)));
        boolean hasElectricMonkey = false;
        for (var candidate : expandedMonkey.getItems()) {
            if (candidate.getItem() instanceof ElectricToolItem electric && electric.monkeyWrenchMode(candidate)) {
                hasElectricMonkey = true;
                break;
            }
        }
        helper.assertTrue(hasElectricMonkey, "expanded MONKEY_WRENCH tool slot includes electric wrench sample");
        var normalWrench = GTElectricItems.ELECTRIC_WRENCH.get()
                .assembledCharged(Materials.Steel, ElectricToolAssembly.WRENCH.defaultBattery());
        var monkeyWrench = normalWrench.copy();
        StackData.putBoolean(monkeyWrench, "gt.monkey_wrench", true);
        var zeroEuMonkeyWrench = GTElectricItems.ELECTRIC_WRENCH
                .get()
                .assembled(Materials.Steel, ElectricToolAssembly.WRENCH.defaultBattery(), 0L);
        StackData.putBoolean(zeroEuMonkeyWrench, "gt.monkey_wrench", true);
        helper.assertTrue(
                expandedMonkey.test(normalWrench) && expandedMonkey.test(monkeyWrench),
                "expanded MONKEY_WRENCH ingredient accepts charged electric wrench in either mode");
        helper.assertTrue(
                expandedWrench.test(normalWrench) && expandedWrench.test(monkeyWrench),
                "expanded WRENCH ingredient accepts charged electric wrench in either mode");
        helper.assertFalse(
                expandedMonkey.test(zeroEuMonkeyWrench) || expandedWrench.test(zeroEuMonkeyWrench),
                "expanded wrench ingredients reject 0-EU electric wrench");

        // Viewer focus split (shared by EMI and JEI through ElectricToolRecipeFamily):
        // 1. Concrete tool output or head input returns exact single-material shaped/shapeless rows.
        var electricFamily = new ElectricToolRecipeFamily();
        var bronzeBuzzsaw = ElectricToolAssembly.BUZZSAW
                .item()
                .assembled(Materials.Bronze, ElectricToolAssembly.BUZZSAW.defaultBattery(), 0L);
        var concreteOut = electricFamily.lookup(FocusQuery.outputItem(bronzeBuzzsaw), manager);
        helper.assertTrue(
                concreteOut.replaceStaticSummaries()
                        && concreteOut.specs().size() == 2
                        && concreteOut.specs().stream().allMatch(ElectricToolModularTests::isExactElectricRow),
                "output lookup for Bronze buzzsaw returns 2 concrete single-material rows");
        var lvLiCoBattery = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 1);
        var bronzeBuzzsawLiCo = ElectricToolAssembly.BUZZSAW
                .item()
                .assembled(Materials.Bronze, lvLiCoBattery, 0L);
        var liCoOut = electricFamily.lookup(FocusQuery.outputItem(bronzeBuzzsawLiCo), manager);
        helper.assertTrue(
                liCoOut.specs().size() == 2 && liCoOut.specs().stream().allMatch(ElectricToolModularTests::isExactElectricRow),
                "output lookup for Bronze buzzsaw with LV LiCo battery returns 2 concrete rows");
        var defaultLvBatteryStack = new ItemStack(ElectricToolAssembly.BUZZSAW.defaultBattery());
        var liCoBatteryStack = new ItemStack(lvLiCoBattery);
        for (var spec : liCoOut.specs()) {
            var recipe = SyntheticRecipeFactory.create(spec);
            helper.assertTrue(recipe != null, "concrete row must build a transient backing recipe: " + spec.id());
            var out = RecipeLookupCompat.resultItem(recipe, level.registryAccess());
            helper.assertTrue(
                    ItemStack.matches(out, spec.output()),
                    "transient backing recipe must craft the displayed output: " + spec.id());
            helper.assertTrue(
                    out.getItem() instanceof ElectricToolItem outElectric
                            && outElectric.batteryItem(out) == lvLiCoBattery
                            && outElectric.getEnergyCapacity(out, GregTechTags.Energy.EU)
                                    == lvLiCoBattery.spec().capacity(),
                    "concrete output row must preserve focused LV LiCo battery and capacity");
            boolean hasFocusedBatterySlot = recipe.getIngredients().stream()
                    .anyMatch(ing -> ing.test(liCoBatteryStack) && !ing.test(defaultLvBatteryStack));
            helper.assertTrue(
                    hasFocusedBatterySlot,
                    "concrete output row must narrow battery ingredient to focused LV LiCo battery");
        }
        var bronzeBuzzsawHead = GTItems.getStack(MaterialPrefix.toolHeadBuzzSaw, Materials.Bronze, 1);
        var concreteHead = electricFamily.lookup(FocusQuery.inputItem(bronzeBuzzsawHead), manager);
        helper.assertTrue(
                concreteHead.replaceStaticSummaries()
                        && concreteHead.specs().size() == 2
                        && concreteHead.specs().stream().allMatch(ElectricToolModularTests::isExactElectricRow),
                "head-input lookup for Bronze buzzsaw blade returns 2 concrete single-material rows");

        // 2. Material-agnostic inputs (chassis, battery, fixed motor/screwdriver) return aggregated
        //    cycling summary rows instead of expanding every material per tool.
        int expectedLvPowerTargets = ElectricToolAssembly.headTargetsFor(GTElectricItems.powerUnit(1)).size();
        var powerUnit = electricFamily.lookup(
                FocusQuery.inputItem(ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis()), manager);
        helper.assertTrue(
                expectedLvPowerTargets > 0
                        && powerUnit.specs().size() == expectedLvPowerTargets
                        && powerUnit.specs().stream()
                                .allMatch(spec -> isElectricSummary(spec) && spec.shape() instanceof GridShape.Shapeless),
                "empty power-unit lookup returns one aggregated cycling modular row per target, expected "
                        + expectedLvPowerTargets + ", found " + powerUnit.specs().size());

        // Legacy or command-given bare power-unit tool chassis (e.g. headless electric_chainsaw)
        // is accepted by ElectricToolModularRecipe, so U lookup resolves the same modular rows.
        var bareChainsawUses = electricFamily.lookup(
                FocusQuery.inputItem(GTElectricItems.ELECTRIC_CHAINSAW.get().emptyChassis()), manager);
        helper.assertTrue(
                bareChainsawUses.specs().size() == expectedLvPowerTargets
                        && bareChainsawUses.specs().stream()
                                .allMatch(spec -> isElectricSummary(spec) && spec.shape() instanceof GridShape.Shapeless),
                "headless non-canonical electric chainsaw lookup returns one modular row per target, expected "
                        + expectedLvPowerTargets + ", found " + bareChainsawUses.specs().size());

        // EMI synthesized vanilla repair/anvil/grindstone filter blocks GT manual tools, electric
        // tools, and power units while leaving vanilla tools and non-emi recipes untouched.
        var emiAnvilId = ResourceLocation.fromNamespaceAndPath("emi", "/anvil/repairing/material/test");
        var emiGrindId = ResourceLocation.fromNamespaceAndPath("emi", "/grindstone/repairing/test");
        var emiCraftRepairId = ResourceLocation.fromNamespaceAndPath("emi", "/crafting/repairing/test");
        var gtId = Mc.gregtechId("electric_tools/chassis/power_unit_lv");
        var lvPowerUnitStack = ElectricToolAssembly.MINING_DRILL.canonicalEmptyChassis();
        var steelHammerStack = GTToolHelper.displayTool(GTToolType.HARD_HAMMER);
        var vanillaPick = new ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        helper.assertTrue(
                gregtech.compat.emi.EmiDynamicSupport.isBlockedVanillaToolRecipe(
                                emiAnvilId, false, true, false, java.util.List.of(lvPowerUnitStack))
                        && gregtech.compat.emi.EmiDynamicSupport.isBlockedVanillaToolRecipe(
                                emiGrindId, false, false, true, java.util.List.of(lvPowerUnitStack))
                        && gregtech.compat.emi.EmiDynamicSupport.isBlockedVanillaToolRecipe(
                                emiCraftRepairId, true, false, false, java.util.List.of(steelHammerStack))
                        && gregtech.compat.emi.EmiDynamicSupport.isBlockedVanillaToolRecipe(
                                emiAnvilId, false, true, false, java.util.List.of(steelHammerStack))
                        && !gregtech.compat.emi.EmiDynamicSupport.isBlockedVanillaToolRecipe(
                                emiAnvilId, false, true, false, java.util.List.of(vanillaPick))
                        && !gregtech.compat.emi.EmiDynamicSupport.isBlockedVanillaToolRecipe(
                                gtId, false, true, false, java.util.List.of(lvPowerUnitStack)),
                "EMI vanilla repair/anvil/grindstone filter must block GT tools & power units only");

        var liCo = GTChemicalBatteries.item(ChemicalBatterySpec.Chemistry.LITHIUM_COBALT, 1);
        long expectedLvSummaries = Arrays.stream(ElectricToolAssembly.values())
                .filter(a -> a.definition().tier() == 1)
                .count() * 2;
        var liCoSummaries = electricFamily.lookup(FocusQuery.inputItem(new ItemStack(liCo)), manager);
        helper.assertTrue(
                expectedLvSummaries > 0
                        && liCoSummaries.replaceStaticSummaries()
                        && liCoSummaries.specs().size() == expectedLvSummaries
                        && liCoSummaries.specs().stream()
                                .allMatch(spec -> isElectricSummary(spec)
                                        && ((CycleSpec.CorrelatedFrames) spec.cycle()).frames().stream()
                                                .allMatch(frame -> frame.inputAt(1).getItem() == liCo
                                                        && frame.output().getItem() instanceof ElectricToolItem framed
                                                        && framed.batteryItem(frame.output()) == liCo)),
                "LV LiCo battery lookup returns modular and direct cycling rows for every LV tool, expected "
                        + expectedLvSummaries + ", found " + liCoSummaries.specs().size());

        var lvMotor = new ItemStack(ElectricToolAssembly.MINING_DRILL.motorOrPistonItem());
        var motorSummaries = electricFamily.lookup(FocusQuery.inputItem(lvMotor), manager);
        helper.assertTrue(
                !motorSummaries.specs().isEmpty()
                        && motorSummaries.specs().size() <= ElectricToolAssembly.values().length
                        && motorSummaries.specs().stream()
                                .allMatch(spec -> isElectricSummary(spec) && spec.shape() instanceof GridShape.Shaped),
                "fixed-slot lookup for LV compact electric motor returns aggregated cycling direct rows, found "
                        + motorSummaries.specs().size());

        // Hopper / QueueHopper two-hand interaction guard: an empty electric screwdriver in MAIN_HAND
        // with an empty OFF_HAND must NOT open the hopper GUI on either hand pass.
        var tester = mockPlayer(helper, false);
        tester.setItemInHand(InteractionHand.MAIN_HAND, electricScrewdriver.emptyChassis());
        tester.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        for (String hopperId : new String[] {"hopper_lead", "queue_hopper_lead"}) {
            var hopperBlock = Mc.block(Mc.gregtechId(hopperId));
            helper.assertTrue(hopperBlock != Blocks.AIR, "hopper block exists: " + hopperId);
            var relPos = new BlockPos(1, 2, 1);
            helper.setBlock(relPos, hopperBlock);
            var absPos = helper.absolutePos(relPos);
            var state = level.getBlockState(absPos);
            var hit = new BlockHitResult(Vec3.atCenterOf(absPos), Direction.UP, absPos, false);
            var mainResult = Mc.useBlock(state, tester.getMainHandItem(), level, absPos, tester, InteractionHand.MAIN_HAND, hit);
            var offResult = Mc.useBlock(state, tester.getOffhandItem(), level, absPos, tester, InteractionHand.OFF_HAND, hit);
            helper.assertTrue(
                    mainResult == InteractionResult.PASS && offResult == InteractionResult.PASS,
                    hopperId + " must ignore empty electric screwdriver on both MAIN_HAND and OFF_HAND passes");
        }
        helper.succeed();
    }

    private static boolean sameStackData(ItemStack a, ItemStack b) {
        return StackCompat.sameItem(a, b);
    }

    private static GTMaterial findEnchantedMiningMaterial(ElectricToolAssembly assembly) {
        var flags = OriginalToolFlags.of(assembly.definition().original());
        for (var material : assembly.validMaterials()) {
            if (!MaterialToolEnchantments.of(flags.mining(), flags.weapon(), flags.ranged(), material)
                    .isEmpty()) {
                return material;
            }
        }
        return null;
    }

    /** Exact electric row: transferable and pattern-encodable, never cycling, never in the BoM tree. */
    private static boolean isExactElectricRow(CraftingDisplaySpec spec) {
        return ElectricToolRecipeFamily.FAMILY_ID.equals(spec.familyId())
                && spec.transferPolicy() == TransferPolicy.FULL_CRAFTING_AND_PATTERN
                && spec.cycle() == null
                && !spec.allowBomTree()
                && SyntheticRecipeFactory.create(spec) != null;
    }

    /** Aggregated electric summary: display-only lockstep cycle with no backing recipe. */
    private static boolean isElectricSummary(CraftingDisplaySpec spec) {
        return ElectricToolRecipeFamily.FAMILY_ID.equals(spec.familyId())
                && spec.transferPolicy() == TransferPolicy.DISPLAY_ONLY
                && spec.cycle() instanceof CycleSpec.CorrelatedFrames frames
                && frames.frameCount() > 0
                && SyntheticRecipeFactory.create(spec) == null;
    }

    private static Player mockPlayer(GameTestHelper helper, boolean creative) {
        return TestGameCompat.mockPlayer(helper, creative ? GameType.CREATIVE : GameType.SURVIVAL);
    }

    private static TransientCraftingContainer grid(int width, int height, ItemStack... stacks) {
        var menu = new AbstractContainerMenu(null, -1) {
            @Override
            public boolean stillValid(Player player) {
                return false;
            }

            @Override
            public ItemStack quickMoveStack(Player player, int index) {
                return ItemStack.EMPTY;
            }
        };
        var container = new TransientCraftingContainer(menu, width, height);
        for (int i = 0; i < stacks.length && i < width * height; i++) {
            container.setItem(i, stacks[i].copy());
        }
        return container;
    }
}
