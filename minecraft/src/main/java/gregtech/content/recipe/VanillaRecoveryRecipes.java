/* GregTech-6 Team / Gregorius Techneticies; LGPL-3.0-or-later.
 * RecipeMapShredder.getRecipeFor accepts original OM.anydata/CR.REV machine data. */
package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.platform.Mc;
import gregtech.content.block.inventory.LootChestBlock;
import gregtech.content.data.*;
import gregtech.content.material.CraftingItemCompositions;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.*;
import gregtech.engine.recipe.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** GT6 RecipeMapShredder decomposition for vanilla and explicitly audited native compositions. */
public final class VanillaRecoveryRecipes {
    private static final List<Recipe> RECIPES = new ArrayList<>();
    private static final List<Recipe> CRAFTING_ROWS = new ArrayList<>();

    public static List<Recipe> recipes() {
        return Collections.unmodifiableList(RECIPES);
    }

    private VanillaRecoveryRecipes() {}

    public static int register() {
        var skipped = new TreeMap<String, Integer>();
        for (var item : Mc.itemStream()
                .sorted(Comparator.comparing(i -> Mc.itemId(i).toString()))
                .toList()) {
            if (CraftingItemCompositions.tracks(item)) continue;
            var id = Mc.itemId(item);
            boolean lootChest = item instanceof BlockItem blockItem && blockItem.getBlock() instanceof LootChestBlock;
            boolean meatCut = gregtech.content.material.MeatItemMaterials.contains(item);
            if (!id.getNamespace().equals("minecraft")
                    && !gregtech.content.material.PanelMaterialCompositions.recoveryItems()
                            .contains(item)
                    && !gregtech.content.material.TransportMaterialCompositions.recoveryItems()
                            .contains(item)
                    && !lootChest
                    && !meatCut) continue;
            register(item, false, skipped);
        }
        Mc.logger()
                .info("Registered {} composition-driven vanilla recovery recipes; skipped {}", RECIPES.size(), skipped);
        return RECIPES.size();
    }

    static void rebuildCraftingRows() {
        rebuildCraftingRows(
                ItemMaterialRegistry.entries().keySet(),
                CraftingItemCompositions::tracks,
                ItemMaterialRegistry::recoveryRejection,
                ItemMaterialRegistry::base,
                ItemMaterialRegistry::recoverableComposition,
                GTItems::getStack);
    }

    static void rebuildCraftingRows(
            Collection<Item> items,
            Predicate<Item> tracked,
            Function<ItemStack, ItemMaterialRegistry.RecoveryRejection> recoveryRejection,
            Function<Item, Optional<ItemComposition>> baseComposition,
            Function<ItemStack, Optional<ItemComposition>> recoverableLookup,
            BiFunction<MaterialPrefix, GTMaterial, ItemStack> dustStacks) {
        clearCraftingRows();
        var skipped = new TreeMap<String, Integer>();
        for (Item item : items) {
            if (tracked.test(item)) {
                register(item, true, skipped, recoveryRejection, baseComposition, recoverableLookup, dustStacks);
            }
        }
        Mc.logger().debug("Registered {} crafting-derived shredder recipes; skipped {}", CRAFTING_ROWS.size(), skipped);
    }

    static List<Recipe> craftingRows() {
        return List.copyOf(CRAFTING_ROWS);
    }

    static void clearCraftingRows() {
        MachineRecipeMaps.Shredder.removeAll(CRAFTING_ROWS);
        CRAFTING_ROWS.clear();
    }

    private static void register(Item item, boolean crafting, Map<String, Integer> skipped) {
        register(
                item,
                crafting,
                skipped,
                ItemMaterialRegistry::recoveryRejection,
                ItemMaterialRegistry::base,
                ItemMaterialRegistry::recoverableComposition,
                GTItems::getStack);
    }

    private static void register(
            Item item,
            boolean crafting,
            Map<String, Integer> skipped,
            Function<ItemStack, ItemMaterialRegistry.RecoveryRejection> recoveryRejection,
            Function<Item, Optional<ItemComposition>> baseComposition,
            Function<ItemStack, Optional<ItemComposition>> recoverableLookup,
            BiFunction<MaterialPrefix, GTMaterial, ItemStack> dustStacks) {
        var id = Mc.itemId(item);
        boolean meatCut = gregtech.content.material.MeatItemMaterials.contains(item);
        var stack = new ItemStack(item);
        var rejection = recoveryRejection.apply(stack);
        if (rejection != ItemMaterialRegistry.RecoveryRejection.ELIGIBLE) {
            skip(skipped, "input/" + rejection.name().toLowerCase(Locale.ROOT));
            return;
        }
        if (!meatCut
                && gregtech.engine.material.VanillaUnificationDefinitions.oreInputKind(id.getPath())
                        != gregtech.engine.material.VanillaUnificationDefinitions.OreInputKind.OTHER) {
            skip(skipped, "source-ore-category");
            return;
        }
        var data = baseComposition.apply(item).orElseThrow();
        var prefix = ItemMaterialForms.processingPrefix(item);
        if (prefix == MaterialPrefix.oreRaw
                || (prefix != null && prefix.getName().startsWith("dust"))) {
            skip(skipped, "existing-recovery-family");
            return;
        }
        var plan = MaterialRecoveryRules.planShredder(data, MachineRecipeMaps.Shredder.itemOutputSlots);
        if (!plan.accepted()) {
            skip(skipped, "plan/" + plan.rejection().name().toLowerCase(Locale.ROOT));
            return;
        }
        var proof = new RecoveryInputProof(item, data.components(), recoverableLookup);
        var recipe = crafting
                ? ShredderRecovery.bind(stack, plan, proof, dustStacks)
                : ShredderRecovery.scalable(stack, plan, proof, false);
        if (recipe == null) {
            skip(skipped, "output/binding-or-cycle");
            return;
        }
        // Mold shapes are catalysts in production recipes but are consumed during recycling.
        if (crafting) recipe.explicitCatalystsOnly = true;
        recipe.withPriority(-1).withSource(crafting ? "recovery:crafting-composition" : "recovery:vanilla-generic");
        RecoveryRecipePublisher.generic(recipe, crafting ? "crafting-recovery" : "vanilla-recovery");
        if (RecoveryRecipePublisher.publishFallback(MachineRecipeMaps.Shredder, recipe, crafting) == null)
            skip(skipped, "existing-owner");
        else (crafting ? CRAFTING_ROWS : RECIPES).add(recipe);
    }

    private static void skip(Map<String, Integer> skipped, String reason) {
        skipped.merge(reason, 1, Integer::sum);
    }
}
