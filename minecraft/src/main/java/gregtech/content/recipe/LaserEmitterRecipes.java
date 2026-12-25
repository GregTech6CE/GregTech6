package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.registry.GTTechnological;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.recipe.Recipe;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * GT6's gas laser emitters: filled in the Canning Machine from the empty emitter plus one unit of
 * the laser gas ({@code MultiItemTechnological}).
 *
 * <p>GT6 defines nine emitters — an empty one and eight gases — and fills them with
 * {@code RM.Canner.addRecipe1(T, 16, 128, IL.Comp_Laser_Gas_Empty.get(1), <gas>.gas(U, T), NF, <filled>)}.
 * The port registered all nine items (they are used by the Nanoscale Fabricator's recipe) but had no
 * way to make any of them, so the Nanofab was unreachable in survival.</p>
 *
 * <p>The empty emitter's crafting recipe is a datapack recipe
 * ({@code data/gt6ce/recipes/components/laser_emitter_emptygas.json}) because it is an ordinary
 * shaped recipe; the gas filling lives here because it is a machine recipe.</p>
 */
public final class LaserEmitterRecipes {
    /** GT6 gas -> port emitter item id, in the original's order. */
    private static final String[][] GASES = LaserEmitterRecipeRows.gases();

    private static final List<String> ENTRIES = new ArrayList<>();

    private static boolean registered;

    private LaserEmitterRecipes() {}

    public static List<String> entries() {
        return Collections.unmodifiableList(ENTRIES);
    }

    public static int register() {
        if (registered) throw new IllegalStateException("Laser emitter recipes registered twice");
        registered = true;
        ItemStack empty = item("laser_emitter_emptygas");
        if (empty.isEmpty()) return 0;
        for (String[] gas : GASES) {
            ItemStack filled = item(gas[1]);
            if (filled.isEmpty()) continue;
            FluidAmount fluid = gas(gas[0], 1000);
            if (fluid == null || fluid.isEmpty()) continue;
            // MultiItemTechnological - T, 16 EU/t, 128 ticks
            Recipe recipe = MachineRecipeMaps.Canner.addRecipe(new Recipe(
                    new ItemStack[] {empty.copy()},
                    new ItemStack[] {filled},
                    null,
                    new FluidAmount[] {fluid},
                    null,
                    128,
                    16,
                    0));
            if (recipe != null) ENTRIES.add(gas[0] + " -> " + gas[1]);
        }
        Mc.logger().info("Registered {} GT6 laser emitter filling recipes", ENTRIES.size());
        return ENTRIES.size();
    }

    /** The material's registered gas phase. */
    private static FluidAmount gas(String materialName, int mb) {
        var material = gregtech.engine.material.GTMaterialRegistry.get(materialName);
        if (material == null || !material.resolve().isValid()) return null;
        var binding = gregtech.engine.recipe.chem.MaterialFluidBinding.find(
                        material.resolve().getName(), gregtech.engine.recipe.chem.FluidPhase.GAS)
                .orElse(null);
        return binding == null ? null : gregtech.content.registry.GTFluids.amount(binding.field(), mb);
    }

    private static ItemStack item(String id) {
        var item = Mc.item(Mc.gregtechId(id));
        return item == null || item == Items.AIR ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** The empty emitter itself, so the coverage report can name its crafting recipe. */
    public static ItemStack emptyEmitter() {
        return GTTechnological.get("laser_emitter_emptygas") == null
                ? ItemStack.EMPTY
                : new ItemStack(GTTechnological.get("laser_emitter_emptygas"));
    }
}
