package gregtech.content.recipe;

import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormBindings;
import gregtech.api.material.process.MaterialProcessKey;
import gregtech.api.material.process.SpecialProcessMethod;
import gregtech.api.material.process.SpecialProcessValue;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.material.MaterialViews;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;

/** Generic producer for declarative special-process targets and reagents. */
public final class SharedSpecialProcessRows {
    private static final Set<Recipe> OWNED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static boolean initialized;

    private SharedSpecialProcessRows() {}

    public static void initialize() {
        initialized = true;
    }

    public static void clear() {
        OWNED.forEach(recipe -> RecipeMap.RECIPE_MAP_LIST.forEach(map -> {
            map.unlink(recipe);
        }));
        OWNED.clear();
    }

    public static Set<Recipe> owned() {
        var result = Collections.newSetFromMap(new IdentityHashMap<Recipe, Boolean>());
        result.addAll(OWNED);
        return Collections.unmodifiableSet(result);
    }

    public static void rebuild() {
        if (!initialized) return;
        clear();
        var catalog = MaterialViews.catalog();
        var methods = methodRules(catalog);
        var resolver = new Resolver();
        var omitted = new LinkedHashMap<String, Integer>();
        for (var methodRules : methods) {
            var method = methodRules.method();
            RecipeMap map = RecipeMap.RECIPE_MAP_LIST.stream()
                    .filter(candidate -> candidate.internalName.equals(method.recipeMap()))
                    .findFirst()
                    .orElse(null);
            if (map == null) {
                com.mojang.logging.LogUtils.getLogger()
                        .warn(
                                "[gregtech] Skipping special process {} with unknown recipe map {}",
                                method.process().id(),
                                method.recipeMap());
                continue;
            }
            if (methodRules.reagents().isEmpty()) {
                if (!methodRules.targets().isEmpty())
                    com.mojang.logging.LogUtils.getLogger()
                            .warn(
                                    "[gregtech] Skipping special process {}: {} targets have no declared reagents",
                                    method.process().id(),
                                    methodRules.targets().size());
                continue;
            }
            for (var target : methodRules.targets()) {
                for (var inputEntry : target.inputCounts().entrySet().stream()
                        .sorted(Map.Entry.comparingByKey(Comparator.comparing(FormKey::name)))
                        .toList()) {
                    for (var reagent : methodRules.reagents()) {
                        var built = build(
                                target.material(),
                                inputEntry.getKey(),
                                inputEntry.getValue(),
                                target.plan(),
                                reagent,
                                resolver);
                        if (built.recipe() == null) {
                            omitted.merge(built.reason(), 1, Integer::sum);
                            com.mojang.logging.LogUtils.getLogger()
                                    .debug(
                                            "[gregtech] Omitted special process {} for {}/{} with {}: {}",
                                            method.process().id(),
                                            target.material().name(),
                                            inputEntry.getKey().name(),
                                            reagent.material().name(),
                                            built.reason());
                            continue;
                        }
                        Recipe accepted = map.addRecipe(built.recipe());
                        if (accepted != null) {
                            OWNED.add(accepted);
                        } else {
                            omitted.merge("recipe-rejected", 1, Integer::sum);
                        }
                    }
                }
            }
        }
        if (!omitted.isEmpty())
            com.mojang.logging.LogUtils.getLogger()
                    .warn("[gregtech] Omitted special-process rows by reason: {}", omitted);
    }

    record BuildResult(Recipe recipe, String reason) {}

    static BuildResult build(
            MaterialKey target,
            FormKey inputForm,
            int inputCount,
            SpecialProcessValue.Target plan,
            ReagentSelector reagent,
            Resolver resolver) {
        ItemStack input = resolver.item(target, inputForm, inputCount);
        if (input.isEmpty()) return new BuildResult(null, "input-form");
        var itemInputs = new ArrayList<ItemStack>();
        itemInputs.add(input);
        var fluidInputs = new ArrayList<FluidAmount>();
        if (!addReagent(reagent, plan.reagentAmount(), itemInputs, fluidInputs, resolver))
            return new BuildResult(null, "reagent");

        var itemOutputs = new ArrayList<ItemStack>();
        var chances = new ArrayList<Long>();
        for (var output : plan.itemOutputs()) {
            ItemStack stack = firstItem(output, resolver);
            if (stack.isEmpty()) return new BuildResult(null, "item-output");
            itemOutputs.add(stack);
            chances.add((long) output.chance());
        }
        var fluidOutputs = new ArrayList<FluidAmount>();
        for (var output : plan.fluidOutputs()) {
            FluidAmount stack = firstFluid(output, resolver);
            if (stack.isEmpty()) return new BuildResult(null, "fluid-output");
            fluidOutputs.add(stack);
        }
        if (itemOutputs.isEmpty() && fluidOutputs.isEmpty()) return new BuildResult(null, "empty-outputs");
        return new BuildResult(
                new Recipe(
                        itemInputs.toArray(ItemStack[]::new),
                        itemOutputs.toArray(ItemStack[]::new),
                        chances.stream().mapToLong(Long::longValue).toArray(),
                        fluidInputs.toArray(FluidAmount[]::new),
                        fluidOutputs.toArray(FluidAmount[]::new),
                        plan.duration(),
                        plan.euPerTick(),
                        0),
                null);
    }

