package gregtech.engine.material;

import gregtech.api.material.*;
import gregtech.bridge.stack.StackData;
import java.util.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Only equal material forms may substitute. Generic tags (all ingots/ores) never imply equality. */
public final class MaterialEquivalence {

    private MaterialEquivalence() {}

    /** Pure processes require one full physical unit of the declared form, not just a matching key. */
    private static FormIdentity fullMaterial(ItemStack stack) {
        var form = ItemMaterialForms.usableFormOf(stack);
        if (form == null || !form.roles().isEmpty()) return null;
        long weight = standardWeight(form);
        if (weight <= 0 || ItemMaterialRegistry.hasStoredContents(stack)) return null;
        var data = ItemMaterialRegistry.get(stack).orElse(null);
        return data != null
                        && data.components().size() == 1
                        && data.material() == form.material()
                        && data.components().get(0).amount() == weight
                ? form
                : null;
    }

    private static long standardWeight(FormIdentity form) {
        if (form.prefix() != null)
            return MaterialChemistry.hasCompositeComponents(form.prefix())
                    ? 0
                    : form.prefix().getMaterialWeight();
        return form.blockPrefix() == null ? 0 : form.blockPrefix().getMaterialWeight();
    }

    /** A declared input alias can satisfy the process, but does not change the item's identity. */
    public static boolean admitsProcessing(ItemStack stack, FormIdentity.Key expected, long units) {
        if (!StackData.hasOnlyCosmeticData(stack)) return false;
        var form = fullMaterial(stack);
        return form != null
                && standardWeight(form) == units
                && (form.key().equals(expected)
                        || expected.material().equals(form.key().material())
                                && ItemMaterialForms.acceptsAlias(stack.getItem(), form, expected.prefix()));
    }

    public static FormIdentity processingForm(ItemStack stack) {
        if (!StackData.hasOnlyCosmeticData(stack)) return null;
        var form = fullMaterial(stack);
        return form != null && form.prefix() != null ? form : null;
    }

    public static FormIdentity processingBlockForm(ItemStack stack) {
        if (!StackData.hasOnlyCosmeticData(stack)) return null;
        var form = fullMaterial(stack);
        return form != null && form.blockPrefix() != null ? form : null;
    }

    /** Index key shared by clean item and block inputs. Only canSubstitute proves both endpoints. */
    public static FormIdentity substitutionForm(ItemStack stack) {
        return StackData.hasAnyData(stack) ? null : fullMaterial(stack);
    }

    public static FormIdentity pureForm(ItemStack stack) {
        var form = substitutionForm(stack);
        return form != null && form.prefix() != null ? form : null;
    }

    public static FormIdentity pureForm(Item item) {
        return pureForm(new ItemStack(item));
    }

    public static FormIdentity pureBlockForm(ItemStack stack) {
        var form = substitutionForm(stack);
        return form != null && form.blockPrefix() != null ? form : null;
    }

    /** No canonicalization shortcuts: an output preference is not permission to discard data or mass. */
    public static boolean canSubstitute(ItemStack from, ItemStack to) {
        var source = substitutionForm(from);
        if (source == null) return false;
        var target = substitutionForm(to);
        return source.equals(target) && standardWeight(source) == standardWeight(target);
    }
}
