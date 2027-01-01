package gregtech.content.recipe;

import gregtech.engine.material.FormIdentity;
import gregtech.bridge.recipe.CraftingRecipeCompat;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.bridge.stack.StackData;
import gregtech.testcompat.TestRecipeCompat;
import gregtech.api.addon.recipe.MachineRecipeDocuments;
import gregtech.api.material.GTValues;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.content.block.BlackSandDefinitions;
import gregtech.content.block.DenseOreBlock;
import gregtech.content.block.OreBlock;
import gregtech.content.block.OreHostStone;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.content.block.SpecialOreDefinitions;
import gregtech.content.block.wood.FallenLogBlock;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.CraftingItemCompositions;
import gregtech.content.material.Materials;
import gregtech.content.material.generated.WoodMaterials;
import gregtech.content.registry.GTItems;
import gregtech.content.registry.GTRemainingIconBlocks;
import gregtech.content.registry.SpecialOreBlocks;
import gregtech.engine.machine.crucible.CrucibleItemInput;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemFormTags;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.material.MaterialGeneration;
import gregtech.engine.material.MaterialMass;
import gregtech.engine.material.MaterialPublication;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.material.PackFormOverrides;
import gregtech.engine.sensor.PhysicalItemMass;
import gregtech.gametest.MaterialTagProbeFixture;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.NonNullList;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
*///?} else {
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
public final class MaterialReloadTests {
    private MaterialReloadTests() {}

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void surfaceBlocksAndPlatformCompositions(GameTestHelper helper) {
        for (String id : List.of("log_dry", "log_rotten", "log_mossy", "log_frozen")) {
            var log = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
            helper.assertTrue(log instanceof FallenLogBlock && log.asItem() == item(id)
                    && !SpecialOreBlocks.contains(log)
                    && log.defaultBlockState().getMapColor(helper.getLevel(), BlockPos.ZERO) == MapColor.WOOD,
                    id + " must be a wooden surface log with its own item");
        }
        for (String id : BlackSandDefinitions.IDS) {
            var sand = ItemMaterialRegistry.base(item(id)).orElseThrow();
            helper.assertTrue(sand.material() == GTMaterialRegistry.get(BlackSandDefinitions.SPECS.get(id).material())
                    && sand.amount() == 9 * GTValues.U, id + " must contain nine units of its mineral");
        }
        for (DyeColor colour : DyeColor.values()) {
            String id = "glowtus_" + colour.getName();
            var glowtus = item(id);
            var data = ItemMaterialRegistry.base(glowtus)
                    .orElseThrow(() -> new IllegalStateException("Missing composition for " + id));
            helper.assertTrue(ItemMaterialForms.processingPrefix(glowtus) == null && data.components().size() == 1
                    && data.material() == Materials.Glowstone && data.amount() == GTValues.U4,
                    id + " must contain only a quarter unit of glowstone");
            var parts = CrucibleItemInput.parse(new ItemStack(glowtus));
            helper.assertTrue(parts.size() == 1 && parts.get(0).material == Materials.Glowstone
                    && parts.get(0).amount == GTValues.U4,
                    id + " must yield only a quarter unit of glowstone in the crucible");
        }
        for (String icon : SpecialOreDefinitions.ORDERED_ICONS) {
            String id = icon.startsWith("ore_") ? "block_" + icon : icon;
            var block = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
            var data = ItemMaterialRegistry.base(item(id)).orElseThrow();
            helper.assertTrue(block instanceof DenseOreBlock ore && SpecialOreBlocks.contains(block)
                    && ItemMaterialForms.processingPrefix(item(id)) == MaterialPrefix.oreDense && data.material() == ore.material(),
                    id + " must keep the dense ore composition of its registered block");
        }
        var plate = ItemMaterialRegistry.base(item("planks_treated")).orElseThrow();
        helper.assertTrue(ItemMaterialForms.processingPrefix(item("planks_treated")) == MaterialPrefix.plate
                && plate.material() == WoodMaterials.WoodTreated
                && plate.amount() == GTValues.U, "the treated plank must remain one treated wood plate");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline")
    public static void publicFormBindingsProjectTypedBlockAndItemAliases(GameTestHelper helper) {
        var bindings = MaterialViews.catalog().formBindings();
        var iron = new MaterialKey("Iron");
        var ironBlock = new MaterialFormBinding(iron, new FormKey("blockIngot"), MaterialFormKind.BLOCK,
                "minecraft:iron_block", 9 * GTValues.U);
        helper.assertTrue(bindings.find(iron).contains(ironBlock),
                "a vanilla storage block is a public block binding with the full block weight");
        helper.assertTrue(bindings.find(iron).stream().noneMatch(binding -> binding.id().equals("minecraft:iron_ore")
                        || binding.id().equals("minecraft:raw_iron")),
                "vanilla ore and raw role names do not grant GT processing prefixes");
        var glass = new MaterialKey("Glass");
        helper.assertTrue(bindings.find(glass).stream().filter(b -> b.id().equals("minecraft:glass_pane")).toList().equals(
                List.of(new MaterialFormBinding(glass, new FormKey("plate"), MaterialFormKind.ITEM, "minecraft:glass_pane", GTValues.U))),
                "the catalog reports only the pane's intrinsic identity");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_baseline")
    public static void formIdentitiesKeepAliasesRolesAndEmptyPlaceholders(GameTestHelper helper) {
        gregtech.engine.material.MaterialUnification.FOOD_BARS.forEach((name, path) -> {
            var material = GTMaterialRegistry.get(name);
            var bar = new ItemStack(item(path));
            var ingot = GTItems.getStack(MaterialPrefix.ingot, material);
            helper.assertTrue(FormIdentity.item(MaterialPrefix.ingot, material)
                            .equals(MaterialEquivalence.pureForm(bar))
                            && (ingot.isEmpty() || ingot.getItem() == bar.getItem()),
                    "food ingots retain their edible canonical item: " + name);
        });
        helper.assertTrue(GTItems.getStack(MaterialPrefix.ingot, GTMaterialRegistry.get("FishCooked")).getItem()
                == item("cooked_fish_bar"), "cooked fish ingots use the canned food input");
        var pane = new ItemStack(Items.GLASS_PANE);
        var plate = FormIdentity.item(MaterialPrefix.plate, Materials.Glass);
        helper.assertTrue(ItemMaterialForms.origin(Items.GLASS_PANE) == ItemMaterialForms.Origin.UNIFICATION
                && ItemMaterialForms.formOf(Items.GLASS_PANE).equals(plate)
                && ItemMaterialForms.usableFormOf(pane).equals(plate)
                && ItemMaterialForms.nativeItemForm(pane) == null
                && ItemMaterialForms.matches("plateGem", "Glass", pane)
                && MaterialEquivalence.pureForm(pane).equals(plate), "glass panes are plates with a directional gem-plate input use");
        StackData.putInt(pane, "test", 1);
        helper.assertTrue(ItemMaterialForms.formOf(pane).equals(plate) && MaterialEquivalence.pureForm(pane) == null,
                "stack data prevents equivalence without erasing the pane's identity");

        for (var ore : List.of(Items.REDSTONE_ORE, Items.DEEPSLATE_REDSTONE_ORE)) {
            var parts = CrucibleItemInput.parse(new ItemStack(ore));
            helper.assertTrue(parts.size() == 1 && parts.get(0).material == Materials.Redstone
                    && parts.get(0).amount == 2 * GTValues.U,
                    "vanilla redstone ore hosts must not acquire the GT ore crushing multiplier");
        }
        var drill = GTItems.getStack(MaterialPrefix.toolHeadDrill, Materials.Steel);
        helper.assertTrue(ItemMaterialForms.usableFormOf(drill) == ItemMaterialForms.itemForm(drill)
                && ItemMaterialForms.usableFormOf(drill) == ItemMaterialForms.nativeItemForm(drill)
                && ItemMaterialForms.usableFormOf(drill).prefix() == MaterialPrefix.toolHeadDrill
                && ItemMaterialForms.usableFormOf(drill).material() == Materials.Steel
                && ItemMaterialForms.usableFormOf(drill).roles().equals(Map.of(new gregtech.api.material.DataKey("gt6ce","base"), FormIdentity.part(Materials.Steel)))
                && ItemMaterialRegistry.get(drill).orElseThrow().components().size() == 1
                && MaterialEquivalence.pureForm(drill) == null
                && MaterialEquivalence.processingForm(drill) == null,
                "a same-material drill keeps both roles even though its physical components merge");
        var emptyHead = GTItems.getStack(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty);
        helper.assertTrue(ItemMaterialForms.formOf(emptyHead).equals(
                        FormIdentity.item(MaterialPrefix.toolHeadPickaxeGem, Materials.Empty))
                && ItemMaterialForms.formOf(emptyHead).roles().isEmpty()
                && ItemMaterialForms.nativeItemForm(emptyHead) == null
                && ItemMaterialForms.usableFormOf(emptyHead) == null && ItemMaterialRegistry.get(emptyHead).isEmpty(),
                "the empty pickaxe placeholder has an identity, no base and no crafting or recovery material");
        var emptyBullet = GTItems.getStack(MaterialPrefix.bulletGtSmall, Materials.Empty);
        helper.assertTrue(ItemMaterialForms.formOf(emptyBullet).equals(
                        FormIdentity.item(MaterialPrefix.bulletGtSmall, Materials.Empty))
                && ItemMaterialForms.formOf(emptyBullet).roles().equals(
                                Map.of(new gregtech.api.material.DataKey("gt6ce","casing"), FormIdentity.part(Materials.Brass), new gregtech.api.material.DataKey("gt6ce","propellant"), FormIdentity.part(Materials.Gunpowder)))
                && ItemMaterialForms.nativeItemForm(emptyBullet) == null
                && ItemMaterialForms.usableFormOf(emptyBullet) == null
                && ItemMaterialRegistry.get(emptyBullet).orElseThrow().components().size() == 2,
                "the empty bullet retains its casing and propellant but has no usable projectile form");

        var sandOre = OreBlock.stackFor(Materials.Iron, OreHostStone.SAND);
        helper.assertTrue(ItemMaterialForms.formOf(sandOre).equals(
                        FormIdentity.ore("ore", Materials.Iron, BlockMaterialPrefix.ore, "sand"))
                && ItemMaterialForms.matches("ore", Materials.Iron.getName(), sandOre),
                "ore identity reads the stack's host state without inferring it from recovery materials");
        var gravel = ItemMaterialForms.usableFormOf(OreBlock.stackFor(Materials.Iron, OreHostStone.GRAVEL));
        var mud = ItemMaterialForms.usableFormOf(OreBlock.stackFor(Materials.Iron, OreHostStone.MUD));
        var small = (OreBlock) GTBlocks.getObject(BlockMaterialPrefix.oreSmall, Materials.Iron).get();
        var smallMud = ItemMaterialForms.usableFormOf(OreBlock.withStone(new ItemStack(small), small.stateFor(OreHostStone.MUD)));
        helper.assertTrue(gravel.key().equals(mud.key()) && !mud.key().equals(smallMud.key())
                && "gravel".equals(gravel.hostId()) && "mud".equals(mud.hostId())
                && !gravel.equals(mud) && !mud.equals(smallMud) && smallMud.blockPrefix() == BlockMaterialPrefix.oreSmall,
                "an ore key must not erase the host or the ore size");
        helper.assertTrue(ItemMaterialForms.matches("wireGt01", Materials.RedAlloy.getName(), new ItemStack(item("wire_01_redalloy")))
                        && ItemMaterialForms.matches("cableGt01", Materials.RedAlloy.getName(), new ItemStack(item("cable_01_redalloy"))),
                "bare and insulated signal wires use distinct registered forms");
        helper.assertTrue(ItemMaterialForms.matches("wireGt04", Materials.Copper.getName(), new ItemStack(item("wire_04_copper"))),
                "bare wires have a size-specific form outside the item prefix registry");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "recipe_bootstrap")
    public static void waterliliesUsePlaceOnWaterItemsAndRetiredWireIsAbsent(GameTestHelper helper) {
        var hexalily = item("flower_hexalily");
        helper.assertTrue(
                hexalily instanceof PlaceOnWaterBlockItem,
                "flower_hexalily must register a PlaceOnWaterBlockItem, got " + hexalily.getClass().getName());
        for (DyeColor colour : DyeColor.values()) {
            String id = "glowtus_" + colour.getName();
            var glowtus = item(id);
            helper.assertTrue(
                    glowtus instanceof PlaceOnWaterBlockItem,
                    id + " must register a PlaceOnWaterBlockItem, got " + glowtus.getClass().getName());
        }
        helper.assertFalse(
                BuiltInRegistries.BLOCK.containsKey(ResourceLocation.fromNamespaceAndPath("gt6ce", "long_dist_wire")),
                "retired gt6ce:long_dist_wire must not be registered as a block");
        helper.assertTrue(
                GTRemainingIconBlocks.all().size() == 35,
                "remaining icon/column fallback must register exactly 35 blocks, got "
                        + GTRemainingIconBlocks.all().size());
        helper.succeed();
    }

//? if >=1.21.1 {
/*    @GameTest(template = "test_empty", batch = "material_reload", timeoutTicks = 200)
    public static void machineDatapackPriorityRequiresAnExactLong(GameTestHelper helper) {
        String json = """
                {"type":"gt6ce:machine","map":"gt.recipe.crusher",
                 "item_inputs":[{"item":"minecraft:stone"}],
                 "item_outputs":[{"item":"minecraft:gravel"}],
                 "eu_per_tick":16,"duration":20,"priority":%s}
                """;
        var ops = helper.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
        var codec = net.minecraft.world.item.crafting.Recipe.CODEC;
        var recipe = codec.parse(ops, com.google.gson.JsonParser.parseString(json.formatted("9223372036854775807.0")))
                .getOrThrow();
        helper.assertTrue(recipe instanceof MachineDatapackRecipe machine
                        && machine.addition().priority() == Long.MAX_VALUE,
                "The largest signed priority is preserved through the recipe codec");
        for (String invalid : List.of("9007199254740992.5", "-9223372036854775809")) {
            var result = codec.parse(ops, com.google.gson.JsonParser.parseString(json.formatted(invalid)));
            helper.assertTrue(result.error().map(error -> error.message().contains("priority")).orElse(false),
                    "The recipe codec rejects invalid priority " + invalid);
        }
        helper.succeed();
    }

*///?}
    @GameTest(template = "test_empty", batch = "material_baseline", timeoutTicks = 200)
    public static void bedrockFlowerHasItsDeclaredPhysicalMass(GameTestHelper helper) {
        var sagebrush = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", "flower_sagebrush"));
        var composition = ItemMaterialRegistry.base(sagebrush).orElseThrow();
        helper.assertTrue(composition.components().size() == 1, "sagebrush has one material component");
        var component = composition.components().get(0);
        helper.assertTrue(
                component.material() == WoodMaterials.Acacia && component.amount() == GTValues.U,
                "sagebrush contains one unit of Acacia");
        double expected = 2 * MaterialMass.kilograms(WoodMaterials.Acacia, GTValues.U);
        helper.assertTrue(
                expected > 0 && PhysicalItemMass.kilograms(new ItemStack(sagebrush, 2)) == expected,
                "the weight sensor uses the declared material for each flower");
        helper.succeed();
    }

    @GameTest(template = "test_empty", batch = "material_reload", timeoutTicks = 6000)
    public static void twoRealReloadsPreserveOwnedRecipes(GameTestHelper helper) {
        assertIndependentTagForms(helper);
        assertAddonProcessTags(helper);
        var materialTags = reloadInputs(helper);
        var server = helper.getLevel().getServer();
        var packs = List.copyOf(server.getPackRepository().getSelectedIds());
        int applications = MachineRecipeOverlay.applications();
        int owned = SharedSpecialProcessRows.owned().size();
        int bath = MachineRecipeMaps.Bath.recipeRows.size();
        var previous = MaterialPublication.current();
        var nativeForms = ItemMaterialForms.nativeAliases();
        var identities = GTMaterialRegistry.registeredNames();
        var itemKeys = Set.copyOf(BuiltInRegistries.ITEM.keySet());
        var done = new AtomicBoolean();
        var failure = new AtomicReference<Throwable>();
        server.reloadResources(packs).thenCompose(ignored -> {
            helper.assertTrue(MachineRecipeOverlay.applications() == applications + 1,
                    "the first reload applies one overlay");
            helper.assertTrue(materialTags.equals(reloadInputs(helper)), "first reload changed material tag members");
            return server.reloadResources(packs);
        }).thenRun(() -> {
            helper.assertTrue(materialTags.equals(reloadInputs(helper)), "second reload changed material tag members");
            var current = GTMaterialRegistry.registeredNames();
            helper.assertTrue(current.size() == identities.size(), "reloads preserve the material and alias count");
            identities.forEach((name, material) -> helper.assertTrue(current.get(name) == material,
                    "reloads preserve material identity for " + name));
            helper.assertTrue(itemKeys.equals(BuiltInRegistries.ITEM.keySet()), "reloads preserve registered item keys");
        })
                .whenComplete((ignored, error) -> { failure.set(error); done.set(true); });
        await(helper, applications, owned, bath, previous, nativeForms, done, failure);
    }

    private static Map<ResourceLocation, Set<Item>> reloadInputs(GameTestHelper helper) {
        var result = new HashMap<ResourceLocation, Set<Item>>();
        BuiltInRegistries.ITEM.getTagNames().filter(tag -> tag.location().toString().startsWith("gt6ce:material/"))
                .forEach(tag -> {
                    var members = new HashSet<Item>();
                    for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(tag)) members.add(holder.value());
                    if (!members.isEmpty()) result.put(tag.location(), members);
                });
        var level = helper.getLevel();
        for (var type : List.of(RecipeType.SMELTING, RecipeType.BLASTING)) {
            var output = TestRecipeCompat.assembleCooking(level.getRecipeManager(), type,
                    new ItemStack(Items.NETHER_GOLD_ORE), level);
            helper.assertTrue(output.is(Items.GOLD_INGOT) && output.getCount() == 1,
                    type + " must retain the vanilla nether gold ore recipe");
        }
        var carbide = ResourceLocation.fromNamespaceAndPath("gt6ce", "material/tungsten_carbide");
        helper.assertTrue(result.containsKey(carbide), "missing tungsten carbide material tag");
        helper.assertFalse(result.get(carbide).contains(item("extruder_shape_plate")),
                "recipe-derived mold composition must not feed back into material tags");
        return result;
    }

    private static void assertCurrentIronTag(GameTestHelper helper) {
        var id = MaterialTagProbeFixture.EXT_IRON_INGOT;
        var item = BuiltInRegistries.ITEM.get(id);
        var form = FormIdentity.item(MaterialPrefix.ingot, Materials.Iron);
        helper.assertTrue(ItemMaterialForms.origin(item) == ItemMaterialForms.Origin.TAG
                        && form.equals(ItemMaterialForms.formOf(item)),
                "the degraded generation retains the external iron ingot form");
        var data = ItemMaterialRegistry.base(item).orElseThrow();
        helper.assertTrue(data.components().size() == 1 && data.material() == Materials.Iron && data.amount() == GTValues.U,
                "the external ingot retains one unit of iron");
        helper.assertTrue(ItemMaterialForms.aliases().getOrDefault(form.key(), List.of()).contains(item)
                        && ItemMaterialRegistry.materialItems(Materials.Iron).contains(item),
                "both reverse indexes include the external ingot");
        var iron = new MaterialKey("Iron");
        var binding = new MaterialFormBinding(iron, new FormKey("ingot"), MaterialFormKind.ITEM, id.toString(), GTValues.U);
        helper.assertTrue(MaterialViews.catalog().formBindings().find(iron).contains(binding),
                "the public catalog includes the external ingot");
    }

    private static void assertIndependentTagForms(GameTestHelper helper) {
        var first = item("glowtus_white");
        var second = item("glowtus_red");
        var before = ItemMaterialRegistry.compositionState();
        var aliases = ItemMaterialForms.aliases();
        var sword = new ItemStack(Items.IRON_SWORD);
        var wrongAmount = FormIdentity.item(MaterialPrefix.dust, Materials.Glowstone);
        var wrongMaterial = FormIdentity.item(MaterialPrefix.dustSmall, Materials.Copper);
        try (var generation = MaterialGeneration.begin()) {
            ItemMaterialForms.publishTags(new ItemFormTags.Import(Map.of(
                    first, wrongAmount, second, wrongMaterial,
                    Items.IRON_SWORD, FormIdentity.item(MaterialPrefix.ingot, Materials.Iron),
                    Items.GLASS_PANE, wrongAmount, item("planks_treated"), wrongMaterial), Map.of()));
            var otherThread = java.util.concurrent.CompletableFuture.supplyAsync(() ->
                    ItemMaterialForms.aliases() == aliases && ItemMaterialForms.origin(first) == null
                            && ItemMaterialRegistry.compositionState().equals(before));
            helper.assertTrue(gregtech.engine.material.MaterialGeneration.fromStatic(() -> ItemMaterialForms.formOf(first)) == null,
                    "generated packs never read staged tag identities");
            helper.assertTrue(otherThread.join(), "an independent reader cannot observe the in-progress material build");
            helper.assertTrue(ItemMaterialForms.origin(first) == ItemMaterialForms.Origin.TAG
                    && ItemMaterialForms.registeredForms(first).isEmpty()
                    && ItemMaterialForms.formOf(first).equals(wrongAmount)
                    && ItemMaterialForms.formOf(second).equals(wrongMaterial),
                    "a tag form exists independently of explicit physical data and stays out of generated packs");
            helper.assertTrue(ItemMaterialForms.processingPrefix(Items.GLASS_PANE) == MaterialPrefix.plate
                    && ItemMaterialForms.origin(item("planks_treated")) == ItemMaterialForms.Origin.EXPLICIT
                    && ItemMaterialForms.processingPrefix(item("planks_treated")) == MaterialPrefix.plate,
                    "tags cannot displace either unified or explicit forms");
            for (var invalid : List.of(new ItemStack(first), new ItemStack(second), sword)) {
                helper.assertTrue(MaterialEquivalence.pureForm(invalid) == null
                                && MaterialEquivalence.processingForm(invalid) == null,
                        "both purity checks require matching amount, material and component count: " + invalid);
            }
            var ingredient = CraftingMaterialForms.conversionIngredient(sword, ItemMaterialForms.aliases(),
                    new FormIdentity.Key("ingot", "Iron"));
            var conversion = new ToolShapelessRecipe(
                    RecipeLookupCompat.shapeless(ResourceLocation.parse("gt6ce:test/ingot"), "", CraftingBookCategory.MISC,
                            new ItemStack(Items.IRON_NUGGET), NonNullList.of(Ingredient.EMPTY, ingredient)),
                    FormConversionSelector.NONE, "ingot", "Iron");
            helper.assertTrue(TestRecipeCompat.matches(conversion, 1, 1, List.of(sword), helper.getLevel()),
                    "A pristine damageable candidate can satisfy an identity slot");
            sword.setDamageValue(1);
            helper.assertTrue(!TestRecipeCompat.matches(conversion, 1, 1, List.of(sword), helper.getLevel()), "An exact crafting slot must reject a damaged candidate at match time");
            helper.assertTrue(ItemMaterialForms.formOf(sword) != null && ItemMaterialForms.usableFormOf(sword) == null
                            && MaterialEquivalence.processingForm(sword) == null,
                    "damage preserves declared identity but excludes usable recipe forms");
        }
        helper.assertTrue(ItemMaterialForms.aliases() == aliases && ItemMaterialForms.origin(first) == null
                && ItemMaterialRegistry.compositionState().equals(before),
                "an unpublished build must not change either online index");
    }

    private static void await(GameTestHelper helper, int applications, int owned, int bath,
            MaterialPublication.Stamp previous, Map<FormIdentity.Key, List<Item>> nativeForms, AtomicBoolean done, AtomicReference<Throwable> failure) {
        if (!done.get()) {
            helper.runAfterDelay(1, () -> await(helper, applications, owned, bath, previous, nativeForms, done, failure));
            return;
        }
        if (failure.get() != null) { helper.fail("resource reload failed: " + failure.get()); return; }
        assertAddonProcessTags(helper);
        helper.assertTrue(ItemMaterialForms.nativeAliases() == nativeForms, "reloads reuse the native form index");
        helper.assertTrue(MachineRecipeOverlay.applications() == applications + 2, "each real reload applies one overlay");
        helper.assertTrue(SharedSpecialProcessRows.owned().size() == owned, "special-process rows do not accumulate");
        helper.assertTrue(MachineRecipeMaps.Bath.recipeRows.size() == bath, "Bath recipe count remains stable");
        var current = MaterialPublication.current();
        helper.assertTrue(current.revision() > previous.revision(), "successful reload advances publication");
        helper.assertTrue(current.recipeRevision() == MachineRecipeOverlay.generation(), "stamp names the committed overlay");
        helper.assertTrue(current.compositionRevision() == ItemMaterialRegistry.compositionRevision(),
                "stamp names the composition used by the overlay");
        var server = helper.getLevel().getServer();
        MachineRecipeLifecycle.syncing(server.getPlayerList());
        MachineRecipeLifecycle.tags(false);
        helper.assertTrue(MachineRecipeOverlay.generation() == current.recipeRevision(),
                "sync and integrated client tags reuse the committed server generation");
        var manager = server.getRecipeManager();
        var original = List.copyOf(manager.getRecipes());
        var mold = item("extruder_shape_plate");
        helper.assertTrue(ItemMaterialRegistry.base(mold).isPresent(), "extruder shape composition is missing");
        var screw = new ItemStack(item("glowtus_white"));
        try {
            // Seed a deliberately different earlier generation. Reload must not restore this alias.
            try (var old = MaterialGeneration.begin()) {
                ItemMaterialForms.publishTags(new ItemFormTags.Import(Map.of(screw.getItem(),
                        FormIdentity.item(MaterialPrefix.screw, Materials.SteelGalvanized)), Map.of()));
                ItemMaterialRegistry.publishTagCandidates(Map.of());
                old.publish();
            }
            var beforeFailure = ItemMaterialForms.revision();
            // An empty machine marker forces the overlay to fail after the crafting batch is built.
            var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/broken_marker");
            RecipeLookupCompat.replaceUnique(
                    manager, List.of(RecipeLookupCompat.entry(id, MachineDatapackRecipe.addition(id, null))));
            MachineRecipeLifecycle.tags(true);
            helper.assertTrue(MachineRecipeOverlay.lastResult().failed(), "invalid overlay fails through the real recovery path");
            long failed = MachineRecipeOverlay.generation();
            MachineRecipeLifecycle.syncing(server.getPlayerList());
            helper.assertTrue(MachineRecipeOverlay.generation() == failed, "sync does not retry a failed generation");
            helper.assertTrue(ItemMaterialForms.revision() > beforeFailure && ItemMaterialForms.formOf(screw) == null
                    && ItemMaterialRegistry.tagInputReady(), "failed overlay publishes this generation without the old screw alias");
            assertCurrentIronTag(helper);
            var drill = gregtech.content.tool.ElectricToolAssembly.MINING_DRILL;
            var chassis = RecipeLookupCompat.byKey(manager, drill.chassisRecipeId());
            helper.assertTrue(chassis != null && chassis.getIngredients().stream().noneMatch(slot -> slot.test(screw)),
                    "fallback crafting must use today's aliases");
            helper.assertTrue(ItemMaterialRegistry.base(mold).isEmpty(),
                    "degraded overlay must discard failed rows' recipe-derived compositions");
            helper.assertTrue(MaterialPublication.current() == current, "failed overlay preserves the prior stamp");
            helper.assertTrue(MachineRecipeMaps.Bath.recipeRows.size() == MachineRecipeMaps.Bath.baselineSize(),
                    "failure restores the Bath baseline instead of a partial overlay");
        } finally {
            manager.replaceRecipes(original);
            MachineRecipeLifecycle.tags(true);
        }
        helper.assertTrue(MaterialPublication.current().recipeRevision() == current.recipeRevision() + 2,
                "the next server tag generation commits after the failed generation");
        helper.assertTrue(SharedSpecialProcessRows.owned().size() == owned, "successful overlay restores owned rows");
        var committed = MaterialPublication.current();
        var aliases = ItemMaterialForms.aliases();
        var scratch = CraftingRecipeCompat.newScratchRecipeManager(server.registryAccess());
        scratch.replaceRecipes(manager.getRecipes());
        var abort = new IllegalStateException("failed recipe swap");
        try {
            MachineRecipeOverlay.publishPrepared(scratch, server.registryAccess(), MaterialGeneration.publishedOverrides(), () -> {}, () -> {
                throw abort;
            });
            helper.fail("the final publication callback must run");
        } catch (IllegalStateException swapFailure) {
            helper.assertTrue(swapFailure == abort && MaterialPublication.current() == committed
                            && ItemMaterialForms.aliases() != aliases
                            && ItemMaterialRegistry.compositionRevision() > committed.compositionRevision()
                            && ItemMaterialRegistry.tagInputReady() && ItemMaterialRegistry.base(mold).isEmpty(),
                    "a failed swap after furnace publication must publish a fresh baseline");
            assertCurrentIronTag(helper);
        } finally {
            MachineRecipeLifecycle.tags(true);
        }
        assertFailedDegradedSwap(helper);
        assertAbortedPublication(helper, false);
        assertAbortedPublication(helper, true);
        assertFurnaceMarkers(helper);
        assertCraftingCompositions(helper);
        assertProductionCompositions(helper);
        helper.succeed();
    }

    private static void assertAbortedPublication(GameTestHelper helper, boolean furnace) {
        var access = helper.getLevel().registryAccess();
        var scratch = CraftingRecipeCompat.newScratchRecipeManager(access);
        var abort = new IllegalStateException(furnace ? "broken blasting input" : "failed crafting preparation");
        var committed = MaterialPublication.current();
        var revision = ItemMaterialForms.revision();
        var applications = MachineRecipeOverlay.applications();
        var previous = MaterialGeneration.publishedOverrides();
        var overrides = new PackFormOverrides(Map.of(Items.PAPER,
                java.util.Optional.of(FormIdentity.item(MaterialPrefix.dust, Materials.Iron))));
        try {
            MachineRecipeOverlay.publishPrepared(scratch, access, overrides, () -> {
                helper.assertTrue(MaterialGeneration.publishedOverrides() == previous
                                && ItemMaterialForms.origin(Items.PAPER) == ItemMaterialForms.Origin.PACK,
                        "the builder sees new bindings before the sync source changes");
                if (!furnace) throw abort;
                // The furnace bridge enumerates blasting candidates after the overlay has completed.
                var input = new gregtech.bridge.recipe.GTCustomIngredient() {
                    @Override protected Type<?> ingredientType() { throw new AssertionError("not serialized"); }
                    @Override public boolean test(ItemStack stack) { return false; }
                    @Override protected java.util.stream.Stream<ItemStack> displayItems() { throw abort; }
                };
                var id = ResourceLocation.parse("gt6ce:test/broken_blasting");
                var recipe = RecipeLookupCompat.blasting(id, "", net.minecraft.world.item.crafting.CookingBookCategory.MISC,
                        input.asIngredient(), new ItemStack(Items.STONE), 0, 100);
                RecipeLookupCompat.replaceUnique(scratch, List.of(RecipeLookupCompat.entry(id, recipe)));
            }, () -> helper.fail("aborted publication must not replace the manager"));
            helper.fail("publication must propagate " + abort.getMessage());
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == abort && MachineRecipeOverlay.applications() == applications + (furnace ? 1 : 0),
                    "unexpected failure stage: " + failure);
            helper.assertTrue(MaterialPublication.current() == committed && ItemMaterialForms.revision() > revision
                            && ItemMaterialRegistry.tagInputReady() && OvenRecipeBridge.addedToVanillaFurnace().isEmpty()
                            && MachineRecipeMaps.Bath.recipeRows.size() == MachineRecipeMaps.Bath.baselineSize(),
                    "failed publication must keep fresh tags and clear temporary furnace and machine rows");
            helper.assertTrue(MaterialGeneration.publishedOverrides() == overrides
                            && ItemMaterialForms.origin(Items.PAPER) == ItemMaterialForms.Origin.PACK,
                    "the degraded view publishes the matching pack decisions");
            assertCurrentIronTag(helper);
        } finally {
            MachineRecipeLifecycle.tags(true);
        }
        helper.assertTrue(MaterialGeneration.publishedOverrides().equals(previous),
                "the next normal publication removes temporary overrides");
        helper.assertTrue(MaterialPublication.current().revision() > committed.revision(),
                "next tag publication recovers after " + abort.getMessage());
    }

