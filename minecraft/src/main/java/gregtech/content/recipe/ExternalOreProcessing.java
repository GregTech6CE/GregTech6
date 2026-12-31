package gregtech.content.recipe;

import com.mojang.logging.LogUtils;
import gregtech.api.material.*;
import gregtech.bridge.recipe.RecipeLookupCompat;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.material.ExternalMaterialForms;
import gregtech.engine.material.*;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeBuilder;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeManager;

/** Tag-bound source prefix handlers. GT registers metadata for these forms, never new owned items. */
public final class ExternalOreProcessing {
    private ExternalOreProcessing() {}

    private static final Map<RecipeMap, Set<Recipe>> OWNED = new IdentityHashMap<>();

    /** Rows this adapter currently owns. The datapack overlay excludes them from its baseline. */
    public static synchronized Set<Recipe> owned() {
        var all = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
        for (var rows : OWNED.values()) all.addAll(rows);
        return all;
    }
    /** Distinct from ore-prefix compositions so callers can tell tag-derived ingots, dusts and rods apart. */
    public static final String TAGGED_COMPOSITION_SOURCE = "GT6 common form tags";

    private static volatile int publishedCompositions;
    private static volatile int oreCompositions;
    private static volatile int taggedCompositions;
    private static volatile int ambiguousTaggedItems;
    private static volatile long boundTagGeneration = Long.MIN_VALUE;

    private static volatile Map<Item, FurnaceSmeltingRecipes.CookingData> cooking = Map.of();

    public static int taggedCompositions() {
        return taggedCompositions;
    }

    public static int ambiguousTaggedItems() {
        return ambiguousTaggedItems;
    }

    public static Optional<FurnaceSmeltingRecipes.CookingData> cooking(Item item) {
        return Optional.ofNullable(cooking.get(item));
    }

    /** Remove only this adapter's exact rows; other mods' processing rows remain registered. */
    static synchronized void clearOwnedRows() {
        OWNED.forEach(RecipeMap::removeAll);
        OWNED.clear();
        publishedCompositions = 0;
        oreCompositions = 0;
        cooking = Map.of();
        taggedCompositions = 0;
        ambiguousTaggedItems = 0;
        boundTagGeneration = Long.MIN_VALUE;
    }

    /** Resets tag-binding generation metadata when a publication rolls back before overlay apply. */
    static synchronized void resetTagBinding() {
        publishedCompositions = 0;
        oreCompositions = 0;
        taggedCompositions = 0;
        ambiguousTaggedItems = 0;
        boundTagGeneration = Long.MIN_VALUE;
    }

    /**
     * Binds tag-derived material compositions and refreshes {@link ItemMaterialForms#aliases()} for
     * the current tag generation. Idempotent within one tag generation so crafting recipe
     * publication and machine recipe overlay share the exact same alias snapshot.
     */
    public static synchronized void bindTagForms() {
        bindTagForms(null, null);
    }

    static synchronized void bindTagForms(RecipeManager manager, RegistryAccess access) {
        var state = ItemMaterialRegistry.compositionState();
        if (state.tagInputReady() && boundTagGeneration == state.tagGeneration()) return;
        var forms = ItemMaterialForms.nativeAliases();
        var materialData = new IdentityHashMap<Item, List<ItemComposition>>();
        for (var prefix : ExternalMaterialForms.COMPOSITION_FORMS)
            for (var entry : forms.entrySet()) {
                if (!entry.getKey().prefix().equals(prefix.getName())) continue;
                var material = GTMaterialRegistry.get(entry.getKey().material()).resolve();
                if (!material.isValid()) continue;
                var source = new ItemCompositionSource(
                        ItemCompositionSource.Kind.FORM_TAG,
                        "gt6ce:external-ore-prefix/" + prefix.getName() + "/" + material.getName(),
                        "GT6 OP external ore-prefix tags",
                        "",
                        "");
                for (var item : entry.getValue())
                    materialData
                            .computeIfAbsent(item, ignored -> new ArrayList<>())
                            .add(new ItemComposition(
                                    prefix,
                                    List.of(MaterialComponent.of(material, prefix.getMaterialWeight())),
                                    material,
                                    List.of(source)));
            }
        oreCompositions = materialData.size();
        taggedCompositions = bindTaggedForms(materialData, manager, access);
        ItemMaterialRegistry.publishTagCandidates(materialData);
        publishedCompositions = materialData.size();
        ItemMaterialForms.refreshTaggedAliases();
        boundTagGeneration = ItemMaterialRegistry.compositionState().tagGeneration();
    }

