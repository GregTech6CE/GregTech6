package gregtech.compat.common;

import gregtech.api.material.GTMaterial;
import gregtech.compat.common.MaterialAtlas.MachineRow;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.engine.fluid.FluidCompat;
import gregtech.engine.fluid.FluidUnits;
import gregtech.engine.recipe.RecipeMap;
import gregtech.engine.stack.StackData;
import java.math.BigDecimal;
import java.util.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;

/** One conversion in the ore chart. Its machine links and output previews refer to real viewer rows. */
final class OreRoute {
    record Product(Object type, Object data) {
        Product target(Map<Item, GTMaterial> powders) {
            var powder = type instanceof Item item ? powders.get(item) : null;
            return powder == null ? this : new Product(powder, data);
        }
    }

    record Key(String stage, RecipeMap process, Product target) {}

    record Input(String prefix, RecipeMap machine) {}

    private record Drop(Product product, int chance, int roll) {}

    private record Yield(Drop drop, int quantity) {}

    private record Amount(ItemStack stack, int quantity) {}

    static final class Output {
        final MachineRow recipe;
        final Map<Input, Integer> sources = new LinkedHashMap<>();
        final boolean byproduct;
        private final ItemStack stack;
        private final Drop drop;
        private final int quantity;

        Output(MachineRow recipe, Drop drop, Amount amount, boolean byproduct) {
            this.recipe = recipe;
            this.drop = drop;
            this.stack = amount.stack;
            this.quantity = amount.quantity;
            this.byproduct = byproduct;
        }

        ItemStack icon() {
            if (!(drop.product.type instanceof Fluid)) return stack.copyWithCount(quantity);
            var fluid = MaterialAtlas.displayedFluid(stack);
            if (fluid.isEmpty() || fluid.getAmount() == quantity) return stack;
            var total = fluid.copy();
            total.setAmount(quantity);
            return MaterialAtlas.fluid(total);
        }

        String detail() {
            if (drop.product.type instanceof Fluid) return FluidUnits.exact(quantity);
            if (drop.chance == 10000) return "";
            return BigDecimal.valueOf(drop.chance, 2).stripTrailingZeros().toPlainString() + "%";
        }
    }

    final Map<RecipeMap, MachineRow> machines = new LinkedHashMap<>();
    final Map<Input, Integer> inputs = new LinkedHashMap<>();
    private final Map<Yield, Output> outputs = new LinkedHashMap<>();

    Collection<Output> outputs() {
        return outputs.values();
    }

    static void collect(Map<Key, OreRoute> routes, String source, MachineRow row, Map<Item, GTMaterial> powders) {
        var recipe = row.recipe();
        var amounts = new LinkedHashMap<Drop, Amount>();
        for (int i = 0; i < recipe.itemOutputs.length; i++) {
            var stack = recipe.itemOutputs[i];
            if (stack == null || stack.isEmpty() || row.isHostDust(i)) continue;
            var product = new Product(stack.getItem(), StackData.dataKey(stack));
            add(amounts, product, recipe.getOutputChance(i), stack, stack.getCount());
        }
        for (var fluid : recipe.fluidOutputs) {
            if (fluid == null || fluid.isEmpty()) continue;
            var product = new Product(fluid.getFluid(), FluidCompat.metadataKey(fluid));
            add(amounts, product, 10000, MaterialAtlas.fluid(fluid), fluid.getAmount());
        }
        if (amounts.isEmpty()) return;
        var target = amounts.keySet().iterator().next().product.target(powders);
        var key = new Key(MaterialAtlas.stage(source), process(row.map(), target), target);
        var route = routes.computeIfAbsent(key, ignored -> new OreRoute());
        route.machines.putIfAbsent(row.map(), row);
        var input = new Input(source, row.map());
        route.inputs.merge(input, 1, Integer::sum);
        amounts.forEach((drop, amount) -> route.outputs
                .computeIfAbsent(
                        new Yield(drop, amount.quantity),
                        ignored -> new Output(
                                row, drop, amount, !drop.product.target(powders).equals(target)))
                .sources
                .merge(input, 1, Integer::sum));
    }

    private static RecipeMap process(RecipeMap map, Product target) {
        if (map == MachineRecipeMaps.Anvil || map == MachineRecipeMaps.Hammer || map == MachineRecipeMaps.Crusher)
            return target.type instanceof GTMaterial ? MachineRecipeMaps.Shredder : MachineRecipeMaps.Crusher;
        return map == MachineRecipeMaps.Mortar ? MachineRecipeMaps.Shredder : map;
    }

    private static void add(Map<Drop, Amount> amounts, Product product, int chance, ItemStack stack, int quantity) {
        var drop = new Drop(product, chance, 0);
        // Equal chance slots are independent rolls. Only guaranteed stacks can have their amounts added.
        if (chance != 10000) {
            while (amounts.containsKey(drop)) drop = new Drop(product, chance, drop.roll + 1);
        }
        var previous = amounts.get(drop);
        if (previous != null) quantity += previous.quantity;
        amounts.put(drop, new Amount(stack, quantity));
    }
}