    private static void assertFailedDegradedSwap(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var scratch = CraftingRecipeCompat.newScratchRecipeManager(access);
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/broken_marker");
        RecipeLookupCompat.replaceUnique(scratch, List.of(RecipeLookupCompat.entry(id, MachineDatapackRecipe.addition(id, null))));
        var committed = MaterialPublication.current();
        var degraded = new AtomicReference<ItemMaterialRegistry.CompositionState>();
        var abort = new IllegalStateException("failed degraded swap");
        try {
            MachineRecipeOverlay.publishPrepared(scratch, access, MaterialGeneration.publishedOverrides(), () -> {}, () -> {
                degraded.set(ItemMaterialRegistry.compositionState());
                throw abort;
            });
            helper.fail("degraded publication must attempt the final swap");
        } catch (IllegalStateException failure) {
            helper.assertTrue(failure == abort && failure.getSuppressed().length == 1,
                    "a failed degraded swap retains the original overlay error");
            helper.assertTrue(ItemMaterialRegistry.compositionState().equals(degraded.get())
                            && MaterialPublication.current() == committed,
                    "a failed degraded swap must not repeat recovery or commit a stamp");
            assertCurrentIronTag(helper);
        } finally {
            MachineRecipeLifecycle.tags(true);
        }
    }

