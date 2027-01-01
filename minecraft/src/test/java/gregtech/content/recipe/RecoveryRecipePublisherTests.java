package gregtech.content.recipe;

import gregtech.api.addon.platform.AddonItems;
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
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.NbtCompat;
import gregtech.bridge.stack.StackData;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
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
import gregtech.engine.recipe.RecipeInputs;
import gregtech.testcompat.TestGameCompat;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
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

    private static void assertInputIdentity(GameTestHelper helper, ItemStack stack, MaterialPrefix expected) {
        var form = ItemMaterialForms.formOf(stack);
        var composition = AddonItems.composition(stack);
        helper.assertTrue(form != null && form.prefix() == expected
                        && composition.prefix().isEmpty() && !composition.units().isEmpty(),
                "input identity does not replace the SDK composition prefix: " + stack);
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void vanillaPrismarineRecoversOnlyItsOriginalIngredients(GameTestHelper helper) {
        var prismarine = GTMaterialRegistry.get("Prismarine");
        var map = MachineRecipeMaps.Shredder;
        var shard = new ItemStack(Items.PRISMARINE_SHARD);
        var crystals = new ItemStack(Items.PRISMARINE_CRYSTALS);
        var key = new MaterialKey("Prismarine");
        var bindings = MaterialViews.catalog().formBindings().find(key);
        helper.assertTrue(bindings.size() == 2 && bindings.contains(new MaterialFormBinding(
                        key, new FormKey("dust"), MaterialFormKind.ITEM, "minecraft:prismarine_shard", GTValues.U))
                        && bindings.contains(new MaterialFormBinding(
                        key, new FormKey("gem"), MaterialFormKind.ITEM, "minecraft:prismarine_crystals", GTValues.U)),
                "only vanilla dust and gem should be bound: " + bindings);
        var block = new ItemStack(Items.PRISMARINE);
        helper.assertTrue(ItemMaterialRegistry.base(Items.PRISMARINE).isPresent()
                        && ItemMaterialForms.formOf(block) == null,
                "prismarine blocks must have composition only");
        assertInputIdentity(helper, new ItemStack(Items.GLASS_PANE), MaterialPrefix.plate);
        var unit = List.of(MaterialComponent.of(prismarine, GTValues.U));
        for (var input : List.of(shard, crystals)) {
            var prefix = input == shard ? MaterialPrefix.dust : MaterialPrefix.gem;
            var data = ItemMaterialRegistry.base(input.getItem()).orElseThrow();
            helper.assertTrue(ItemMaterialForms.formOf(input).prefix() == prefix && data.components().equals(unit)
                            && ItemMaterialForms.matches(prefix.getName(), "Prismarine", input),
                    "wrong one-unit form for " + input);
            helper.assertTrue(AddonItems.composition(input).prefix().equals(prefix.getName()), "SDK form of " + input);
            helper.assertTrue(map.findRecipe(List.of(input), List.of(), false, 1, map.itemOutputSlots) == null
                            && map.findRecipe(List.of(renamed(helper, input)), List.of(), false, 1, map.itemOutputSlots) == null,
                    "native unit cannot be shredded into itself: " + input);
        }
        helper.assertTrue(map.findRecipe(List.of(new ItemStack(Items.TRIDENT)), List.of(), false, 1, map.itemOutputSlots) == null,
                "prismarine dust must not enable trident recovery");
        for (var path : List.of("dust/prismarine", "crafting_inputs/dusts/prismarine")) {
            var id = Mc.gregtechId(path);
            helper.assertTrue(shard.getTags().anyMatch(tag -> tag.location().equals(id))
                            && crystals.getTags().noneMatch(tag -> tag.location().equals(id)),
                    "only shards belong in " + id);
        }
        var resources = helper.getLevel().getServer().getResourceManager();
        for (var namespace : List.of("forge", "c")) {
            var id = Mc.parseId(Mc.normalizeTagPath(namespace + ":tags/items/dusts/prismarine.json"));
            helper.assertTrue(resources.getResourceStack(id).stream()
                            .noneMatch(resource -> resource.sourcePackId().equals("gt6ce:material_tags")),
                    "GT must not export prismarine shards to " + id);
        }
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
        helper.assertTrue(row != null && row.materialRecovery && ItemStack.matches(row.itemInputs[0], input)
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
    public static void coalShreddingKeepsRegisteredInputsSeparateDespiteUnification(GameTestHelper helper) {
        var coal = GTMaterialRegistry.get("Coal");
        var dust = GTItems.getStack(MaterialPrefix.dust, coal);
        var vanilla = GTItems.getStack(MaterialPrefix.gem, coal);
        var registered = GTItems.getObject(MaterialPrefix.gem, coal);
        helper.assertTrue(registered != null && vanilla.is(Items.COAL) && registered.get() != Items.COAL,
                "normal coal outputs are unified but the GT gem remains registered");
        var gem = new ItemStack(registered.get());
        for (var input : List.of(vanilla, gem)) {
            int ticks = input.is(Items.COAL) ? 2 : 16;
            var rejected = List.of(input.is(Items.COAL) ? gem : vanilla);
            assertShredderRoute(helper, input, dust, ticks, rejected);
            assertShredderRoute(helper, renamed(helper, input), dust, ticks, rejected);
            assertBronzeShredding(helper, renamed(helper, input), dust, (ticks + 3) / 4);
        }
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void explicitGrindingOwnsOnlyItsPhysicalInput(GameTestHelper helper) {
        var flint = GTMaterialRegistry.get("Flint");
        var vanilla = new ItemStack(Items.FLINT);
        var gem = GTItems.getCreativeStack(MaterialPrefix.gem, flint);
        var dust = GTItems.getStack(MaterialPrefix.dust, flint);
        helper.assertTrue(!gem.isEmpty() && !gem.is(Items.FLINT), "registered GT flint is distinct from vanilla flint");
        for (var stack : List.of(vanilla, renamed(helper, vanilla)))
            assertShredderRoute(helper, stack, dust, 16, List.of(gem));
        for (var stack : List.of(gem, renamed(helper, gem)))
            assertShredderRoute(helper, stack, dust, MaterialRecoveryRules.staticShredderWork(flint), List.of(vanilla));
        var count = MachineRecipeMaps.Shredder.recipeRows.stream()
                .filter(row -> row.enabled && !row.hidden && row.matchesItemInput(0, vanilla)).count();
        helper.assertTrue(count == 1, "explicit flint grinding must not also show generic fallback rows: " + count);
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void shearsShreddingConsumesOnlyThePlannedDurability(GameTestHelper helper) {
        var iron = GTMaterialRegistry.get("Iron");
        var full = new ItemStack(Items.SHEARS);
        var worn = full.copy();
        helper.assertTrue(worn.getMaxDamage() == 238, "the half-worn shears fixture needs 238 durability");
        worn.setDamageValue(119);
        var items = new ListTag();
        items.add(NbtCompat.saveItem(new ItemStack(Items.DIAMOND), helper.getLevel().registryAccess()));
        for (var input : List.of(full, worn)) {
            int units = input == full ? 2 : 1;
            var dust = GTItems.getStack(MaterialPrefix.dust, iron, units);
            var named = renamed(helper, input);
            var loaded = named.copy();
            StackData.update(loaded, tag -> tag.put("Items", items));
            helper.assertTrue(MachineRecipeMaps.Shredder.findRecipe(List.of(loaded), List.of(), true, 1, 1) == null,
                    "shears with stored contents must not be recycled at damage " + input.getDamageValue());
            var rejected = List.of(input == full ? worn : full, loaded);
            long ticks = units * MaterialRecoveryRules.shredderWork(iron);
            assertShredderRoute(helper, input, dust, ticks, rejected);
            assertShredderRoute(helper, named, dust, ticks, rejected);
        }
        helper.succeed();
    }

    private static void assertShredderRoute(
            GameTestHelper helper, ItemStack input, ItemStack dust, long ticks, List<ItemStack> rejected) {
        var row = MachineRecipeMaps.Shredder.findRecipe(List.of(input), List.of(), true, 1, 1);
        helper.assertTrue(row != null && row.durationTicks == ticks && row.energyPerTick == 16
                        && row.itemOutputs.length == 1 && ItemStack.matches(row.getOutput(0), dust),
                input + " must yield " + dust + " in " + ticks + " ticks at 16 EU/t");
        var remaining = RecipeInputs.consume(row, List.of(input), List.of(), 1);
        helper.assertTrue(remaining != null && remaining.items().get(0).isEmpty(), "the row must consume " + input);
        for (var other : rejected) {
            helper.assertTrue(RecipeInputs.consume(row, List.of(other), List.of(), 1) == null,
                    "the resolved row for " + input + " must not consume " + other + " at damage " + other.getDamageValue());
        }
    }

    private static ItemStack renamed(GameTestHelper helper, ItemStack input) {
        var anvil = new AnvilMenu(0, TestGameCompat.mockPlayer(helper).getInventory());
        anvil.getSlot(0).set(input.copy());
        anvil.setItemName("Lucky");
        var named = anvil.getSlot(2).getItem().copy();
        helper.assertTrue(named.is(input.getItem()) && named.getHoverName().getString().equals("Lucky"),
                "the anvil renamed " + input);
        return named;
    }

    private static void assertBronzeShredding(GameTestHelper helper, ItemStack input, ItemStack dust, int ticks) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(1, 1, 1));
        var block = BuiltInRegistries.BLOCK.get(Mc.gregtechId("shredder_bronze"));
        // The bottom outlet ejects into air on the same tick that completes the job.
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, block.defaultBlockState());
        var machine = (BasicMachineBlockEntity) level.getBlockEntity(pos);
        var port = BlockCapabilities.itemHandler(machine, Direction.UP);
        helper.assertTrue(port != null && port.insertItem(0, input.copy(), false).isEmpty(),
                "the bronze Shredder must accept " + input + " from above");
        var items = machine.autoIOInventory().items();
        for (int tick = 1; tick <= ticks; tick++) {
            helper.assertTrue(machine.doInject(machine.spec().energyTag(), null, machine.spec().energyInMax(), 1, true) == 1,
                    "the bronze Shredder must accept its rated energy packet");
            BasicMachineBlockEntity.serverTick(level, pos, machine.getBlockState(), machine);
            var output = items.getStackInSlot(machine.inputSlots());
            helper.assertTrue(tick < ticks ? output.isEmpty()
                            : items.getStackInSlot(0).isEmpty() && ItemStack.matches(output, dust),
                    "bronze Shredder must consume " + input + " and finish on tick " + ticks
                            + "; tick " + tick + " has input " + items.getStackInSlot(0) + " and output " + output);
        }
        items.setStackInSlot(machine.inputSlots(), ItemStack.EMPTY);
        level.removeBlock(pos, false);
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