    public static synchronized int rebuild() {
        OWNED.forEach(RecipeMap::removeAll);
        OWNED.clear();
        cooking = Map.of();
        bindTagForms();
        var forms = ItemMaterialForms.aliases();
        int added = 0;
        for (var route : ExternalOreProcessingRules.ROUTES) {
            var map = map(route.map());
            for (var entry : forms.entrySet()) {
                if (!entry.getKey().prefix().equals(route.input().getName())) continue;
                var material = GTMaterialRegistry.get(entry.getKey().material()).resolve();
                if (!material.isValid()) continue;
                var output = output(route.output(), material, route.count());
                for (var item : entry.getValue()) {
                    if (!ExternalOreProcessingRules.allows(material) || output.isEmpty()) continue;
                    // Prefix handlers disable optimizing; costs use the larger input/output unit amount.
                    var recipe = publishRoute(
                            map,
                            new Recipe(
                                    new ItemStack[] {new ItemStack(item)},
                                    new ItemStack[] {output.copy()},
                                    null,
                                    null,
                                    null,
                                    route.duration(material.getToolQuality()),
                                    16,
                                    0));
                    if (recipe != null) {
                        OWNED.computeIfAbsent(map, unused -> Collections.newSetFromMap(new IdentityHashMap<>()))
                                .add(recipe);
                        added++;
                    }
                }
            }
        }
        for (var route : ExternalOreProcessingRules.GRINDING) {
            var map = map(route.map());
            for (var entry : forms.entrySet()) {
                if (!entry.getKey().prefix().equals(route.input().getName())) continue;
                var material = GTMaterialRegistry.get(entry.getKey().material()).resolve();
                if (!route.allows(material)) continue;
                var target = route.outputMaterial(material);
                var dust = route.pulverizedRemains()
                        ? MortarGrindingRecipes.pulverizeAll(
                                material, route.input().getMaterialWeight())
                        : java.util.List.of(output(MaterialPrefix.dust, target, route.dustCount()));
                var fines =
                        route.fines() ? output(MaterialPrefix.dustTiny, target, route.fineCount()) : ItemStack.EMPTY;
                if (dust.isEmpty() || (route.fines() && fines.isEmpty())) continue;
                for (var item : entry.getValue()) {
                    var outputRows = new ArrayList<ItemStack>(dust.size() + (fines.isEmpty() ? 0 : 1));
                    for (var dustStack : dust) outputRows.add(dustStack.copy());
                    if (!fines.isEmpty()) outputRows.add(fines.copy());
                    var outputs = outputRows.toArray(ItemStack[]::new);
                    var recipe = publishRoute(
                            map,
                            new Recipe(
                                    route.requiresEmptySlot()
                                            ? new ItemStack[] {new ItemStack(item), ItemStack.EMPTY}
                                            : new ItemStack[] {new ItemStack(item)},
                                    outputs,
                                    null,
                                    null,
                                    null,
                                    route.duration(material),
                                    16,
                                    0));
                    if (recipe != null) {
                        OWNED.computeIfAbsent(map, unused -> Collections.newSetFromMap(new IdentityHashMap<>()))
                                .add(recipe);
                        added++;
                    }
                }
            }
        }
        var cookingData = new IdentityHashMap<Item, FurnaceSmeltingRecipes.CookingData>();
        for (var row : FurnaceSmeltingRules.EXTERNAL)
            for (var entry : forms.entrySet()) {
                if (!entry.getKey().prefix().equals(row.input().getName())) continue;
                var material = GTMaterialRegistry.get(entry.getKey().material()).resolve();
                if (!FurnaceSmeltingRules.allows(material)) continue;
                var target = material.getTargetSmeltingMaterial();
                if (target == null || !target.isValid()) continue;
                long amount = FurnaceSmeltingRules.amount(row.amount(), material.getTargetSmeltingAmount());
                var output = gregtech.util.OM.ingot(target, amount);
                if (output.isEmpty()) continue;
                for (var item : entry.getValue()) {
                    var map = MachineRecipeMaps.Furnace;
                    var recipe = map.register(RecipeBuilder.of(16, 16)
                            .optimize(true)
                            .itemInputs(new ItemStack(item))
                            .itemOutputs(MachineRecipeMaps.neverFurnaceOutput(output.copy())));
                    if (recipe == null) continue;
                    OWNED.computeIfAbsent(map, unused -> Collections.newSetFromMap(new IdentityHashMap<>()))
                            .add(recipe);
                    cookingData.put(
                            item,
                            new FurnaceSmeltingRecipes.CookingData(
                                    row.experience()
                                            ? FurnaceSmeltingRules.experience(amount, material.getToolQuality())
                                            : 0,
                                    MaterialInfoRegistry.hasProcessingFlag(material, MaterialProcessingFlag.FOOD)));
                    added++;
                }
            }
        cooking = Collections.unmodifiableMap(cookingData);
        for (var prefix : ExternalOreProcessingRules.CRUCIBLE_FORMS)
            for (var entry : forms.entrySet()) {
                if (!entry.getKey().prefix().equals(prefix.getName())) continue;
                var material = GTMaterialRegistry.get(entry.getKey().material()).resolve();
                var preview = gregtech.engine.machine.crucible.CrucibleInputRules.smeltingPreview(material, prefix);
                if (preview == null) continue;
                var output = gregtech.util.OM.ingotOrDust(preview.material(), preview.amount());
                if (output.isEmpty()) continue;
                for (var item : entry.getValue()) {
                    var map = MachineRecipeMaps.CrucibleSmelting;
                    var recipe = map.register(
                            RecipeBuilder.of(0, 0)
                                    .itemInputs(new ItemStack(item))
                                    .itemOutputs(output.copy())
                                    .specialValue(preview.temperatureK()),
                            RecipeMap.Registration.DISPLAY);
                    if (recipe == null) continue;
                    OWNED.computeIfAbsent(map, unused -> Collections.newSetFromMap(new IdentityHashMap<>()))
                            .add(recipe);
                    added++;
                }
            }
        LogUtils.getLogger()
                .info(
                        "[gregtech] Bound {} external ore processing rows and {} material compositions from loaded tags ({} native prefix, {} tagged form); skipped {} ambiguous tagged items",
                        added,
                        publishedCompositions,
                        oreCompositions,
                        taggedCompositions,
                        ambiguousTaggedItems);
        return added;
    }