    private static void assertCraftingCompositions(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var manager = server.getRecipeManager();
        var access = server.registryAccess();
        assertComposition(helper, "press_bronze", "Bronze", GTValues.U * 27 / 2);
        assertComposition(helper, "extruder_shape_plate", "TungstenCarbide", GTValues.U * 2);
        assertComposition(helper, "low_heat_extruder_shape_plate", "Steel", GTValues.U * 2);
        assertComposition(helper, "press_bullet_casing_shape_small", "Steel", GTValues.U * 5 + 2 * GTValues.U9);
        var shredder = craftingRecovery(item("low_heat_extruder_shape_plate")).orElseThrow();
        helper.assertFalse(shredder.isCatalystInput(0), "shredding consumes a production mold");

        var blank = item("extruder_shape_empty");
        var shaped = item("extruder_shape_plate");
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "extruder_shapes/extruder_shape_empty");
        var output = new ItemStack(blank, 2);
        var inputs = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.IRON_INGOT));
        var working = CraftingRecipeCompat.newScratchRecipeManager(access);
        var batch = RecipeLookupCompat.MutableBatch.fromManager(manager);
        batch.removeIf((recipeId, recipe) -> recipeId.equals(id));
        var replacement = RecipeLookupCompat.shapeless(id, "", CraftingBookCategory.MISC, output, inputs);
        try (var local = MaterialGeneration.begin()) {
            ExternalOreProcessing.bindTagForms(manager, access);
            batch.replaceUnique(working);
            CraftingItemCompositions.rebuild(working, access);
            VanillaRecoveryRecipes.rebuildCraftingRows();
            helper.assertTrue(ItemMaterialRegistry.base(blank).isEmpty()
                    && ItemMaterialRegistry.base(shaped).isEmpty(), "removed recipe invalidates both mold compositions");
            helper.assertTrue(craftingRecovery(shaped).isEmpty(), "removed recipe withdraws the old shredder row");
            batch.add(id, replacement);
            batch.replaceUnique(working);
            CraftingItemCompositions.rebuild(working, access);
            VanillaRecoveryRecipes.rebuildCraftingRows();
            assertComposition(helper, "extruder_shape_empty", "Iron", GTValues.U2);
            assertComposition(helper, "extruder_shape_plate", "Iron", GTValues.U2);
            var updated = craftingRecovery(shaped).orElseThrow();
            long recovered = 0;
            for (var dust : updated.itemOutputs) {
                var composition = ItemMaterialRegistry.get(dust).orElseThrow();
                helper.assertTrue(composition.material().resolve() == GTMaterialRegistry.get("Iron").resolve(),
                        "updated shredder output is iron");
                recovered += composition.amount() * dust.getCount();
            }
            helper.assertTrue(recovered == GTValues.U2, "updated shredder output follows the divided material amount");
        } finally {
            VanillaRecoveryRecipes.rebuildCraftingRows();
        }
    }

    private static java.util.Optional<gregtech.engine.recipe.Recipe> craftingRecovery(Item item) {
        return VanillaRecoveryRecipes.craftingRows().stream()
                .filter(row -> row.itemInputs[0].is(item))
                .findFirst();
    }

    private static void assertComposition(GameTestHelper helper, String path, String material, long amount) {
        var stack = new ItemStack(item(path));
        var data = ItemMaterialRegistry.get(stack).orElseThrow();
        helper.assertTrue(data.components().size() == 1
                && data.material().resolve() == GTMaterialRegistry.get(material).resolve()
                && data.amount() == amount, path + " has its expected crafting composition: " + data.components());
        helper.assertTrue(ItemMaterialRegistry.canMelt(stack), path + " is admitted to crucible recovery");
    }

    private static Item item(String path) {
        return BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", path));
    }

    private static void assertProductionCompositions(GameTestHelper helper) {
        var cable = new ItemStack(item("cable_04_copper"));
        assertAmount(helper, cable, "Copper", 2 * GTValues.U);
        assertAmount(helper, cable, "Rubber", 2 * GTValues.U);
        assertAmount(helper, new ItemStack(item("cable_01_redalloy")), "Rubber", GTValues.U);
        assertAmount(helper, new ItemStack(item("clay_plate_mold")), "Clay", 5 * GTValues.U);
        assertAmount(helper, new ItemStack(item("fluid_measuring_pot")), "Ceramic", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("circuit_plate")), "SiliconDioxide", GTValues.U);
        assertAmount(helper, new ItemStack(item("crystal_circuit_diamond")), "Diamond", GTValues.U);
        assertAmount(helper, new ItemStack(item("crystal_circuit_emerald")), "Emerald", GTValues.U);
        assertAmount(helper, new ItemStack(item("flux_laser_lv")), "Lead", 8 * GTValues.U);
        helper.assertTrue(ItemMaterialRegistry.base(item("flux_laser_lv")).orElseThrow().components().size() > 1,
                "the flux laser includes its CO2 laser");
        for (String path : List.of("aneutronic_fusion_power_cell_helium_3", "universal_suit_helmet",
                "usb3_hdd", "portable_scanner", "robot_arm_wrench_tip", "long_dist_pipe_tungsten")) {
            helper.assertTrue(ItemMaterialRegistry.base(item(path)).isPresent(), path + " has derived composition");
        }
        var spray = new ItemStack(item("hardening_spray_2"));
        helper.assertTrue(ItemMaterialRegistry.get(spray).orElseThrow().components().equals(
                ItemMaterialRegistry.base(item("empty_spray_can")).orElseThrow().components()),
                "spray variants retain only the empty can's composition");
        var tape = gregtech.content.item.behavior.BehaviorDuctTape.consumable(1);
        var used = tape.prepared(tape.full());
        assertAmount(helper, tape.full(), "Plastic", 3 * GTValues.U / 4);
        assertAmount(helper, tape.spent(used, tape.uses() / 2), "Plastic", 3 * GTValues.U / 8);
        helper.assertFalse(ItemMaterialRegistry.canRecover(tape.used()), "a spent tape roll has no recoverable material");
        assertTapeRepack(helper, tape);
        assertLaminatorReplacement(helper, cable);
        assertFilterCoverCompositions(helper);
        assertDerivedMachineStorageAndDeviceCompositions(helper);
    }

    /**
     * Verifies single-source-of-truth recipe derivation for migrated multiblocks, Welder-only dense
     * walls, storage chains, devices, two-tier reversing groups, legacy aliases, and panel glass.
     */
    private static void assertDerivedMachineStorageAndDeviceCompositions(GameTestHelper helper) {
        // Multiblock controllers derived from MultiblockRecipePack
        assertAmount(helper, new ItemStack(item("coke_oven_main")), "Brick", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("coke_oven_main")), "Clay", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("fusion_reactor_main")), "OsmiumElemental", 128 * GTValues.U);
        assertAmount(helper, new ItemStack(item("fusion_reactor_main")), "Tungstensteel", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("largecentrifuge_tungsten_steel")), "Platinum", 5 * GTValues.U);
        assertAmount(helper, new ItemStack(item("largecentrifuge_tungsten_steel")), "Ruby", 2 * GTValues.U);
        helper.assertTrue(
                craftingRecovery(item("largecentrifuge_tungsten_steel")).isPresent(),
                "large centrifuge has crafting shredder row");
        assertAmount(helper, new ItemStack(item("control_processor_unit")), "SteelGalvanized", 8 * GTValues.U);
        assertAmount(helper, new ItemStack(item("control_processor_unit")), "Platinum", 8 * GTValues.U);
        assertAmount(helper, new ItemStack(item("control_processor_unit")), "Ruby", 4 * GTValues.U);
        helper.assertTrue(
                craftingRecovery(item("control_processor_unit")).isPresent(),
                "control processor unit has crafting shredder row");
        helper.assertTrue(craftingRecovery(item("coke_oven_main")).isPresent(), "coke oven has crafting shredder row");

        // Welder-only dense metal walls derived via MachineRecipeMaps.Welder + MaterialUnitRecipe
        assertComposition(helper, "tank_wall_dense", "StainlessSteel", 36 * GTValues.U);
        assertComposition(helper, "implosion_compressor_wall", "Tungstensteel", 36 * GTValues.U);
        helper.assertTrue(craftingRecovery(item("tank_wall_dense")).isPresent(), "dense wall has shredder row");

        // Two-tier reversing groups: Steel/Wood resolve before Iron fallback
        assertComposition(helper, "steam_turbine_steel", "Steel", 40 * GTValues.U);
        assertComposition(helper, "engine_diesel_steel", "Steel", 23 * GTValues.U);
        assertAmount(helper, new ItemStack(item("transformer_ulv_lv")), "Iron", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("bathing_pot_wood")), "Wood", 5 * GTValues.U);
        assertAmount(helper, new ItemStack(item("bathing_pot_wood")), "Lead", GTValues.U);
        // CreosoteAxleRecipe derives treated-wood/stripped-log axle cleanly
        helper.assertTrue(ItemMaterialRegistry.base(item("axle_wood_4")).isPresent(), "axle_wood_4 has derived composition");

        // Storage chains and fixed StainlessSteel locker
        assertComposition(helper, "chest_steel", "Steel", 5 * GTValues.U);
        assertComposition(helper, "safe", "Steel", 55 * GTValues.U / 2);
        var locker = new ItemStack(item("locker"));
        assertAmount(helper, locker, "StainlessSteel", 14 * GTValues.U + 2 * GTValues.U9);
        assertAmount(helper, locker, "Leather", 2 * GTValues.U);
        helper.assertTrue(ItemMaterialRegistry.canMelt(locker), "locker is admitted to crucible recovery");
        assertAmount(helper, new ItemStack(item("charging_crafting_table")), "Gold", 8 * GTValues.U);
        assertAmount(helper, new ItemStack(item("charging_crafting_table")), "Wood", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("logistics_mass_storage_steel")), "Platinum", GTValues.U);
        assertAmount(helper, new ItemStack(item("reinforced_wood_chest_steel")), "Wood", 8 * GTValues.U);
        assertAmount(helper, new ItemStack(item("reinforced_wood_chest_steel")), "Steel", 5 * GTValues.U / 2);
        assertAmount(helper, new ItemStack(item("hopper_titanium")), "Titanium", 5 * GTValues.U);
        assertAmount(helper, new ItemStack(item("hopper_titanium")), "Wood", 8 * GTValues.U);
        helper.assertTrue(craftingRecovery(item("locker")).isPresent(), "locker has crafting shredder row");

        // Migrated devices, legacy aliases, porcelain cup, panel glass, and worldgen loot chest
        assertAmount(helper, new ItemStack(item("fluid_cup")), "Porcelain", GTValues.U);
        assertAmount(helper, new ItemStack(item("tap")), "Ceramic", 3 * GTValues.U);
        assertAmount(helper, new ItemStack(item("nozzle")), "Steel", 2 * GTValues.U);
        assertAmount(helper, new ItemStack(item("nozzle")), "Rubber", GTValues.U4);
        assertAmount(helper, new ItemStack(item("battery_lead_acid_lv")), "Lead", 8 * GTValues.U);
        assertAmount(helper, new ItemStack(item("battery_lead_acid_lv")), "BatteryAlloy", 4 * GTValues.U);
        assertAmount(helper, new ItemStack(item("crystal_charger_lv")), "SteelGalvanized", 24 * GTValues.U);
        assertAmount(helper, new ItemStack(item("large_crystal_charger_lv")), "SteelGalvanized", 40 * GTValues.U);
        assertAmount(helper, new ItemStack(item("glass_glow_white")), "Glass", 9 * GTValues.U);
        assertAmount(helper, new ItemStack(item("glass_glow_white")), "Glowstone", GTValues.U);
        assertAmount(helper, new ItemStack(item("glass_glow_slab_white")), "Glowstone", GTValues.U2);
        var lootChest = item("loot_chest_blacksmith");
        var lootData = ItemMaterialRegistry.base(lootChest).orElseThrow();
        helper.assertTrue(
                lootData.components().size() == 1
                        && lootData.material().resolve() == GTMaterialRegistry.get("Stone").resolve()
                        && lootData.amount() == 8 * GTValues.U,
                "loot chest retains 8U Stone shell");
    }

    /**
     * The filter covers keep the composition of their real crafting recipes: their 1×1 self-loop reset
     * recipes must not replace it with an empty one.
     */
    private static void assertFilterCoverCompositions(GameTestHelper helper) {
        for (String path : List.of("item_filter", "fluid_filter", "item_retriever_cover")) {
            var composition = ItemMaterialRegistry.get(new ItemStack(item(path)));
            helper.assertTrue(
                    composition.isPresent() && !composition.get().components().isEmpty(),
                    path + " lost its crafting composition to its reset recipe");
        }
    }

    private static void assertAmount(GameTestHelper helper, ItemStack stack, String material, long expected) {
        var data = ItemMaterialRegistry.get(stack).orElseThrow(() -> new IllegalStateException("missing composition for " + stack));
        long amount = data.components().stream()
                .filter(component -> component.material() == GTMaterialRegistry.get(material).resolve())
                .mapToLong(component -> component.amount()).sum();
        helper.assertTrue(amount == expected, stack + " has " + expected + " units of " + material + ", got " + amount);
    }

    private static void assertTapeRepack(GameTestHelper helper,
            gregtech.content.item.behavior.ItemBehaviors.Consumable tape) {
        var level = helper.getLevel();
        var id = ResourceLocation.fromNamespaceAndPath("gt6ce", "catalog_repairs/duct_tape_repack");
        var recipe = (TapeRepackRecipe) RecipeLookupCompat.byKey(level.getRecipeManager(), id);
        helper.assertTrue(recipe != null, "duct tape repack recipe exists");
        var used = tape.spent(tape.prepared(tape.full()), tape.uses() * 7 / 8);
        var gridItems = List.of(used.copy(), used.copy(), used.copy(), used.copy());
        helper.assertTrue(TestRecipeCompat.matches(recipe, 2, 2, gridItems, level), "four used rolls can be repacked");
        var result = TestRecipeCompat.assemble(recipe, 2, 2, gridItems, level.registryAccess());
        helper.assertTrue(tape.isUsed(result) && tape.remaining(result) == tape.uses() / 2,
                "repacking four eighth-rolls returns a half-used roll");
        assertAmount(helper, result, "Plastic", 3 * GTValues.U / 8);
    }

    private static void assertLaminatorReplacement(GameTestHelper helper, ItemStack cable) {
        var server = helper.getLevel().getServer();
        var manager = server.getRecipeManager();
        var access = server.registryAccess();
        String map = MachineRecipeMaps.Laminator.internalName;
        var removal = MachineRecipeDocuments.removal(Map.of(
                "map", map, "item_outputs", List.of(Map.of("item", "gt6ce:cable_04_copper"))));
        var addition = MachineRecipeDocuments.addition(Map.of(
                "map", map,
                "item_inputs", List.of(Map.of("item", "gt6ce:wire_04_copper"),
                        Map.of("item", "gt6ce:plate_rubber", "count", 3)),
                "item_outputs", List.of(Map.of("item", "gt6ce:cable_04_copper")),
                "eu_per_tick", 16, "duration", 32));
        var addId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/cable_add");
        var removeId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/cable_remove");
        var batch = RecipeLookupCompat.MutableBatch.fromManager(manager);
        batch.add(addId, MachineDatapackRecipe.addition(addId, addition));
        batch.add(removeId, MachineDatapackRecipe.removal(removeId, removal));
        var working = CraftingRecipeCompat.newScratchRecipeManager(access);
        try {
            batch.replaceUnique(working);
            var overlay = MachineRecipeOverlay.apply(working, access);
            helper.assertTrue(!overlay.failed() && overlay.removed() > 0 && overlay.added() == 1,
                    "the cable's laminator route was replaced");
            assertAmount(helper, cable, "Copper", 2 * GTValues.U);
            assertAmount(helper, cable, "Rubber", 3 * GTValues.U);
        } finally {
            var restored = MachineRecipeOverlay.apply(manager, access);
            if (restored.failed()) throw new IllegalStateException("could not restore cable overlay");
            MachineRecipeOverlay.publishFurnace(manager, access);
            MaterialPublication.commit(MachineRecipeOverlay.lastPublication());
        }
        assertAmount(helper, cable, "Rubber", 2 * GTValues.U);
    }

    private static void assertFurnaceMarkers(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var manager = server.getRecipeManager();
        var access = server.registryAccess();
        var map = MachineRecipeMaps.Furnace;
        var removal = MachineRecipeDocuments.removal(Map.of(
                "map", map.internalName,
                "item_inputs", List.of(Map.of("item", "minecraft:red_sand")),
                "item_outputs", List.of(Map.of("item", "minecraft:glass"))));
        var addition = MachineRecipeDocuments.addition(Map.of(
                "map", map.internalName,
                "item_inputs", List.of(Map.of("item", "minecraft:red_sand")),
                "item_outputs", List.of(Map.of("item", "minecraft:gold_nugget")),
                "eu_per_tick", 16, "duration", 32));
        var addId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/furnace_add");
        var removeId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test/furnace_remove");
        var batch = RecipeLookupCompat.MutableBatch.fromManager(manager);
        batch.add(addId, MachineDatapackRecipe.addition(addId, addition));
        batch.add(removeId, MachineDatapackRecipe.removal(removeId, removal));
        var working = CraftingRecipeCompat.newScratchRecipeManager(access);
        helper.assertTrue(redSandOutputs(Items.GLASS) > 0, "the vanilla glass input is imported into the GT furnace");
        try {
            for (int pass = 0; pass < 2; pass++) {
                batch.replaceUnique(working);
                MachineRecipeOverlay.publishFurnace(working, access);
                helper.assertTrue(redSandOutputs(Items.GLASS) == 0, "the removal sees the imported vanilla glass row");
                helper.assertTrue(redSandOutputs(Items.GOLD_NUGGET) == 1, "one datapack replacement survives publication");
            }
        } finally {
            working.replaceRecipes(manager.getRecipes());
            MachineRecipeOverlay.publishFurnace(working, access);
        }
        helper.assertTrue(redSandOutputs(Items.GLASS) > 0, "the vanilla mirror returns without the marker");
        helper.assertTrue(redSandOutputs(Items.GOLD_NUGGET) == 0, "the old marker addition is gone");
    }

    private static long redSandOutputs(net.minecraft.world.item.Item output) {
        return MachineRecipeMaps.Furnace.recipeRows.stream().filter(row -> row.enabled && !row.fakeRecipe
                && row.itemInputs.length == 1 && row.itemInputs[0].is(Items.RED_SAND)
                && row.itemOutputs.length == 1 && row.itemOutputs[0].is(output)).count();
    }

    @GameTest(template = "test_empty", batch = "material_reload", timeoutTicks = 200)
    public static void preCommitDedupRemovesCoveredSourcesAndKeepsFirstId(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        var live = helper.getLevel().getRecipeManager();
        var liveCopy = CraftingRecipeCompat.newScratchRecipeManager(access);
        liveCopy.replaceRecipes(live.getRecipes());
        helper.assertTrue(
                RuntimeRecipeLifecycle.dedupRecipes(liveCopy, access) == 0,
                "published recipe table has no remaining covered source rows after pre-commit dedup");

        var scratch = CraftingRecipeCompat.newScratchRecipeManager(access);
        var sharedId = ResourceLocation.fromNamespaceAndPath("gt6ce", "test_precommit/first_wins");
        var coveredSourceId = ResourceLocation.fromNamespaceAndPath("gt6ce", "hand/pipe/test_precommit_covered");
        var canonicalId = ResourceLocation.fromNamespaceAndPath("gt6ce", "pipe_sizes/test_precommit_canonical");
        var stoneInput = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.STONE));
        var gravelInput = NonNullList.of(Ingredient.EMPTY, Ingredient.of(Items.GRAVEL));
        var batch = RecipeLookupCompat.MutableBatch.empty();
        batch.add(
                sharedId,
                RecipeLookupCompat.shapeless(
                        sharedId, "gt.test", CraftingBookCategory.MISC, new ItemStack(Items.IRON_INGOT), stoneInput));
        batch.add(
                sharedId,
                RecipeLookupCompat.shapeless(
                        sharedId, "gt.test", CraftingBookCategory.MISC, new ItemStack(Items.GOLD_INGOT), stoneInput));
        batch.add(
                coveredSourceId,
                RecipeLookupCompat.shapeless(
                        coveredSourceId,
                        "gt.test",
                        CraftingBookCategory.MISC,
                        new ItemStack(Items.COPPER_INGOT),
                        gravelInput));
        batch.add(
                canonicalId,
                RecipeLookupCompat.shapeless(
                        canonicalId,
                        "gt.test",
                        CraftingBookCategory.MISC,
                        new ItemStack(Items.COPPER_INGOT),
                        gravelInput));
        RuntimeRecipeLifecycle.replaceDeduped(scratch, batch, access);
        var winner = RecipeLookupCompat.byKey(scratch, sharedId);
        helper.assertTrue(
                winner != null && winner.getResultItem(access).is(Items.IRON_INGOT),
                "first entry wins duplicate ID before commit");
        helper.assertTrue(
                RecipeLookupCompat.byKey(scratch, coveredSourceId) == null,
                "covered hand/pipe source row removed before commit");
        helper.assertTrue(
                RecipeLookupCompat.byKey(scratch, canonicalId) != null,
                "canonical pipe_sizes row kept before commit");

        var disabledScratch = CraftingRecipeCompat.newScratchRecipeManager(access);
        RuntimeRecipeLifecycle.replaceDeduped(disabledScratch, batch, access, id -> !id.equals(canonicalId));
        helper.assertTrue(
                RecipeLookupCompat.byKey(disabledScratch, canonicalId) == null,
                "disabled canonical pipe_sizes row is filtered out");
        helper.assertTrue(
                RecipeLookupCompat.byKey(disabledScratch, coveredSourceId) != null,
                "fallback hand/pipe unpack row stays available when canonical pipe_sizes row is disabled");
        helper.succeed();
    }

    private static void assertAddonProcessTags(GameTestHelper helper) {
        var target = TagKey.create(Registries.ITEM,
                ResourceLocation.fromNamespaceAndPath("gt6ce_form_test", "alias_probe/target"));
        var reagentId = ResourceLocation.fromNamespaceAndPath("gt6ce_form_test", "alias_probe/reagent");
        var reagent = TagKey.create(Registries.FLUID, reagentId);
        var gold = GTMaterialRegistry.get("Gold");
        helper.assertTrue(GTItems.getStack(MaterialPrefix.crushedPurified, gold).is(target),
                "the addon namespace publishes the declared purified ore target");
        helper.assertFalse(GTItems.getStack(MaterialPrefix.crushedPurifiedTiny, gold).is(target),
                "the addon target tag excludes forms absent from the rule");
        helper.assertTrue(Fluids.LAVA.defaultFluidState().is(reagent),
                "the liquid reagent tag resolves the registered vanilla lava");
        helper.assertFalse(Fluids.FLOWING_LAVA.defaultFluidState().is(reagent),
                "the reagent tag uses the published lava registry identity");
        helper.assertTrue(!BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, reagentId))
                        .iterator().hasNext(),
                "a fluid-only reagent does not produce an item tag");
    }
}
