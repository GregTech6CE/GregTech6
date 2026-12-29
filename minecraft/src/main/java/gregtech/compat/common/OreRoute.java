package gregtech.compat.common;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.stack.StackData;
import gregtech.compat.common.MaterialAtlas.MachineRow;
import gregtech.content.data.FluidCatalog;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.GTFluids;
import gregtech.engine.recipe.RecipeMap;
import java.util.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Qualitative conversions for the chart. Every displayed route keeps its original recipe for inspection. */
final class OreRoute {
    static final String GRINDING = "grinding";

    record Form(GTMaterial material, String prefix, Item display) {}

    record Key(String stage, RecipeMap process) {}

    record Input(String prefix, RecipeMap machine) {}

    private record Product(Object type, Object data) {}

    enum Role {
        MAIN,
        BYPRODUCT,
        FLUID
    }

    static final class Output {
        MaterialAtlas.Icon icon;
        final Map<Input, Integer> sources = new LinkedHashMap<>();
        MachineRow recipe;
        Role role;

        Output(MaterialAtlas.Icon icon, MachineRow recipe, Role role) {
            this.icon = icon;
            this.recipe = recipe;
            this.role = role;
        }
    }

    static final class Branch {
        final Map<Input, Integer> inputs = new LinkedHashMap<>();
        final Map<Product, Output> outputs = new LinkedHashMap<>();
        MachineRow recipe;
        MaterialAtlas.Icon reagent = MaterialAtlas.Icon.EMPTY;

        List<Output> orderedOutputs() {
            return outputs.values().stream()
                    .sorted(Comparator.comparing(o -> o.role))
                    .toList();
        }
    }

    final Map<RecipeMap, MachineRow> machines = new LinkedHashMap<>();
    final Map<Set<Product>, Branch> branches = new LinkedHashMap<>();

    static String whole(String prefix) {
        return switch (prefix) {
            case "crushedTiny" -> "crushed";
            case "crushedPurifiedTiny" -> "crushedPurified";
            case "crushedCentrifugedTiny" -> "crushedCentrifuged";
            case "dustSmall", "dustTiny", "dustDiv72" -> "dust";
            default -> prefix;
        };
    }

    static boolean collect(
            Map<Key, OreRoute> routes, Form feed, MachineRow row, Map<Item, Form> forms, List<ItemStack> rawOutputs) {
        var r = row.recipe();
        var products = new LinkedHashMap<Product, MaterialAtlas.Icon>();
        for (int i = 0; i < r.itemOutputs.length; i++) {
            var stack = r.itemOutputs[i];
            if (stack == null || stack.isEmpty() || row.isHostDust(i)) continue;
            var form = forms.get(stack.getItem());
            var item = form == null ? stack.getItem() : form.display;
            var product = new Product(item, StackData.dataKey(stack));
            products.computeIfAbsent(product, ignored -> MaterialAtlas.Icon.of(icon(stack, item)));
            if (rawOutputs != null) rawOutputs.add(stack);
        }
        for (var fluid : r.fluidOutputs) {
            if (fluid == null || fluid.isEmpty() || fluid.fluid() == Fluids.WATER) continue;
            var product = new Product(fluid.fluid(), FluidCompat.metadataKey(fluid));
            products.computeIfAbsent(product, ignored -> MaterialAtlas.Icon.of(fluid));
        }
        if (products.isEmpty()) return false;

        var primary = products.keySet().iterator().next();
        var main = primary.type instanceof Item item ? forms.get(item) : null;
        boolean powder = main != null && whole(main.prefix).equals("dust");
        var process = row.map();
        if (process == MachineRecipeMaps.Anvil
                || process == MachineRecipeMaps.Hammer
                || process == MachineRecipeMaps.Crusher)
            process = powder ? MachineRecipeMaps.Shredder : MachineRecipeMaps.Crusher;
        else if (process == MachineRecipeMaps.Mortar && powder) process = MachineRecipeMaps.Shredder;
        String stage = MaterialAtlas.stage(feed.prefix);
        if (process == MachineRecipeMaps.Shredder && powder && stage.startsWith("crushed")) stage = GRINDING;
        var route = routes.computeIfAbsent(new Key(stage, process), ignored -> new OreRoute());
        route.machines.merge(row.map(), row, (old, candidate) -> preferWhole(old, candidate, forms));

        // Equivalent waters or reagents share an outlet. Different output sets get separate, clickable branches.
        boolean hasReagent = Arrays.stream(r.fluidInputs).anyMatch(f -> f != null && !f.isEmpty())
                || Arrays.stream(r.itemInputs).skip(1).anyMatch(s -> !s.isEmpty());
        Set<Product> signature = hasReagent ? Set.copyOf(products.keySet()) : Set.of();
        var branch = route.branches.computeIfAbsent(signature, ignored -> new Branch());
        if (preferWhole(branch.recipe, row, forms) == row) {
            branch.recipe = row;
            branch.reagent = reagent(row, forms);
        }
        var input = new Input(feed.prefix, row.map());
        branch.inputs.merge(input, 1, Integer::sum);
        products.forEach((product, displayIcon) -> {
            var role = roleOf(product, primary, feed, main, forms);
            var output = branch.outputs.computeIfAbsent(product, ignored -> new Output(displayIcon, row, role));
            if (role == Role.MAIN) output.role = role;
            if (preferWhole(output.recipe, row, forms) == row) {
                output.recipe = row;
                output.icon = displayIcon;
            }
            output.sources.merge(input, 1, Integer::sum);
        });
        return true;
    }

