package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.api.addon.platform.AddonRecipes;
import gregtech.api.material.GTMaterial;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormBindings;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.data.MaterialPrefixes;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.MaterialProcessingFlag;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.testjunit.VanillaTestBootstrap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link SharedSpecialProcessRows}, {@link SharedOreWashingRows}, and
 * {@link SharedPurifiedCentrifugeRows} rule matrices without requiring full mod registries.
 */
class SpecialProcessRecipeTest {
    private static final ResourceLocation ANY_WATER_TAG = ResourceLocation.fromNamespaceAndPath("gt6ce", "any_water");
    private static final ResourceLocation PERSULFATE_DUST_TAG =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "reagents/persulfate_dust");
    private static final ResourceLocation PERSULFATE_TINY_TAG =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "reagents/persulfate_dust_tiny");

    @BeforeAll
    static void bootstrap() {
        VanillaTestBootstrap.ensureBootstrapped();
        MaterialPrefixes.bootstrap();
    }

    @Test
    void publishedFluidsAndAnyFormReagentsNeedNoUnitFacts() {
        var custom = new MaterialKey("AddonProcessFluid");
        var target = new MaterialKey("Gold");
        var reagentItemMat = new MaterialKey("SodiumPersulfate");
        var waterMat = new MaterialKey("Water");
        var lavaMat = new MaterialKey("Lava");
        var liquid = new FormKey("liquid");
        var input = new FormKey("crushedPurified");
        var outForm = new FormKey("crushedCentrifuged");
        var itemForm = new FormKey("dust");

        Map<MaterialKey, Set<MaterialFormBinding>> base = Map.of(
                target,
                Set.of(
                        new MaterialFormBinding(target, input, MaterialFormKind.ITEM, "minecraft:raw_gold", 0),
                        new MaterialFormBinding(target, outForm, MaterialFormKind.ITEM, "minecraft:gold_ingot", 0)),
                custom,
                Set.of(new MaterialFormBinding(custom, liquid, MaterialFormKind.FLUID, "minecraft:lava", 0)),
                reagentItemMat,
                Set.of(new MaterialFormBinding(reagentItemMat, itemForm, MaterialFormKind.ITEM, "minecraft:sugar", 0)),
                waterMat,
                Set.of(new MaterialFormBinding(waterMat, liquid, MaterialFormKind.FLUID, "minecraft:water", 0)),
                lavaMat,
                Set.of(new MaterialFormBinding(lavaMat, liquid, MaterialFormKind.FLUID, "minecraft:lava", 0)));
        MaterialFormBindings forms = material -> base.getOrDefault(material, Set.of());

        var itemOutput = new SpecialProcessValue.ItemOutput(
                target, List.of(new SpecialProcessValue.FormCount(outForm, 1)), 5000);
        var fluidOutput = new SpecialProcessValue.FluidOutput(custom, 123, List.of(new FormKey("gas"), liquid));
        var plan =
                new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(fluidOutput), 37, 256, 0);

        var result = SharedSpecialProcessRows.build(
                target,
                input,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of()),
                new SharedSpecialProcessRows.Resolver(forms));
        assertNotNull(result.recipe(), "anyForm fluid reagent resolves: " + result.reason());
        var recipe = result.recipe();
        assertSame(Fluids.LAVA, recipe.fluidInputs[0].fluid());
        assertEquals(37, recipe.fluidInputs[0].amount());
        assertSame(Fluids.LAVA, recipe.fluidOutputs[0].fluid());
        assertEquals(123, recipe.fluidOutputs[0].amount());
        assertEquals(5000, recipe.outputChances[0]);

        var missingOutput = new SpecialProcessValue.FluidOutput(custom, 123, List.of(new FormKey("gas")));
        var invalid = new SpecialProcessValue.Target(
                Map.of(input, 1), List.of(itemOutput), List.of(missingOutput), 37, 256, 0);
        result = SharedSpecialProcessRows.build(
                target,
                input,
                1,
                invalid,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of(liquid)),
                new SharedSpecialProcessRows.Resolver(forms));
        assertNull(result.recipe());
        assertEquals("fluid-output", result.reason(), "missing output rejects without substituting phase");

        var itemPlan = new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(), 2, 256, 0);
        result = SharedSpecialProcessRows.build(
                target,
                input,
                1,
                itemPlan,
                new SharedSpecialProcessRows.ReagentSelector(reagentItemMat, Set.of()),
                new SharedSpecialProcessRows.Resolver(forms));
        assertNotNull(result.recipe());
        assertTrue(result.recipe().itemInputs[1].is(Items.SUGAR));
        assertEquals(2, result.recipe().itemInputs[1].getCount(), "anyForm resolves a registered item reagent");

        MaterialFormBindings mixed = material -> material.equals(custom)
                ? Set.of(
                        new MaterialFormBinding(custom, liquid, MaterialFormKind.FLUID, "minecraft:lava", 0),
                        new MaterialFormBinding(custom, itemForm, MaterialFormKind.ITEM, "minecraft:diamond", 0))
                : forms.find(material);
        result = SharedSpecialProcessRows.build(
                target,
                input,
                1,
                itemPlan,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of()),
                new SharedSpecialProcessRows.Resolver(mixed));
        assertNull(result.recipe());
        assertEquals("reagent", result.reason(), "mixed item/fluid anyForm rejects ambiguous units");

        result = SharedSpecialProcessRows.build(
                target,
                input,
                1,
                itemPlan,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of(itemForm)),
                new SharedSpecialProcessRows.Resolver(mixed));
        assertNotNull(result.recipe());
        assertTrue(
                result.recipe().itemInputs[1].is(Items.DIAMOND),
                "a declared item binding resolves without an internal material or prefix entry");

        var oversized = new SpecialProcessValue.Target(Map.of(input, 1), List.of(itemOutput), List.of(), 65, 256, 0);
        result = SharedSpecialProcessRows.build(
                target,
                input,
                1,
                oversized,
                new SharedSpecialProcessRows.ReagentSelector(custom, Set.of(itemForm)),
                new SharedSpecialProcessRows.Resolver(mixed));
        assertNull(result.recipe());
        assertEquals("reagent", result.reason(), "a reagent cannot exceed the item's maximum stack size");

        for (var nativeFluid : List.of(waterMat, lavaMat)) {
            result = SharedSpecialProcessRows.build(
                    target,
                    input,
                    1,
                    itemPlan,
                    new SharedSpecialProcessRows.ReagentSelector(nativeFluid, Set.of(liquid)),
                    new SharedSpecialProcessRows.Resolver(forms));
            assertNotNull(result.recipe(), nativeFluid.name() + " resolves exact mB");
            assertEquals(1, result.recipe().fluidInputs.length);
            assertEquals(2, result.recipe().fluidInputs[0].amount());
        }
    }

    @Test
    void publishedBlockFormsUseTheirBlockItems() {
        var gold = new MaterialKey("Gold");
        var copper = new MaterialKey("Copper");
        var iron = new MaterialKey("Iron");
        var ore = new FormKey(BlockMaterialPrefix.ore.getName());
        var copperOre = new MaterialFormBinding(copper, ore, MaterialFormKind.BLOCK, "minecraft:copper_ore", 0);

        Map<MaterialKey, Set<MaterialFormBinding>> base = Map.of(
                gold, Set.of(new MaterialFormBinding(gold, ore, MaterialFormKind.BLOCK, "minecraft:gold_ore", 0)),
                iron, Set.of(new MaterialFormBinding(iron, ore, MaterialFormKind.BLOCK, "minecraft:iron_ore", 0)));
        MaterialFormBindings onlyBlockReagent =
                material -> material.equals(copper) ? Set.of(copperOre) : base.getOrDefault(material, Set.of());

        var output =
                new SpecialProcessValue.ItemOutput(iron, List.of(new SpecialProcessValue.FormCount(ore, 3)), 10000);
        var plan = new SpecialProcessValue.Target(Map.of(ore, 1), List.of(output), List.of(), 2, 20, 0);

        var result = SharedSpecialProcessRows.build(
                gold,
                ore,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()),
                new SharedSpecialProcessRows.Resolver(onlyBlockReagent));
        assertNotNull(result.recipe(), "native block forms resolve as items: " + result.reason());
        var row = result.recipe();
        assertTrue(row.itemInputs[0].is(Items.GOLD_ORE), "target uses the registered gold ore block item");
        assertTrue(row.itemInputs[1].is(Items.COPPER_ORE) && row.itemInputs[1].getCount() == 2);
        assertTrue(row.itemOutputs[0].is(Items.IRON_ORE) && row.itemOutputs[0].getCount() == 3);

        MaterialFormBindings blockAndItem = material -> material.equals(copper)
                ? Set.of(
                        copperOre,
                        new MaterialFormBinding(
                                copper, new FormKey("plate"), MaterialFormKind.ITEM, "minecraft:diamond", 0))
                : base.getOrDefault(material, Set.of());
        result = SharedSpecialProcessRows.build(
                gold,
                ore,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()),
                new SharedSpecialProcessRows.Resolver(blockAndItem));
        assertNotNull(result.recipe());
        assertTrue(
                result.recipe().itemInputs[1].is(Items.DIAMOND),
                "the existing item reagent takes priority over a new block alternative");

        MaterialFormBindings mixed = material -> material.equals(copper)
                ? Set.of(
                        copperOre,
                        new MaterialFormBinding(
                                copper, new FormKey("liquid"), MaterialFormKind.FLUID, "minecraft:water", 0))
                : base.getOrDefault(material, Set.of());
        result = SharedSpecialProcessRows.build(
                gold,
                ore,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(copper, Set.of()),
                new SharedSpecialProcessRows.Resolver(mixed));
        assertNull(result.recipe());
        assertEquals("reagent", result.reason(), "unrestricted block and fluid reagent has ambiguous units");
    }

    @Test
    void orderedOutputAlternativesAndMultiOutputPlansPreserveChancesAndRejectMissingSlots() {
        var gold = new MaterialKey("Gold");
        var iron = new MaterialKey("Iron");
        var reagent = new MaterialKey("AquaRegia");
        var input = new FormKey("crushedPurified");
        var casing = new FormKey("itemCasing");
        var dust = new FormKey("dust");
        var liquid = new FormKey("liquid");

        Map<MaterialKey, Set<MaterialFormBinding>> withCasing = Map.of(
                gold,
                Set.of(new MaterialFormBinding(gold, input, MaterialFormKind.ITEM, "minecraft:raw_gold", 0)),
                iron,
                Set.of(
                        new MaterialFormBinding(iron, casing, MaterialFormKind.ITEM, "minecraft:iron_nugget", 0),
                        new MaterialFormBinding(iron, dust, MaterialFormKind.ITEM, "minecraft:iron_ingot", 0)),
                reagent,
                Set.of(new MaterialFormBinding(reagent, liquid, MaterialFormKind.FLUID, "minecraft:water", 0)));

        var orderedOut = new SpecialProcessValue.ItemOutput(
                iron,
                List.of(new SpecialProcessValue.FormCount(casing, 1), new SpecialProcessValue.FormCount(dust, 2)),
                7500);
        var fluidOut = new SpecialProcessValue.FluidOutput(reagent, 250, List.of(liquid));
        var plan =
                new SpecialProcessValue.Target(Map.of(input, 1), List.of(orderedOut), List.of(fluidOut), 500, 120, 16);

        var built = SharedSpecialProcessRows.build(
                gold,
                input,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(reagent, Set.of(liquid)),
                new SharedSpecialProcessRows.Resolver(m -> withCasing.getOrDefault(m, Set.of())));
        assertNotNull(built.recipe());
        assertTrue(built.recipe().itemOutputs[0].is(Items.IRON_NUGGET), "first available output alternative wins");
        assertEquals(1, built.recipe().itemOutputs[0].getCount());
        assertEquals(7500, built.recipe().outputChances[0]);
        assertEquals(500, built.recipe().fluidInputs[0].amount());
        assertEquals(250, built.recipe().fluidOutputs[0].amount());
        assertEquals(120, built.recipe().durationTicks);
        assertEquals(16, built.recipe().energyPerTick);

        MaterialFormBindings withoutCasing = m -> m.equals(iron)
                ? Set.of(new MaterialFormBinding(iron, dust, MaterialFormKind.ITEM, "minecraft:iron_ingot", 0))
                : withCasing.getOrDefault(m, Set.of());
        var fallback = SharedSpecialProcessRows.build(
                gold,
                input,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(reagent, Set.of(liquid)),
                new SharedSpecialProcessRows.Resolver(withoutCasing));
        assertNotNull(fallback.recipe());
        assertTrue(fallback.recipe().itemOutputs[0].is(Items.IRON_INGOT));
        assertEquals(2, fallback.recipe().itemOutputs[0].getCount());

        var missingInput = SharedSpecialProcessRows.build(
                gold,
                new FormKey("missingForm"),
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(reagent, Set.of(liquid)),
                new SharedSpecialProcessRows.Resolver(m -> withCasing.getOrDefault(m, Set.of())));
        assertNull(missingInput.recipe());
        assertEquals("input-form", missingInput.reason());

        var missingItemOut = SharedSpecialProcessRows.build(
                gold,
                input,
                1,
                plan,
                new SharedSpecialProcessRows.ReagentSelector(reagent, Set.of(liquid)),
                new SharedSpecialProcessRows.Resolver(
                        m -> m.equals(iron) ? Set.of() : withCasing.getOrDefault(m, Set.of())));
        assertNull(missingItemOut.recipe());
        assertEquals("item-output", missingItemOut.reason());

        assertThrows(
                IllegalArgumentException.class,
                () -> new SpecialProcessValue.Target(Map.of(input, 1), List.of(), List.of(), 500, 120, 16));
    }

    @Test
    void persulfateBathDefinitionsKeepSourceRatiosAndByproducts() {
        var copper = new GTMaterial(1, "Copper", "Copper", 0xFF8844);
        var shapes = SourceOreWashingRules.bathShapes();
        assertFalse(shapes.isEmpty());
        assertTrue(shapes.stream().anyMatch(s -> s.outputSize() == SourceOreWashingRules.Size.WHOLE));
        assertTrue(shapes.stream().anyMatch(s -> s.outputSize() == SourceOreWashingRules.Size.TINY));

        var lookup = washingLookup(
                Map.of(copper, List.of()),
                Set.of(copper),
                Set.of(),
                Map.of(
                        copper,
                        Map.of(
                                MaterialPrefix.dust, Items.COPPER_INGOT,
                                MaterialPrefix.crushed, Items.RAW_COPPER,
                                MaterialPrefix.crushedTiny, Items.BRICK,
                                MaterialPrefix.crushedPurified, Items.CLAY_BALL,
                                MaterialPrefix.crushedPurifiedTiny, Items.FLINT)),
                (flag, shape) -> {
                    if (flag != MaterialProcessingFlag.WASH_PERSULFATE) return null;
                    boolean wholeDust = shape.reagent() == MaterialPrefix.dust;
                    var sodium = new ItemStack(wholeDust ? Items.SUGAR : Items.GLOWSTONE_DUST, shape.reagentCount());
                    var potassium = new ItemStack(wholeDust ? Items.GUNPOWDER : Items.REDSTONE, shape.reagentCount());
                    var tag = wholeDust ? PERSULFATE_DUST_TAG : PERSULFATE_TINY_TAG;
                    return new SharedOreWashingRows.Reagent(sodium, tag, List.of(sodium, potassium));
                });

        var rows = SharedOreWashingRows.definitions(List.of(copper), lookup);
        for (var shape : shapes) {
            var input = lookup.directForm().stack(shape.input(), copper, shape.inputCount());
            var expectedReagent = shape.reagent() == MaterialPrefix.dust
                    ? new ItemStack(Items.SUGAR, shape.reagentCount())
                    : new ItemStack(Items.GLOWSTONE_DUST, shape.reagentCount());
            var matches = rows.stream()
                    .filter(row -> row.map() == MachineRecipeMaps.Bath
                            && row.inputs().length == 2
                            && ItemStack.matches(row.inputs()[0], input)
                            && ItemStack.matches(row.inputs()[1], expectedReagent))
                    .toList();
            assertEquals(1, matches.size(), "each persulfate shape is one row for both salts and every water");
            var row = matches.get(0);
            var expectedTag = shape.reagent() == MaterialPrefix.dust ? PERSULFATE_DUST_TAG : PERSULFATE_TINY_TAG;
            assertEquals(expectedTag, row.itemTags().get(1), "persulfate salts share one reagent tag");
            assertEquals(ANY_WATER_TAG, row.fluidTags().get(0), "any water serves the persulfate bath");
            var size = shape.outputSize();
            assertEquals(size.waterMb(), row.fluidInputs()[0].amount(), "water volume matches output size");
            assertEquals(size.ticks(), row.duration(), "duration matches washing rules");
            assertEquals(SourceOreWashingRules.BATH_POWER, row.power(), "power matches washing rules");
            assertEquals(0, row.fluidOutputs().length, "persulfate produces no steam");
            var expectedByproducts = size == SourceOreWashingRules.Size.WHOLE
                    ? SourceOreWashingRules.WHOLE_BATH_BYPRODUCT_COUNTS
                    : SourceOreWashingRules.TINY_BATH_BYPRODUCT_COUNTS;
            assertEquals(expectedByproducts.size() + 1, row.outputs().length, "byproduct slot count");
            for (int i = 1; i < row.outputs().length; i++) {
                assertEquals(
                        expectedByproducts.get(i - 1), row.outputs()[i].getCount(), "byproduct count at slot " + i);
            }
        }
    }

    @Test
    void persulfateReagentOverlapSplitsTaggedRowsAndDetectsNonRepresentativeMembers() {
        var sodium = new ItemStack(Items.SUGAR, 1);
        var potassium = new ItemStack(Items.GUNPOWDER, 1);
        assertTrue(
                SharedOreWashingRows.overlapsAnyMember(List.of(sodium, potassium), new ItemStack[] {potassium.copy()}),
                "reagent overlap check covers non-representative group members");
        assertFalse(
                SharedOreWashingRows.overlapsAnyMember(
                        List.of(sodium, potassium), new ItemStack[] {new ItemStack(Items.FLINT)}),
                "unrelated outputs do not trigger overlap");

        var oreMat = new GTMaterial(2, "SaltOre", "SaltOre", 0xFFFFFF);
        var lookup = washingLookup(
                Map.of(oreMat, List.of()),
                Set.of(oreMat),
                Set.of(),
                Map.of(
                        oreMat,
                        Map.of(
                                MaterialPrefix.dust, Items.SUGAR,
                                MaterialPrefix.crushed, Items.RAW_IRON,
                                MaterialPrefix.crushedTiny, Items.IRON_NUGGET,
                                MaterialPrefix.crushedPurified, Items.GUNPOWDER,
                                MaterialPrefix.crushedPurifiedTiny, Items.FLINT)),
                (flag, shape) -> {
                    if (flag != MaterialProcessingFlag.WASH_PERSULFATE
                            || shape.outputSize() != SourceOreWashingRules.Size.WHOLE
                            || shape.input() != MaterialPrefix.crushed
                            || shape.reagent() != MaterialPrefix.dust) return null;
                    return new SharedOreWashingRows.Reagent(sodium, PERSULFATE_DUST_TAG, List.of(sodium, potassium));
                });
        var bathRows = SharedOreWashingRows.definitions(List.of(oreMat), lookup).stream()
                .filter(row -> row.map() == MachineRecipeMaps.Bath)
                .toList();
        assertEquals(2, bathRows.size(), "overlapping reagent group splits into one concrete row per member");
        assertTrue(bathRows.stream().allMatch(row -> !row.itemTags().containsKey(1)));
    }

    @Test
    void mercuryBathDefinitionsPreserveSourceRatiosAndByproducts() {
        var copper = new GTMaterial(10, "Copper", "Copper", 0xFF8844);
        var gold = new GTMaterial(11, "Gold", "Gold", 0xFFD700);
        var pyrargyrite = new GTMaterial(12, "Pyrargyrite", "Pyrargyrite", 0xAA2222);
        var silver = new GTMaterial(13, "Silver", "Silver", 0xDCDCDC);

        var lookup = washingLookup(
                Map.of(copper, List.of(gold), pyrargyrite, List.of(silver)),
                Set.of(),
                Set.of(gold, silver),
                Map.of(
                        copper,
                        Map.of(
                                MaterialPrefix.dust, Items.COPPER_INGOT,
                                MaterialPrefix.crushed, Items.RAW_COPPER,
                                MaterialPrefix.crushedTiny, Items.BRICK,
                                MaterialPrefix.crushedPurified, Items.CLAY_BALL,
                                MaterialPrefix.crushedPurifiedTiny, Items.STICK),
                        gold,
                        Map.of(MaterialPrefix.crushedPurifiedTiny, Items.GOLD_NUGGET),
                        pyrargyrite,
                        Map.of(
                                MaterialPrefix.dust, Items.REDSTONE,
                                MaterialPrefix.crushed, Items.RAW_IRON,
                                MaterialPrefix.crushedTiny, Items.NETHER_BRICK,
                                MaterialPrefix.crushedPurified, Items.COAL,
                                MaterialPrefix.crushedPurifiedTiny, Items.CHARCOAL),
                        silver,
                        Map.of(MaterialPrefix.crushedPurifiedTiny, Items.IRON_NUGGET)),
                (flag, shape) -> null);

        var copperRows = SharedOreWashingRows.definitions(List.of(copper), lookup).stream()
                .filter(row -> row.map() == MachineRecipeMaps.Bath)
                .toList();
        assertEquals(2, copperRows.size(), "Copper produces whole and tiny mercury bath rows");
        assertTrue(copperRows.stream().anyMatch(r -> r.fluidInputs()[0].amount() == 144 && r.duration() == 144));
        assertTrue(copperRows.stream().anyMatch(r -> r.fluidInputs()[0].amount() == 16 && r.duration() == 16));
        for (var row : copperRows) {
            int[] counts = row.outputs().length == 6 ? new int[] {2, 2, 2, 2, 1} : new int[] {1};
            for (int i = 1; i < row.outputs().length; i++) {
                assertTrue(row.outputs()[i].is(Items.GOLD_NUGGET));
                assertEquals(counts[i - 1], row.outputs()[i].getCount());
            }
        }

        var rubyRows = SharedOreWashingRows.definitions(List.of(pyrargyrite), lookup).stream()
                .filter(row -> row.map() == MachineRecipeMaps.Bath)
                .toList();
        assertEquals(2, rubyRows.size(), "Pyrargyrite produces whole and tiny mercury bath rows");
        for (var row : rubyRows) {
            for (int i = 1; i < row.outputs().length; i++) {
                assertTrue(row.outputs()[i].is(Items.IRON_NUGGET), "Pyrargyrite mercury byproduct must be Silver");
            }
        }
    }

    @Test
    void ambientFluidScalesMercuryWholeAndTinyAmountsAndSkipsSolids() {
        var mercury = new GTMaterial(20, "Mercury", "Mercury", 0xE0E0E0).setStats(234, 630, 13.5F);
        var iron = new GTMaterial(21, "Iron", "Iron", 0xD8D8D8).setStats(1811, 3134, 7.87F);

        var tiny = SharedPurifiedCentrifugeRows.ambientFluid(
                mercury,
                GTValues.U / 72,
                (field, mb) -> "Mercury".equals(field) ? FluidAmount.of(Fluids.LAVA, mb) : FluidAmount.EMPTY);
        assertFalse(tiny.isEmpty());
        assertSame(Fluids.LAVA, tiny.fluid());
        assertEquals(2, tiny.amount(), "mercury centrifuge ambient tiny amount");

        var whole = SharedPurifiedCentrifugeRows.ambientFluid(
                mercury,
                GTValues.U,
                (field, mb) -> "Mercury".equals(field) ? FluidAmount.of(Fluids.LAVA, mb) : FluidAmount.EMPTY);
        assertFalse(whole.isEmpty());
        assertSame(Fluids.LAVA, whole.fluid());
        assertEquals(144, whole.amount(), "mercury ambient whole amount");

        assertTrue(
                SharedPurifiedCentrifugeRows.ambientFluid(
                                iron, GTValues.U, (field, mb) -> FluidAmount.of(Fluids.LAVA, mb))
                        .isEmpty(),
                "solid materials at ambient temperature must not produce ambient fluid");
        assertTrue(
                SharedPurifiedCentrifugeRows.ambientFluid(
                                null, GTValues.U, (field, mb) -> FluidAmount.of(Fluids.LAVA, mb))
                        .isEmpty(),
                "null material must produce empty fluid");
    }

    private static SharedOreWashingRows.Lookup washingLookup(
            Map<GTMaterial, List<GTMaterial>> byproducts,
            Set<GTMaterial> persulfateFlagged,
            Set<GTMaterial> mercuryFlagged,
            Map<GTMaterial, Map<MaterialPrefix, net.minecraft.world.item.Item>> forms,
            java.util.function.BiFunction<
                            MaterialProcessingFlag, SourceOreWashingRules.BathShape, SharedOreWashingRows.Reagent>
                    reagentLookup) {
        var waters = new RecipeInputGroups.Fluids(
                AddonRecipes.InputChoices.tagged(TagKey.create(Registries.FLUID, ANY_WATER_TAG)),
                FluidAmount.of(Fluids.WATER, 1));
        return new SharedOreWashingRows.Lookup(
                byproducts::containsKey,
                (m, flag) -> (flag == MaterialProcessingFlag.WASH_PERSULFATE && persulfateFlagged.contains(m))
                        || (flag == MaterialProcessingFlag.WASH_MERCURY && mercuryFlagged.contains(m)),
                (m, prefix) -> false,
                m -> byproducts.getOrDefault(m, List.of()),
                (prefix, m, count) -> {
                    var item = forms.getOrDefault(m, Map.of()).get(prefix);
                    return item == null ? ItemStack.EMPTY : new ItemStack(item, count);
                },
                (field, amount) -> switch (field) {
                    case "Sluice" -> FluidAmount.of(Fluids.WATER, amount);
                    case "Mercury" -> FluidAmount.of(Fluids.LAVA, amount);
                    default -> FluidAmount.EMPTY;
                },
                () -> waters,
                reagentLookup);
    }
}