    /** Resolve every imported form together so aliases merge and conflicting tags are diagnosed once. */
    private static int bindTaggedForms(
            Map<Item, List<ItemComposition>> materialData, RecipeManager manager, RegistryAccess access) {
        var allowed = new HashSet<String>();
        allowed.add(ExternalMaterialForms.TAGGED_ORE_FORM);
        for (var prefix : ExternalMaterialForms.COMPOSITION_FORMS) allowed.add(prefix.getName());
        for (var prefix : ExternalMaterialForms.TAGGED_MATERIAL_FORMS) allowed.add(prefix.getName());
        int added = 0;
        int ambiguous = 0;
        var storageBlocks = new IdentityHashMap<Item, GTMaterial>();
        for (var item : BuiltInRegistries.ITEM) {
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (id == null || item == Items.AIR) continue;
            String namespace = id.getNamespace();
            if (namespace.equals("minecraft") || namespace.equals("gt6ce")) continue;
            if (ItemMaterialRegistry.declared(item).isPresent() || materialData.containsKey(item)) continue;
            var candidates = new ArrayList<ItemCompositionCandidate>();
            var stack = new ItemStack(item);
            for (var form : ItemMaterialForms.taggedForms(stack)) {
                if (!allowed.contains(form.prefix())) continue;
                var material = GTMaterialRegistry.get(form.material()).resolve();
                if (!material.isValid()) continue;
                var sourceId = "gt6ce:external-tag/" + id + "/" + form.prefix() + "/" + material.getName();
                var source = new ItemCompositionSource(
                        ItemCompositionSource.Kind.FORM_TAG, sourceId, TAGGED_COMPOSITION_SOURCE, "", "");
                if (ExternalMaterialForms.TAGGED_ORE_FORM.equals(form.prefix())) {
                    if (BlockMaterialPrefix.ore == null) continue;
                    candidates.add(new ItemCompositionCandidate(
                            new ItemComposition(
                                    null,
                                    List.of(MaterialComponent.of(
                                            material, BlockMaterialPrefix.ore.getMaterialWeight())),
                                    material,
                                    List.of(source)),
                            null));
                    continue;
                }
                var prefix = gregtech.engine.prefix.PrefixRegistry.byName(form.prefix());
                if (prefix == null || !prefix.isValidFor(material)) continue;
                candidates.add(new ItemCompositionCandidate(
                        new ItemComposition(
                                prefix,
                                List.of(MaterialComponent.of(material, prefix.getMaterialWeight())),
                                material,
                                List.of(source)),
                        null));
            }
            var seenSpecialTags = new HashSet<String>();
            GTMaterial storage = null;
            for (var tag : stack.getTags().map(itemTag -> itemTag.location()).toList()) {
                String tagNamespace = tag.getNamespace(), path = tag.getPath();
                if (!Set.of("forge", "c").contains(tagNamespace)) continue;
                int slash = path.lastIndexOf('/');
                if (slash < 0) continue;
                String group = path.substring(0, slash);
                if (!group.equals(ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP)
                        && !group.equals(ExternalMaterialForms.TAGGED_CABLE_GROUP)) continue;
                String materialName = ItemMaterialForms.tagMaterial(tag);
                if (materialName == null || !seenSpecialTags.add(group + "/" + materialName)) continue;
                var material = GTMaterialRegistry.get(materialName).resolve();
                if (!material.isValid()) continue;
                if (group.equals(ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP)) {
                    storage = storage == null ? material : MaterialSentinels.INVALID;
                    continue;
                }
                candidates.add(new ItemCompositionCandidate(unprefixed(item, group, material, GTValues.U / 2), null));
            }
            if (storage != null) {
                if (storage.isValid() && candidates.isEmpty()) storageBlocks.put(item, storage);
                else {
                    ambiguous++;
                    LogUtils.getLogger().warn("[gregtech] Ignoring ambiguous external storage block tags for {}", id);
                }
                continue;
            }
            if (candidates.isEmpty()) continue;
            ItemComposition resolved;
            try {
                resolved = ItemCompositionResolver.resolve(Map.of(item, candidates))
                        .get(item);
            } catch (IllegalStateException conflict) {
                ambiguous++;
                LogUtils.getLogger()
                        .warn(
                                "[gregtech] Ignoring ambiguous external material tags for {}: {}",
                                id,
                                conflict.getMessage());
                continue;
            }
            if (resolved == null) continue;
            materialData.computeIfAbsent(item, ignored -> new ArrayList<>()).add(resolved);
            added++;
        }
        // A block can be registered before its ingots or gems. Resolve against this generation's
        // complete set of unit forms, before publishing any of the new tags.
        if (manager != null && !storageBlocks.isEmpty()) {
            var units = ExternalStorageBlocks.units(
                    RecipeLookupCompat.craftingRecipes(manager), access, storageBlocks, materialData);
            units.forEach((item, count) -> materialData.put(
                    item,
                    List.of(unprefixed(
                            item,
                            ExternalMaterialForms.TAGGED_STORAGE_BLOCK_GROUP,
                            storageBlocks.get(item),
                            count * GTValues.U))));
            added += units.size();
        }
        ambiguousTaggedItems = ambiguous;
        return added;
    }