    private static boolean addReagent(
            ReagentSelector reagent,
            long amount,
            List<ItemStack> itemInputs,
            List<FluidAmount> fluidInputs,
            Resolver resolver) {
        var forms = SpecialProcessForms.reagentForms(resolver.bindings.find(reagent.material()), reagent.forms());
        for (var form : forms) {
            if (SpecialProcessForms.isFluid(form)) {
                FluidAmount fluid = resolver.fluid(reagent.material(), form, amount);
                if (!fluid.isEmpty()) {
                    fluidInputs.add(fluid);
                    return true;
                }
            } else {
                if (amount > Integer.MAX_VALUE) continue;
                ItemStack stack = resolver.item(reagent.material(), form, Math.toIntExact(amount));
                if (!stack.isEmpty() && amount <= stack.getMaxStackSize()) {
                    itemInputs.add(stack);
                    return true;
                }
            }
        }
        return false;
    }

    private static ItemStack firstItem(SpecialProcessValue.ItemOutput output, Resolver resolver) {
        for (var candidate : output.forms()) {
            ItemStack stack = resolver.item(output.material(), candidate.form(), candidate.count());
            if (!stack.isEmpty()) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static FluidAmount firstFluid(SpecialProcessValue.FluidOutput output, Resolver resolver) {
        for (var phase : output.phases()) {
            FluidAmount stack = resolver.fluid(output.material(), phase, output.millibuckets());
            if (!stack.isEmpty()) return stack;
        }
        return FluidAmount.EMPTY;
    }

    private record TargetSelector(
            MaterialKey material, Map<FormKey, Integer> inputCounts, SpecialProcessValue.Target plan) {}

    record ReagentSelector(MaterialKey material, Set<FormKey> forms) {}

    private record MethodRules(
            SpecialProcessMethod method, List<TargetSelector> targets, List<ReagentSelector> reagents) {}

    private static List<MethodRules> methodRules(gregtech.api.material.MaterialCatalog catalog) {
        var targets = new LinkedHashMap<MaterialProcessKey<?>, List<TargetSelector>>();
        var reagents = new LinkedHashMap<MaterialProcessKey<?>, List<ReagentSelector>>();
        for (var material : catalog.materials()) {
            for (var key : material.processKeys()) {
                for (var rule : material.processes(key)) {
                    if (rule.value() instanceof SpecialProcessValue.Target plan) {
                        targets.computeIfAbsent(key, ignored -> new ArrayList<>())
                                .add(new TargetSelector(material.key(), plan.inputCounts(), plan));
                    } else if (rule.value() instanceof SpecialProcessValue.Reagent) {
                        reagents.computeIfAbsent(key, ignored -> new ArrayList<>())
                                .add(new ReagentSelector(material.key(), rule.forms()));
                    }
                }
            }
        }
        return catalog.specialProcesses().stream()
                .map(method -> new MethodRules(
                        method,
                        List.copyOf(targets.getOrDefault(method.process(), List.of())),
                        List.copyOf(reagents.getOrDefault(method.process(), List.of()))))
                .toList();
    }

    private record ItemKey(MaterialKey material, FormKey form, int count) {}

    private record FluidKey(MaterialKey material, FormKey form, long amount) {}

    static final class Resolver {
        private final MaterialFormBindings bindings;

        Resolver() {
            this(MaterialViews.catalog().formBindings());
        }

        Resolver(MaterialFormBindings bindings) {
            this.bindings = bindings;
        }

        private final Map<ItemKey, ItemStack> items = new HashMap<>();
        private final Map<FluidKey, FluidAmount> fluids = new HashMap<>();

        private ItemStack item(MaterialKey materialKey, FormKey form, int count) {
            var key = new ItemKey(materialKey, form, count);
            return items.computeIfAbsent(key, ignored -> resolveItem(materialKey, form, count))
                    .copy();
        }

        private FluidAmount fluid(MaterialKey materialKey, FormKey form, long amount) {
            var key = new FluidKey(materialKey, form, amount);
            return fluids.computeIfAbsent(key, ignored -> resolveFluid(materialKey, form, amount));
        }

        private ItemStack resolveItem(MaterialKey materialKey, FormKey form, int count) {
            if (SpecialProcessForms.isFluid(form) || count < 1) return ItemStack.EMPTY;
            for (var binding : bindings.find(materialKey, form).stream()
                    .sorted(Comparator.comparing(MaterialFormBinding::kind).thenComparing(MaterialFormBinding::id))
                    .toList()) {
                var item = SpecialProcessForms.item(binding);
                if (item != Items.AIR) return new ItemStack(item, count);
            }
            return ItemStack.EMPTY;
        }

        private FluidAmount resolveFluid(MaterialKey materialKey, FormKey form, long amount) {
            if (!SpecialProcessForms.isFluid(form) || amount < 1 || amount > Integer.MAX_VALUE)
                return FluidAmount.EMPTY;
            // Special-process quantities are already mB; material-unit conversion is unrelated.
            for (var binding : bindings.find(materialKey, form).stream()
                    .sorted(Comparator.comparing(MaterialFormBinding::id))
                    .toList()) {
                var fluid = SpecialProcessForms.fluid(binding);
                if (fluid != Fluids.EMPTY) return FluidAmount.of(fluid, amount);
            }
            return FluidAmount.EMPTY;
        }
    }
}
