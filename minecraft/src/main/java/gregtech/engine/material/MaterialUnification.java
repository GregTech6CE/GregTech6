package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.MaterialPrefix;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Explicit equal-quantity vanilla targets. Existing registered GT stacks remain usable. */
public final class MaterialUnification {
    private MaterialUnification() {}

    /** Vanilla stacks that replace a GT block form, keyed by {@code prefix/material}. */
    private static final Map<String, Item> VANILLA_BLOCK_TARGETS = vanillaBlockTargets();

    private static Map<String, Item> vanillaBlockTargets() {
        Map<String, Item> items = new HashMap<>();
        for (var target : VanillaUnificationDefinitions.blockTargets()) {
            Item item = vanillaItem(target.itemPath());
            if (item != null) items.putIfAbsent(target.blockPrefix() + "/" + target.materialName(), item);
        }
        // The source also answers a gem-keyed lookup for the redstone storage block.
        items.putIfAbsent("blockGem/Redstone", Items.REDSTONE_BLOCK);
        return Map.copyOf(items);
    }

    private static Item vanillaItem(String path) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(path));
        return item == Items.AIR ? null : item;
    }

    private static Item requestedTarget(ItemStack stack) {
        var target = target(stack);
        return target != null
                        && target != stack.getItem()
                        && MaterialEquivalence.samePureMaterial(stack.getItem(), target)
                ? target
                : null;
    }

    private static Item target(ItemStack stack) {
        var block = ItemMaterialForms.nativeBlockForm(stack.getItem());
        if (block != null) {
            if (!BuiltInRegistries.ITEM
                            .getKey(stack.getItem())
                            .getNamespace()
                            .equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)
                    || MaterialEquivalence.pureBlockForm(stack) == null) return null;
            return VANILLA_BLOCK_TARGETS.get(
                    block.name() + "/" + block.material().getName());
        }
        var form = MaterialEquivalence.pureForm(stack);
        if (form == null) return null;
        if (form.prefix() == MaterialPrefix.ingot) {
            String bar = FOOD_BARS.get(form.material().getName());
            if (bar != null) return gtItem(bar);
        }
        var preferred = ItemMaterialForms.preferred(form.key());
        return preferred != null && ItemMaterialForms.origin(preferred) == ItemMaterialForms.Origin.UNIFICATION
                ? preferred
                : null;
    }

    /** These GT6 ingots are edible items rather than generic material stacks. */
    public static final Map<String, String> FOOD_BARS = Map.of(
            "Cheese", "cheese_bar",
            "Chocolate", "chocolate_bar",
            "SoylentGreen", "emerald_green_bar",
            "MeatRaw", "raw_meat_bar",
            "MeatCooked", "cooked_meat_bar",
            "FishRaw", "raw_fish_bar",
            "FishCooked", "cooked_fish_bar");

    /** A registered port item by id, or null when this runtime set does not have it. */
    private static Item gtItem(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("gt6ce", id));
        return item == Items.AIR ? null : item;
    }

    /**
     * Material forms GT6 stores as a vanilla item, keyed by form and material. These are the
     * material's only stack of that form in the original; metals keep their GT storage blocks
     * and are deliberately absent here.
     */
    private static final Map<String, Item> VANILLA_FORM_ITEMS = vanillaFormItems();

    private static Map<String, Item> vanillaFormItems() {
        Map<String, Item> items = new HashMap<>();
        for (var target : VanillaUnificationDefinitions.blockTargets()) {
            // Metals keep their GT storage blocks; the remaining block targets are the vanilla stack.
            if (target.blockPrefix().equals("blockIngot")) continue;
            Item item = vanillaItem(target.itemPath());
            if (item != null) items.putIfAbsent(formKey(target.blockPrefix(), target.materialName()), item);
        }
        items.put(formKey("ingot", "NetherBrick"), Items.NETHER_BRICK);
        items.put(formKey("plate", "Glass"), Items.GLASS_PANE);
        items.put(formKey("plateGem", "Glass"), Items.GLASS_PANE);
        return Map.copyOf(items);
    }

    private static String formKey(String form, String material) {
        return (form + "/" + material).replaceAll("[^A-Za-z0-9]", "").toLowerCase(Locale.ROOT);
    }

    /** The vanilla stack GT6 uses for this material form, or EMPTY when it keeps the GT item. */
    public static ItemStack vanillaFormStack(String form, GTMaterial material) {
        if (material == null || !material.isValid()) return ItemStack.EMPTY;
        Item item = VANILLA_FORM_ITEMS.get(formKey(form, material.getName()));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }

    /** The explicitly replaced GT entries, shared by creative tabs, JEI and EMI. */
    public static boolean hiddenDuplicate(ItemStack stack) {
        if (stack == null
                || stack.isEmpty()
                || !BuiltInRegistries.ITEM
                        .getKey(stack.getItem())
                        .getNamespace()
                        .equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return false;
        Item target = requestedTarget(stack);
        return target != null && target != stack.getItem();
    }

    /** Its item mappings are requirement keys in {@code RecipeInputs.requireKeys}; change both together. */
    public static ItemStack canonical(ItemStack stack) {
        if (stack == null || stack.isEmpty() || StackData.hasAnyData(stack) || stack.isDamaged()) return stack;
        Item target = requestedTarget(stack);
        return target == null || target == stack.getItem() ? stack : new ItemStack(target, stack.getCount());
    }

    public static ItemStack canonicalOutput(ItemStack output) {
        if (output.isEmpty() || StackData.hasAnyData(output) || output.isDamaged()) return output;
        var form = ItemMaterialForms.form(output);
        var target = form == null ? null : ItemMaterialForms.preferred(form.key());
        if (target == null || target == output.getItem()) return canonical(output);
        if (MaterialEquivalence.pureForm(output) == null && MaterialEquivalence.pureBlockForm(output) == null)
            return output;
        return MaterialEquivalence.samePureMaterial(output.getItem(), target)
                ? new ItemStack(target, output.getCount())
                : output;
    }
}
