package gregtech.content.recipe;

import gregtech.api.material.DataKey;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.MaterialProcessRule;
import gregtech.api.material.process.SpecialProcessMethod;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTItems;
import gregtech.api.addon.material.*;
import gregtech.api.material.MaterialProperty;
import gregtech.engine.addon.AddonMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.recipe.Recipe;
import java.util.Arrays;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class RecoveryRecipePublisherTests {
    private RecoveryRecipePublisherTests() {}

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void vanillaPrismarineRecoversOnlyItsOriginalIngredients(GameTestHelper helper) {
        var prismarine = GTMaterialRegistry.get("Prismarine");
        var map = MachineRecipeMaps.Shredder;
        var ingot = GTItems.getStack(MaterialPrefix.ingot, prismarine, 1);
        helper.assertTrue(!ingot.isEmpty() && ItemMaterialForms.matches("ingot", "Prismarine", ingot)
                        && Mc.gregtechId("ingot_prismarine").equals(Mc.itemId(ingot.getItem())),
                "only the GT ingot represents the ingot form");
        var shard = new ItemStack(Items.PRISMARINE_SHARD);
        var unit = List.of(MaterialComponent.of(prismarine, GTValues.U));
        var data = ItemMaterialRegistry.base(Items.PRISMARINE_SHARD).orElseThrow();
        helper.assertTrue(data.prefix() == null && data.components().equals(unit)
                        && !ItemMaterialRegistry.hasMaterialProcessingRule(shard)
                        && ItemMaterialForms.forms(shard).isEmpty() && ItemMaterialForms.plainForm(shard) == null,
                "shards are composition only, even with loader form tags");
        var crystals = new ItemStack(Items.PRISMARINE_CRYSTALS);
        helper.assertTrue(ItemMaterialRegistry.base(Items.PRISMARINE_CRYSTALS).orElseThrow().components().equals(unit)
                        && ItemMaterialForms.matches("gem", "Prismarine", crystals),
                "crystals must remain the one-unit gem");
        for (var input : List.of(shard, crystals)) {
            helper.assertTrue(map.findRecipe(List.of(input), List.of(), false, 1, map.itemOutputSlots) == null,
                    "native unit cannot be shredded into itself: " + input);
        }
        helper.assertTrue(ItemMaterialForms.matches("blockIngot4", "Prismarine", new ItemStack(Items.PRISMARINE)),
                "four shards, not nine, make the vanilla block");
        var key = new MaterialKey("Prismarine");
        var bindings = MaterialViews.catalog().formBindings().find(key);
        helper.assertTrue(bindings.contains(new MaterialFormBinding(
                        key, new FormKey("ingot"), MaterialFormKind.ITEM, "gt6ce:ingot_prismarine", GTValues.U))
                        && bindings.stream().noneMatch(binding -> binding.id().equals("minecraft:prismarine_shard")),
                "the catalog must publish the GT ingot but no shard binding");
        helper.assertTrue(bindings.contains(new MaterialFormBinding(
                        key, new FormKey("blockIngot4"), MaterialFormKind.BLOCK, "minecraft:prismarine", 4 * GTValues.U)),
                "the published vanilla block must retain its exact material amount");
        checkPrismarineRecovery(helper, Items.PRISMARINE, 1, 4, 0);
        checkPrismarineRecovery(helper, Items.PRISMARINE_SLAB, 1, 2, 0);
        checkPrismarineRecovery(helper, Items.PRISMARINE_STAIRS, 1, 3, 0);
        checkPrismarineRecovery(helper, Items.PRISMARINE_WALL, 1, 4, 0);
        checkPrismarineRecovery(helper, Items.PRISMARINE_BRICKS, 1, 9, 0);
        checkPrismarineRecovery(helper, Items.PRISMARINE_BRICK_SLAB, 2, 9, 0);
        checkPrismarineRecovery(helper, Items.PRISMARINE_BRICK_STAIRS, 4, 27, 0);
        checkPrismarineRecovery(helper, Items.DARK_PRISMARINE, 1, 8, 0);
        checkPrismarineRecovery(helper, Items.DARK_PRISMARINE_SLAB, 1, 4, 0);
        checkPrismarineRecovery(helper, Items.DARK_PRISMARINE_STAIRS, 1, 6, 0);
        checkPrismarineRecovery(helper, Items.SEA_LANTERN, 1, 4, 5);
        helper.succeed();
    }

    private static void checkPrismarineRecovery(GameTestHelper helper, Item item, int count, int shards, int crystals) {
        var data = ItemMaterialRegistry.base(item).orElseThrow();
        var expected = MaterialComponent.of(GTMaterialRegistry.get("Prismarine"), (shards + crystals) * GTValues.U / count);
        helper.assertTrue(data.components().equals(List.of(expected)), "composition of " + item + ": " + data.components());
        var map = MachineRecipeMaps.Shredder;
        var input = new ItemStack(item, count);
        var row = map.findRecipe(List.of(input), List.of(), false, 1, map.itemOutputSlots);
        helper.assertTrue(row != null && ItemStack.matches(row.itemInputs[0], input)
                        && row.itemOutputs.length == (crystals == 0 ? 1 : 2)
                        && ItemStack.matches(row.getOutput(0), new ItemStack(Items.PRISMARINE_SHARD, shards))
                        && (crystals == 0 || ItemStack.matches(row.getOutput(1), new ItemStack(Items.PRISMARINE_CRYSTALS, crystals))),
                "shredder must return the vanilla ingredients of " + input);
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void shredderUsesExplicitYieldsRegardlessOfRegistrationOrder(GameTestHelper helper) {
        var map = MachineRecipeMaps.Shredder;
        for (var item : List.of(Items.OAK_LOG, Items.BONE, Items.WHEAT)) {
            var input = new ItemStack(item);
            var actual = map.findRecipe(List.of(input), List.of(), false, map.itemInputSlots, map.itemOutputSlots);
            var visible = new java.util.ArrayList<Recipe>();
            map.visitDisplayRows((row, index) -> {
                if (row.itemInputs.length == 1 && row.itemInputs[0].is(item) && row.fluidInputs.length == 0)
                    visible.add(row);
            });
            int expected = item == Items.WHEAT ? 1 : item == Items.BONE ? 4 : 6;
            helper.assertTrue(actual != null && actual.itemOutputs[0].getCount() == expected
                            && visible.equals(List.of(actual)), "only the executable yield is shown for " + item);
            if (item == Items.WHEAT) {
                helper.assertTrue(actual.itemOutputs.length == 2
                                && actual.itemOutputs[0].is(Mc.item(Mc.gregtechId("dust_wheat")))
                                && actual.itemOutputs[1].is(Mc.item(Mc.gregtechId("grass_2")))
                                && actual.itemOutputs[1].getCount() == 1 && actual.getOutputChance(1) == 10000,
                        "a later dedicated wheat row owns the guaranteed grass byproduct");
            }
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void dedicatedRockAndPurifiedOreRecipesOwnTheirInputs(GameTestHelper helper) {
        for (String stone : List.of("andesite", "diorite", "granite")) {
            for (var prefix : List.of("", "polished_")) {
                var input = new ItemStack(Mc.item(Mc.parseId("minecraft:" + prefix + stone)));
                var row = soleOwner(helper, MachineRecipeMaps.Shredder, input);
                helper.assertTrue(row.itemOutputs.length == 1
                                && row.itemOutputs[0].is(Mc.item(Mc.gregtechId("block_dust_" + stone))),
                        "shredding preserves the type of " + input);
            }
        }
        for (var rock : List.of("stone", "basalt", "blackstone")) {
            var module = new ItemStack(Mc.item(Mc.gregtechId(rock + "_generator_module")));
            var row = soleOwner(helper, MachineRecipeMaps.Shredder, module);
            helper.assertTrue(row.isCatalystInput(0) && row.itemOutputs[0].is(Mc.item(Mc.gregtechId("dust_" + rock))),
                    "a generator produces dust without recycling the module: " + rock);
        }
        for (var rule : SourceOreSiftingRules.specialRows()) {
            var material = GTMaterialRegistry.get(rule.input());
            var input = SharedOreWashingRows.directForm(rule.size().input(), material, rule.inputCount());
            if (input.isEmpty()) continue;
            var row = soleOwner(helper, MachineRecipeMaps.Sifting, input);
            helper.assertTrue(row.getOutputChance(0) == rule.chances().get(0),
                    "dedicated sifting, not the generic graded gem roll: " + input);
        }
        helper.succeed();
    }

    private static Recipe soleOwner(GameTestHelper helper, gregtech.engine.recipe.RecipeMap map, ItemStack input) {
        var registered = map.recipesByInputItem.getOrDefault(input.getItem(), List.of()).stream()
                .filter(row -> row.enabled && !row.fakeRecipe && !RecoveryRecipePublisher.generic(row)
                        && row.fluidInputs.length == 0
                        && row.itemInputs.length == 1 && ItemStack.matches(input, row.itemInputs[0]))
                .toList();
        var selected = map.findStaticRecipe(List.of(input), List.of(), row -> true);
        helper.assertTrue(selected != null && registered.equals(List.of(selected)),
                "expected one dedicated registered owner, not only one visible page: " + input);
        return selected;
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void visibleSingleInputsAgreeWithMachineYields(GameTestHelper helper) {
        for (var map : List.of(MachineRecipeMaps.Shredder, MachineRecipeMaps.Centrifuge, MachineRecipeMaps.Sifting)) {
            map.visitDisplayRows((row, index) -> {
                if (row.fakeRecipe || row.hasGroupedInputs() || row.itemInputs.length + row.fluidInputs.length != 1)
                    return;
                var selected = map.findRecipe(Arrays.asList(row.itemInputs), Arrays.asList(row.fluidInputs),
                        false, map.itemInputSlots, map.itemOutputSlots);
                if (selected == null || selected == row || selected.hasGroupedInputs()
                        || !Arrays.equals(row.fluidInputs, selected.fluidInputs)
                        || row.itemInputs.length != selected.itemInputs.length
                        || row.itemInputs.length == 1 && !ItemStack.matches(row.itemInputs[0], selected.itemInputs[0]))
                    return;
                helper.assertTrue(RecoveryRecipePublisher.sameOutputs(row, selected)
                                && Arrays.equals(row.fluidOutputs, selected.fluidOutputs),
                        map.internalName + " page " + index + " differs from execution for "
                                + Arrays.toString(row.itemInputs) + Arrays.toString(row.fluidInputs));
            });
        }
        helper.succeed();
    }

    public static final class ExistingFormAddon implements AddonMaterialContributor {
        private static final String WOOD = "BathProbeWood";
        public static final String ALIAS_METAL = "Aluminum";
        static final MaterialProcessKey<SpecialProcessValue> PROCESS = MaterialProcessKey.multiple(
                new DataKey("gt6ce_form_test", "alias_probe"), SpecialProcessValue.class);
        @Override public String addonId() { return "gt6ce_form_test"; }
        @Override public List<MaterialDeclaration> materials() {
            return List.of(
                    MaterialDeclaration.builder(WOOD).build(),
                    MaterialDeclaration.builder(ALIAS_METAL).metal().build());
        }
        @Override public void link() {
            GTMaterialRegistry.get(WOOD).put(MaterialProperty.WOOD);
        }
        @Override public void materialInfo(MaterialRegistrar registrar) {
            registrar.registerForm("Cinnabar", "dust");
            registrar.registerSpecialProcess(new SpecialProcessMethod(PROCESS, "gt.recipe.bath", "probe.alias"));
            var input = new FormKey("crushedPurified");
            var output = new SpecialProcessValue.ItemOutput(new MaterialKey("Fe"), List.of(
                    new SpecialProcessValue.FormCount(new FormKey("casingSmall"), 1),
                    new SpecialProcessValue.FormCount(new FormKey("dust"), 2)), 10000);
            registrar.registerProcess(new MaterialKey("Gold"), PROCESS,
                    new MaterialProcessRule<>(java.util.Set.of(input), new SpecialProcessValue.Target(
                            java.util.Map.of(input, 1), List.of(output), List.of(), 1, 20, 0)));
            registrar.registerProcess(new MaterialKey("Lava"), PROCESS,
                    new MaterialProcessRule<>(java.util.Set.of(new FormKey("liquid")), new SpecialProcessValue.Reagent()));
        }
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void woodBathUsesDeclaredStickForms(GameTestHelper helper) {
        var linkedWood = GTMaterialRegistry.get(ExistingFormAddon.WOOD);
        helper.assertTrue(linkedWood.has(MaterialProperty.WOOD), "the addon link set the wood property");
        helper.assertTrue(GTItems.getStack(MaterialPrefix.stick, linkedWood, 1).isEmpty(),
                "a linked wood property does not register a stick");

        var input = GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get("Oak"), 1);
        helper.assertTrue(!input.isEmpty(), "the declared oak stick is registered");
        for (String name : List.of("WoodTreated", "WoodPolished")) {
            var output = GTItems.getStack(MaterialPrefix.stick, GTMaterialRegistry.get(name), 1);
            helper.assertTrue(!output.isEmpty() && MachineRecipeMaps.Bath.recipeRows.stream().anyMatch(
                    row -> row.itemInputs.length == 1 && row.matchesItemInput(0, input)
                            && row.itemOutputs.length == 1 && ItemStack.matches(row.itemOutputs[0], output)),
                    "oak stick has a Bath recipe for " + name);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void repeatedCinnabarDustRequestPreservesShredderOutputs(GameTestHelper helper) {
        var cinnabar = GTMaterialRegistry.get("Cinnabar");
        helper.assertTrue(AddonMaterials.accepts("Cinnabar", "dust"), "test addon request was accepted");
        var input = GTItems.getStack(MaterialPrefix.crushed, cinnabar, 1);
        var dust = GTItems.getStack(MaterialPrefix.dust, cinnabar, 1);
        var tiny = GTItems.getStack(MaterialPrefix.dustTiny, cinnabar, 1);
        var fraction = GTItems.getStack(MaterialPrefix.dustDiv72, cinnabar, 1);
        helper.assertTrue(!input.isEmpty() && !dust.isEmpty() && !tiny.isEmpty() && !fraction.isEmpty(),
                "the source forms are registered");
        var rows = MachineRecipeMaps.Shredder.recipeRows.stream()
                .filter(row -> row.itemInputs.length == 1 && ItemStack.matches(row.itemInputs[0], input))
                .toList();
        helper.assertTrue(rows.stream().anyMatch(row -> row.itemOutputs.length >= 3
                && row.itemOutputs[0].getItem() == dust.getItem()
                && row.itemOutputs[1].getItem() == tiny.getItem()
                && row.itemOutputs[2].getItem() == fraction.getItem()),
                "crushed Cinnabar retains dust, tiny dust and 1/72 dust outputs");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void sinteredTungstenIngotShredsIntoTungstenDust(GameTestHelper helper) {
        var input = GTItems.getStack(MaterialPrefix.ingot, GTMaterialRegistry.get("TungstenSintered"), 1);
        var dust = GTItems.getStack(MaterialPrefix.dust, GTMaterialRegistry.get("Tungsten"), 1);
        helper.assertTrue(!input.isEmpty() && !dust.isEmpty(), "sintered tungsten and tungsten dust are registered");
        helper.assertTrue(
                MachineRecipeMaps.Shredder.recipeRows.stream()
                        .anyMatch(row -> row.itemInputs.length == 1
                                && ItemStack.matches(row.itemInputs[0], input)
                                && row.itemOutputs.length >= 1
                                && ItemStack.matches(row.itemOutputs[0], dust)),
                "sintered tungsten ingot shreds into tungsten dust");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void genericRecoveryConflictsAreExplicitAndSpecificWins(GameTestHelper helper) {
        var input = new ItemStack(Items.DRAGON_EGG);
        Recipe generic = generic(row(input, new ItemStack(Items.ARROW), "test:fallback"));
        Recipe specific = explicit(row(input, new ItemStack(Items.SPECTRAL_ARROW), "test:owner"));
        try {
            helper.assertTrue(
                    RecoveryRecipePublisher.publish(MachineRecipeMaps.Shredder, generic) != null,
                    "first generic row publishes");
            helper.assertTrue(
                    RecoveryRecipePublisher.publish(MachineRecipeMaps.Shredder, copy(generic)) == null,
                    "equivalent generic row deduplicates");

            boolean conflict = false;
            try {
                RecoveryRecipePublisher.publish(
                        MachineRecipeMaps.Shredder,
                        generic(row(input, new ItemStack(Items.DRAGON_BREATH), "test:other-fallback")));
            } catch (IllegalStateException expected) {
                conflict = expected.getMessage().contains("Conflicting recovery rows");
            }
            helper.assertTrue(conflict, "different generic outputs fail with a conflict");
            helper.assertTrue(
                    RecoveryRecipePublisher.publishIsolated(
                                    MachineRecipeMaps.Shredder,
                                    generic(row(input, new ItemStack(Items.DRAGON_BREATH), "test:isolated-conflict")))
                            == null,
                    "an external row conflict is isolated instead of aborting the generation");
            helper.assertTrue(
                    MachineRecipeMaps.Shredder.recipeRows.stream()
                            .anyMatch(row -> "test:fallback".equals(row.source)),
                    "the existing row survives an isolated candidate conflict");

            helper.assertTrue(
                    RecoveryRecipePublisher.publish(MachineRecipeMaps.Shredder, specific) != null,
                    "specific owner replaces a generic row");
            helper.assertTrue(
                    MachineRecipeMaps.Shredder.recipeRows.stream()
                            .anyMatch(row -> "test:owner".equals(row.source)),
                    "specific row is published");
            helper.assertFalse(
                    MachineRecipeMaps.Shredder.recipeRows.stream()
                            .anyMatch(row -> "test:fallback".equals(row.source)),
                    "generic row is withdrawn");
        } finally {
            MachineRecipeMaps.Shredder.removeAll(List.of(generic, specific));
        }
        helper.assertTrue(
                RecoveryRecipePublisher.inspect(
                                MachineRecipeMaps.Shredder,
                                generic(row(input, new ItemStack(Items.ARROW), "test:fallback")))
                        .action()
                        == RecoveryRecipePublisher.Action.PUBLISH,
                "source text does not participate in recovery ownership");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void matchingInputsPrefersTheSameRecoveryFamily(GameTestHelper helper) {
        var input = new ItemStack(Items.DRAGON_EGG);
        Recipe first = RecoveryRecipePublisher.generic(
                row(input, new ItemStack(Items.ARROW), "test:first-family"), "first-family");
        Recipe second = RecoveryRecipePublisher.generic(
                row(input, new ItemStack(Items.ARROW), "test:second-family"), "second-family");
        helper.assertTrue(
                RecoveryRecipePublisher.matchingInputs(second, List.of(first, second)) == second,
                "family-aware owner lookup does not select a different family first");
        helper.succeed();
    }

    private static Recipe row(ItemStack input, ItemStack output, String source) {
        return new Recipe(
                        new ItemStack[] {input.copy()},
                        new ItemStack[] {output.copy()},
                        null,
                        null,
                        null,
                        16,
                        16,
                        0)
                .withMaterialRecovery()
                .withItemInputGuard(0, stack -> true)
                .withSource(source);
    }

    private static Recipe copy(Recipe source) {
        return generic(row(new ItemStack(Items.DRAGON_EGG), new ItemStack(Items.ARROW), "test:copy"));
    }

    private static Recipe generic(Recipe recipe) {
        return RecoveryRecipePublisher.generic(recipe, "test-generic");
    }

    private static Recipe explicit(Recipe recipe) {
        return RecoveryRecipePublisher.explicit(recipe, "test-explicit");
    }
}