    private static ItemComposition unprefixed(Item item, String group, GTMaterial material, long amount) {
        var sourceId =
                "gt6ce:external-tag/" + BuiltInRegistries.ITEM.getKey(item) + "/" + group + "/" + material.getName();
        var source = new ItemCompositionSource(
                ItemCompositionSource.Kind.FORM_TAG, sourceId, TAGGED_COMPOSITION_SOURCE, "", "");
        return new ItemComposition(null, List.of(MaterialComponent.of(material, amount)), material, List.of(source));
    }

    private static RecipeMap map(String name) {
        return switch (name) {
            case "Crusher" -> MachineRecipeMaps.Crusher;
            case "Sifting" -> MachineRecipeMaps.Sifting;
            case "Shredder" -> MachineRecipeMaps.Shredder;
            case "Anvil" -> MachineRecipeMaps.Anvil;
            case "Mortar" -> MachineRecipeMaps.Mortar;
            default -> throw new IllegalArgumentException("Unknown source external ore map " + name);
        };
    }

    private static Recipe publishRoute(RecipeMap map, Recipe recipe) {
        if (map != MachineRecipeMaps.Shredder && map != MachineRecipeMaps.Anvil) return map.addRecipe(recipe);
        return RecoveryRecipePublisher.publishIsolated(
                map, RecoveryRecipePublisher.explicit(recipe, "external-ore/dynamic"));
    }

    private static ItemStack output(MaterialPrefix prefix, GTMaterial material, int count) {
        var output = gregtech.content.registry.GTItems.getStack(prefix, material, count);
        return output.isEmpty() ? ItemMaterialForms.stack(prefix.getName(), material, count) : output;
    }
}