    private static Role roleOf(Product product, Product primary, Form feed, Form main, Map<Item, Form> forms) {
        if (product.type instanceof Fluid) return Role.FLUID;
        var form = forms.get(product.type);
        boolean mainMaterial =
                form != null && (form.material == feed.material || main != null && form.material == main.material);
        return product.equals(primary) || mainMaterial ? Role.MAIN : Role.BYPRODUCT;
    }

    private static ItemStack icon(ItemStack stack, Item wholeItem) {
        return wholeItem == stack.getItem() ? stack.copyWithCount(1) : new ItemStack(wholeItem);
    }

    private static MaterialAtlas.Icon reagent(MachineRow row, Map<Item, Form> forms) {
        var recipe = row.recipe();
        for (int i = 1; i < recipe.itemInputs.length; i++) {
            var stack = recipe.itemInputs[i];
            if (stack.isEmpty()) continue;
            var form = forms.get(stack.getItem());
            return MaterialAtlas.Icon.of(icon(stack, form == null ? stack.getItem() : form.display));
        }
        for (var fluid : recipe.fluidInputs) {
            if (fluid == null || fluid.isEmpty() || fluid.fluid() == Fluids.WATER) continue;
            var entry = GTFluids.entryForFluid(fluid.fluid());
            if (entry != FluidCatalog.DistW && entry != FluidCatalog.MnWtr && entry != FluidCatalog.Steam)
                return MaterialAtlas.Icon.of(fluid);
        }
        return MaterialAtlas.Icon.EMPTY;
    }

    private static MachineRow preferWhole(MachineRow old, MachineRow candidate, Map<Item, Form> forms) {
        return old == null || preference(candidate, forms) < preference(old, forms) ? candidate : old;
    }

    /** Prefer a whole feed, then whole reagent piles, then the ordinary-water example of the same conversion. */
    private static int preference(MachineRow row, Map<Item, Form> forms) {
        var recipe = row.recipe();
        int rank = 0;
        for (int i = 0; i < recipe.itemInputs.length; i++) {
            var form = forms.get(recipe.itemInputs[i].getItem());
            if (form != null && !form.prefix.equals(whole(form.prefix))) rank |= i == 0 ? 4 : 2;
        }
        for (var fluid : recipe.fluidInputs) {
            if (fluid == null || fluid.isEmpty()) continue;
            var entry = GTFluids.entryForFluid(fluid.fluid());
            if (entry == FluidCatalog.MnWtr || entry == FluidCatalog.DistW) rank |= 1;
        }
        return rank;
    }
}
