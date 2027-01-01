package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialComponent;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.ItemComposition;
import gregtech.engine.material.ItemCompositionSource;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.VanillaUnificationDefinitions;
import gregtech.engine.prefix.BlockMaterialPrefix;
import gregtech.engine.prefix.PrefixRegistry;
import gregtech.engine.recipe.MaterialUnitRecipe;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * GT6's generic shredder (recycling) rows: {@code Loader_Recipes_Handlers}.
 * <p>
 * GT6 loops over every prefix that is {@code RECYCLABLE}, declares no byproducts and is neither an ore,
 * ore-processing or dust-based form, a container, a cable, a wire or a pipe, and registers
 * "<em>1 item → its pulverized remains</em>" in the Shredder. The loop runs twice: the multiplier is 256
 * for materials that are not {@code MORTAR} grindable and 16 for the ones that are, so brittle materials
 * recycle cheaply. The port imports the prefix filter result through
 * {@code tools/extract_gt6_recyclable_prefixes.py} and
 * {@code MORTAR} flag through {@code tools/extract_gt6_workability.py}.
 * <p>
 * This is GT6's "recycle anything into dust" mechanic: a broken tool head, a spare gear or an old casing
 * either comes back as material or the player has to store it forever.
 */
public final class ShredderRecyclingRecipes {
    private static final String GENERIC_SOURCE = "recovery:shredder-generic";

    /** One registered recycling route, for tests and reports. */
    public record Entry(String input, Recipe recipe) {}

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final List<Entry> TAG_ENTRIES = new ArrayList<>();
    private static final Map<String, Integer> SKIP_REASONS = new java.util.TreeMap<>();
    private static final Map<MaterialUnitRecipe, Recipe> TAG_OWNED = new IdentityHashMap<>();
    private static boolean registered;

    private ShredderRecyclingRecipes() {}

    public static List<Entry> entries() {
        var entries = new ArrayList<Entry>(ENTRIES.size() + TAG_ENTRIES.size());
        entries.addAll(ENTRIES);
        entries.addAll(TAG_ENTRIES);
        return Collections.unmodifiableList(entries);
    }

    public static int register() {
        if (registered) throw new IllegalStateException("Shredder recycling recipes registered twice");
        registered = true;
        MachineRecipeMaps.Shredder.addDynamicRecipes(
                Long.MIN_VALUE, (items, fluids) -> ShredderRecovery.findDamaged(items));
        SKIP_REASONS.clear();
        for (var entry : sortedEntries()) {
            var composition = entry.getValue();
            if (isTagOwned(composition)) continue;
            if (entry.getKey() instanceof BlockItem) continue;
            publishStatic(prepare(entry.getKey(), composition));
        }
        for (var entry : gregtech.content.data.MaterialPrefixes.all().entrySet()) {
            if (!RecoveryFormCatalog.shredder(PrefixRegistry.sourceName(entry.getKey()))) continue;
            var blockPrefix = entry.getValue().getBlockDelegate();
            if (blockPrefix == null) continue;
            for (GTMaterial material : GTMaterialRegistry.allMaterials()) publishBlock(blockPrefix, material);
        }
        // The funnel packs native blocks even when a vanilla target owns the unified form.
        // Only those overlapping dust blocks need their own plan, not every blockDust.
        for (var target : VanillaUnificationDefinitions.blockTargets()) {
            if (target.blockPrefix().equals(BlockMaterialPrefix.blockDust.getName()))
                publishBlock(
                        BlockMaterialPrefix.blockDust,
                        GTMaterialRegistry.get(target.materialName()).resolve());
        }
        Mc.logger().info("Registered {} GT6 shredder recycling recipes (skipped: {})", ENTRIES.size(), SKIP_REASONS);
        return ENTRIES.size();
    }

    private static void publishBlock(BlockMaterialPrefix prefix, GTMaterial material) {
        if (material.has(MaterialProperty.ANTIMATTER)) return;
        var input = GTBlocks.getStack(prefix, material);
        if (!(input.getItem() instanceof BlockItem)) return;
        var data = ItemMaterialRegistry.base(input.getItem()).orElse(null);
        publishStatic(prepare(input, data, new RecyclableForm(null, PrefixRegistry.sourceName(prefix.getName()))));
    }

    /** Rebuilds only tag-derived rows; explicit startup rows stay in the captured recipe baseline. */
    public static int rebuildTagRows() {
        if (!registered || !ItemMaterialRegistry.tagInputReady()) return TAG_ENTRIES.size();
        var planned = new ArrayList<Planned>();
        for (var entry : sortedEntries()) {
            var composition = entry.getValue();
            if (isTagOwned(composition)) planned.add(prepare(entry.getKey(), composition));
        }
        clearTagRows();
        try {
            for (var candidate : planned) {
                if (candidate == null) continue;
                var published =
                        RecoveryRecipePublisher.publishFallback(MachineRecipeMaps.Shredder, candidate.rule(), true);
                if (published == null) {
                    skip("tag-existing-owner");
                    continue;
                }
                TAG_OWNED.put(candidate.rule(), published);
                TAG_ENTRIES.add(new Entry(candidate.name(), published));
            }
        } catch (RuntimeException | Error failure) {
            clearTagRows();
            throw failure;
        }
        return TAG_ENTRIES.size();
    }

