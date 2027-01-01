package gregtech.content.recipe;

import gregtech.content.data.MachineRecipeMaps;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialUnification;
import gregtech.engine.material.VanillaUnificationDefinitions;
import gregtech.engine.prefix.BlockPrefixRegistry;
import gregtech.engine.recipe.Recipe;
import gregtech.engine.recipe.RecipeMap;
import net.minecraft.world.item.ItemStack;

/** Convert legacy GT stacks into their preferred vanilla equivalents. */
public final class VanillaMaterialUnificationRecipes {
    private VanillaMaterialUnificationRecipes() {}

    private static final java.util.Set<Recipe> OWNED =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    static java.util.Set<Recipe> owned() {
        return OWNED;
    }

    static void clear() {
        MachineRecipeMaps.Generifier.removeAll(OWNED);
        OWNED.clear();
    }

    public static int register() {
        clear();
        int count = 0;
        for (var target : VanillaUnificationDefinitions.blockTargets()) {
            var material = GTMaterialRegistry.get(target.materialName());
            if (material == null || !material.isValid()) continue;
            var prefix = BlockPrefixRegistry.byName(target.blockPrefix());
            if (prefix != null) count += add(GTBlocks.getStack(prefix, material));
        }
        for (String name : new String[] {
            "Iron",
            "Gold",
            "Copper",
            "Netherite",
            "AncientDebris",
            "Diamond",
            "Emerald",
            "Amethyst",
            "Flint",
            "Coal",
            "Charcoal",
            "Lapis",
            "Redstone",
            "Sugar",
            "Gunpowder",
            "Glowstone",
            "EnderPearl",
            "EnderEye",
            "NetherQuartz",
            "NetherStar",
            "Wood",
            "Blaze",
            "Brick",
            "NetherBrick",
            "Bone",
            "Paper",
            "Glass"
        }) {
            var material = GTMaterialRegistry.get(name);
            if (material == null) continue;
            for (var prefix : new MaterialPrefix[] {
                MaterialPrefix.ingot,
                MaterialPrefix.nugget,
                MaterialPrefix.gem,
                MaterialPrefix.dust,
                MaterialPrefix.dustTiny,
                MaterialPrefix.stick,
                MaterialPrefix.plate,
                MaterialPrefix.plateGem
            }) {
                var entry = GTItems.getObject(prefix, material);
                if (entry != null) count += add(new ItemStack(entry.get()));
            }
        }
        return count;
    }

    private static int add(ItemStack input) {
        if (!MaterialUnification.hiddenDuplicate(input)) return 0;
        ItemStack output = MaterialUnification.canonical(input);
        if (output.isEmpty() || output.getItem() == input.getItem()) return 0;
        var recipe = new Recipe(new ItemStack[] {input}, new ItemStack[] {output}, null, null, null, 1, 0, 0)
                .withItemInputGuard(
                        0,
                        candidate -> candidate.getItem() == input.getItem()
                                && gregtech.engine.material.MaterialEquivalence.canSubstitute(candidate, output));
        var added = MachineRecipeMaps.Generifier.addRecipe(
                recipe, RecipeMap.Registration.DEFAULT.withCollisionCheck(false).withLogErrors(false));
        if (added == null) return 0;
        OWNED.add(added);
        return 1;
    }
}
