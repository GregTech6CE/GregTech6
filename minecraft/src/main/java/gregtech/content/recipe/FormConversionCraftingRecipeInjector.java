package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.mod.GregTechIdentity;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.NonNullList;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;

/**
 * Runtime injector for crafting-grid material form conversions and fluid-pipe unpacking.
 *
 * <p>Per-material {@code form_conversion/*} rows are served dynamically by a single
 * {@link FormConversionCraftingRecipe} backed by {@link FormConversionRules}, avoiding tens of
 * thousands of static {@code RecipeManager} entries while keeping plain-recipe replacement and
 * fluid-pipe unpacking intact.</p>
 */
public final class FormConversionCraftingRecipeInjector {
    private static final List<String> REGISTERED = new ArrayList<>();

    /** Identifies plain crafting recipes replaced by GT's ordered material-form conversions on load. */
    public static boolean disallowsPlainRecipe(
            ResourceLocation id,
            net.minecraft.world.item.crafting.CraftingRecipe recipe,
            net.minecraft.core.RegistryAccess access) {
        return CraftingMaterialForms.replaces(
                recipe,
                access,
                id != null && id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE));
    }

    public static boolean disallowsPlainRecipe(
            net.minecraft.world.item.crafting.CraftingRecipe recipe, net.minecraft.core.RegistryAccess access) {
        return CraftingMaterialForms.replaces(recipe, access);
    }

    private FormConversionCraftingRecipeInjector() {}

    /** Recipe ids registered by the last server start, for diagnostics and tests. */
    public static synchronized List<String> registeredIds() {
        return List.copyOf(REGISTERED);
    }

    static synchronized Set<String> snapshotRegistered() {
        return new HashSet<>(REGISTERED);
    }

    static synchronized void removeRegisteredWithPrefix(String prefix) {
        REGISTERED.removeIf(id -> id.startsWith(prefix));
    }

    static synchronized void recordRegistered(String id) {
        REGISTERED.add(id);
    }

    static synchronized void apply(RuntimeRecipeBatch batch, net.minecraft.core.RegistryAccess access) {
        var previousGenerated = snapshotRegistered();
        int removedPlain = batch.removeIf(
                (id, recipe) -> recipe instanceof net.minecraft.world.item.crafting.CraftingRecipe crafting
                        && !ConfiguredRecipeRules.keepVanillaStorageBlockRecipe(id)
                        && disallowsPlainRecipe(id, crafting, access));
        // Regenerate only the rows this injector owns; other GT rows and datapack overrides must survive.
        int rebound = batch.removeIf((id, recipe) -> previousGenerated.contains(id.toString())
                || (id.equals(FormConversionRules.RECIPE_ID) && recipe instanceof FormConversionCraftingRecipe)
                || (id.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                        && id.getPath().startsWith("form_conversion/")
                        && recipe instanceof ToolShapelessRecipe));
        var sink = batch.sink();
        add(sink);
        Mc.logger()
                .info(
                        "[gregtech] Replaced {} plain source-equivalent crafting rows; generated {} tag-bound conversions ({} prior rows)",
                        removedPlain,
                        sink.writtenCount(),
                        rebound);
    }

    /**
     * Removes source rows that duplicate a generated row with the same result and first ingredient
     * of every slot. Only the known source families are considered; unrelated recipes stay untouched.
     */
    static int dedupGenerated(
            List<?> recipes,
            net.minecraft.core.RegistryAccess access,
            java.util.function.Function<Object, ResourceLocation> idOf,
            java.util.function.Function<Object, Recipe<?>> valueOf) {
        var targets = new java.util.HashSet<net.minecraft.world.item.Item>();
        for (var entry : recipes) {
            if (!isDedupSource(idOf.apply(entry))) continue;
            if (!(valueOf.apply(entry) instanceof net.minecraft.world.item.crafting.CraftingRecipe crafting)) continue;
            var result = crafting.getResultItem(access);
            if (!result.isEmpty()) targets.add(result.getItem());
        }
        if (targets.isEmpty()) return 0;
        var groups = new java.util.HashMap<String, java.util.List<Object>>();
        for (var entry : recipes) {
            var id = idOf.apply(entry);
            if (!isDedupSource(id) && !isCanonicalSource(id)) continue;
            if (!(valueOf.apply(entry) instanceof net.minecraft.world.item.crafting.CraftingRecipe crafting)) continue;
            var result = crafting.getResultItem(access);
            if (result.isEmpty() || !targets.contains(result.getItem())) continue;
            var key = new StringBuilder();
            key.append(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(result.getItem()))
                    .append('x')
                    .append(result.getCount())
                    .append('|');
            if (crafting instanceof net.minecraft.world.item.crafting.ShapedRecipe shaped)
                key.append("shape:")
                        .append(shaped.getWidth())
                        .append('x')
                        .append(shaped.getHeight())
                        .append('|');
            for (var ingredient : crafting.getIngredients()) {
                var items = ingredient.getItems();
                key.append(
                        items.length == 0
                                ? "[]"
                                : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(items[0].getItem()));
                key.append('/');
            }
            groups.computeIfAbsent(key.toString(), unused -> new ArrayList<>()).add(entry);
        }
        var remove = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<Object, Boolean>());
        for (var group : groups.values()) {
            if (group.size() < 2) continue;
            if (group.stream().noneMatch(entry -> isCanonicalSource(idOf.apply(entry)))) continue;
            for (var entry : group) if (isDedupSource(idOf.apply(entry))) remove.add(entry);
        }
        if (remove.isEmpty()) return 0;
        recipes.removeIf(remove::contains);
        return remove.size();
    }

    private static boolean isDedupSource(ResourceLocation id) {
        if (!id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return false;
        String path = id.getPath();
        return path.startsWith("axial/")
                || path.startsWith("hand/pipe/")
                || path.startsWith("machines/basic/massfab_")
                || path.startsWith("machines/multiblock/");
    }

    private static boolean isCanonicalSource(ResourceLocation id) {
        if (!id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return false;
        String path = id.getPath();
        return path.startsWith("pipe_sizes/") || path.startsWith("matter/") || path.startsWith("fusion/");
    }

    public static synchronized void add(GeneratedCraftingSink sink) {
        REGISTERED.clear();
        sink.custom(
                FormConversionRules.RECIPE_ID,
                new FormConversionCraftingRecipe(FormConversionRules.RECIPE_ID, CraftingBookCategory.MISC));
        REGISTERED.add(FormConversionRules.RECIPE_ID.toString());

        int pipeSizes = registerPipeSizes(sink);
        if (!REGISTERED.isEmpty() || pipeSizes > 0) sink.commit();
        Mc.logger()
                .info(
                        "Registered dynamic crafting-grid material form conversion ({}) and {} pipe-size recipes",
                        FormConversionRules.RECIPE_ID,
                        pipeSizes);
    }

    /**
     * GT6 {@code MultiTileEntityPipeFluid}: the crafting grid takes a quadruple fluid pipe
     * apart into four medium ones and a nonuple one into nine small ones (the build-up direction is the
     * Boxinator's job, {@code Loader_Recipes_Handlers}).
     */
    private static int registerPipeSizes(GeneratedCraftingSink sink) {
        java.util.Map<String, java.util.Map<gregtech.engine.machine.PipeSpec.PipeSize, net.minecraft.world.item.Item>>
                families = new java.util.LinkedHashMap<>();
        for (var holder : gregtech.content.registry.GTFluidPipes.all()) {
            if (!holder.isBound()) continue;
            var spec = holder.get().spec();
            families.computeIfAbsent(
                            spec.material().getName(),
                            ignored -> new java.util.EnumMap<>(gregtech.engine.machine.PipeSpec.PipeSize.class))
                    .put(spec.size(), holder.get().asItem());
        }
        int added = 0;
        for (var family : families.entrySet()) {
            added += pipe(
                    sink,
                    family,
                    gregtech.engine.machine.PipeSpec.PipeSize.QUADRUPLE,
                    gregtech.engine.machine.PipeSpec.PipeSize.MEDIUM,
                    4);
            added += pipe(
                    sink,
                    family,
                    gregtech.engine.machine.PipeSpec.PipeSize.NONUPLE,
                    gregtech.engine.machine.PipeSpec.PipeSize.SMALL,
                    9);
        }
        return added;
    }

    private static int pipe(
            GeneratedCraftingSink sink,
            java.util.Map.Entry<
                            String,
                            java.util.Map<gregtech.engine.machine.PipeSpec.PipeSize, net.minecraft.world.item.Item>>
                    family,
            gregtech.engine.machine.PipeSpec.PipeSize from,
            gregtech.engine.machine.PipeSpec.PipeSize to,
            int count) {
        var big = family.getValue().get(from);
        var small = family.getValue().get(to);
        if (big == null || small == null) return 0;
        return pipeRecipe(
                sink,
                new ItemStack(big),
                new ItemStack(small, count),
                "pipe_sizes/" + sanitize(family.getKey()) + "_" + from.name().toLowerCase() + "_to_" + count + "x_"
                        + to.name().toLowerCase());
    }

    private static int pipeRecipe(GeneratedCraftingSink sink, ItemStack input, ItemStack output, String path) {
        NonNullList<Ingredient> ingredients = NonNullList.withSize(input.getCount(), Ingredient.of(input));
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, path);
        ItemStack result = MaterialUnification.canonicalOutput(output.copy());
        sink.toolShapeless(
                id, "gt.pipe_sizes", CraftingBookCategory.MISC, result, ingredients, FormConversionSelector.NONE);
        REGISTERED.add(id.toString());
        return 1;
    }

    private static String sanitize(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(lower.length());
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            builder.append(c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' ? c : '_');
        }
        return builder.toString();
    }
}