    public static void clearTagRows() {
        for (var rule : List.copyOf(TAG_OWNED.keySet())) rule.remove();
        TAG_OWNED.clear();
        TAG_ENTRIES.clear();
    }

    public static Set<Recipe> owned() {
        return Set.copyOf(TAG_OWNED.values());
    }

    private static boolean allows(MaterialPrefix prefix) {
        return RecoveryFormCatalog.shredder(PrefixRegistry.sourceName(prefix.getName()));
    }

    /** Same container rule as the source listener; filled cell forms are not empty-shell recycling. */
    private static boolean containerForm(MaterialPrefix prefix) {
        return RecoveryFormCatalog.container(PrefixRegistry.sourceName(prefix.getName()));
    }

    private static List<Map.Entry<net.minecraft.world.item.Item, ItemComposition>> sortedEntries() {
        return ItemMaterialRegistry.entries().entrySet().stream()
                .sorted(Comparator.comparing(entry -> net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(entry.getKey())
                        .toString()))
                .toList();
    }

    private static boolean isTagOwned(ItemComposition composition) {
        return composition.sources().stream().anyMatch(source -> source.kind() == ItemCompositionSource.Kind.FORM_TAG);
    }

    private static void publishStatic(Planned candidate) {
        if (candidate == null) return;
        var published = RecoveryRecipePublisher.publishFallback(MachineRecipeMaps.Shredder, candidate.rule(), false);
        if (published == null) skip("existing-owner");
        else ENTRIES.add(new Entry(candidate.name(), published));
    }

    private static Planned prepare(Item item, ItemComposition data) {
        ItemStack input = new ItemStack(item);
        var form = recyclableForm(input, data);
        return form == null ? null : prepare(input, data, form);
    }

    private static Planned prepare(ItemStack input, ItemComposition data, RecyclableForm form) {
        if (input.isEmpty()) return null;
        if (data == null
                || ItemMaterialRegistry.recoveryRejection(input) != ItemMaterialRegistry.RecoveryRejection.ELIGIBLE) {
            skip("input");
            return null;
        }
        if (ItemMaterialForms.processingPrefix(input.getItem()) != form.prefix()
                || !data.material().isValid()) {
            skip("composition-override");
            return null;
        }
        GTMaterial material = data.material().resolve();
        long totalUnits;
        try {
            totalUnits = data.components().stream()
                    .mapToLong(MaterialComponent::amount)
                    .reduce(0, Math::addExact);
        } catch (ArithmeticException overflow) {
            skip("composition-overflow");
            return null;
        }
        if (totalUnits <= 0) {
            skip("empty-composition");
            return null;
        }
        var plan = MaterialRecoveryRules.planShredderStatic(data, MachineRecipeMaps.Shredder.itemOutputSlots);
        if (!plan.accepted()) {
            skip("plan-" + plan.rejection().name().toLowerCase(Locale.ROOT));
            return null;
        }
        var proof = new RecoveryInputProof(input.getItem(), data.components());
        var template = ShredderRecovery.scalable(input, plan, proof, true);
        if (template == null) {
            skip("output-binding-or-cycle");
            return null;
        }
        RecoveryRecipePublisher.generic(template.withSource(GENERIC_SOURCE), "shredder-recycling");
        var rule = new MaterialUnitRecipe(
                template,
                0,
                material,
                totalUnits,
                gregtech.api.addon.recipe.MaterialUnitIngredient.Rounding.WHOLE_OUTPUTS);
        // The source guard also gates viewer aliases and rechecks every slot of a resolved batch.
        rule.source(input, totalUnits, proof, 0, 0);
        return new Planned(form.name(), rule);
    }

    private static RecyclableForm recyclableForm(ItemStack input, ItemComposition data) {
        if (data == null || data.material() == null || data.material().has(MaterialProperty.ANTIMATTER)) return null;
        MaterialPrefix prefix = ItemMaterialForms.processingPrefix(input.getItem());
        if (prefix != null) {
            return allows(prefix)
                            && !(containerForm(prefix)
                                    && !"Empty".equals(data.material().resolve().getName()))
                    ? new RecyclableForm(prefix, prefix.getName())
                    : null;
        }
        var block = ItemMaterialForms.nativeBlockForm(input.getItem());
        if (block != null && RecoveryFormCatalog.shredder(block.name())) return new RecyclableForm(null, block.name());
        return null;
    }

    private static void skip(String reason) {
        SKIP_REASONS.merge(reason, 1, Integer::sum);
    }

    private record RecyclableForm(MaterialPrefix prefix, String name) {}

    private record Planned(String name, MaterialUnitRecipe rule) {}
}
