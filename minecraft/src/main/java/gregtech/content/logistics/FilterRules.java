package gregtech.content.logistics;

import gregtech.bridge.stack.StackCompat;
import gregtech.engine.inventory.ContainerShapeLike;
import gregtech.engine.material.ItemMaterialForms;
import net.minecraft.world.item.*;

/** Item filter matching and material prefix selection. */
public final class FilterRules {
    private FilterRules() {}

    /** Both modes ignore count. Durability is part of the data, not a separate item identity. */
    public static boolean itemMatches(ItemStack template, ItemStack candidate, boolean ignoreItemData) {
        if (template.isEmpty() || candidate.isEmpty()) return false;
        return ignoreItemData ? ItemStack.isSameItem(template, candidate) : StackCompat.sameItem(template, candidate);
    }

    /** A sample selects one prefix, even if it has multiple declared forms. */
    public static String prefix(ItemStack sample) {
        if (sample.isEmpty()) return "";
        var shape = logisticsShape(sample);
        if (!shape.isEmpty()) return shape;
        var form = ItemMaterialForms.form(sample);
        return form == null
                ? ""
                : form.prefix() == null ? form.name() : form.prefix().getName();
    }

    public static boolean matchesPrefix(String selected, ItemStack candidate) {
        if (selected.isEmpty() || candidate.isEmpty()) return false;
        var shape = logisticsShape(candidate);
        if (!shape.isEmpty()) return shape.equals(selected);
        for (var form : ItemMaterialForms.forms(candidate))
            if (selected.equals(form.name())
                    || form.prefix() != null && selected.equals(form.prefix().getName())) return true;
        return false;
    }

    private static String logisticsShape(ItemStack stack) {
        if (stack.getItem() instanceof ContainerShapeLike container
                && container.shapeId().equals("cell")) return "capcellcon";
        return "";
    }
}
