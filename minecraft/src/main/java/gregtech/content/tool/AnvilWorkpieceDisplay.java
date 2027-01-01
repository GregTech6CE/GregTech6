package gregtech.content.tool;

import gregtech.engine.material.FormIdentity;
import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.MaterialEquivalence;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Only verified ingot forms opt foreign items into the GT anvil's solid workpiece model. */
public final class AnvilWorkpieceDisplay {
    private AnvilWorkpieceDisplay() {}

    @Nullable
    public static FormIdentity materialForm(ItemStack stack) {
        var nativeForm = ItemMaterialForms.nativeItemForm(stack);
        if (nativeForm != null) return nativeForm;
        // Keep actual foreign block models and unrelated item models, not a generic material cube.
        if (stack.getItem() instanceof BlockItem) return null;
        var form = MaterialEquivalence.pureForm(stack);
        return form != null && form.name().startsWith("ingot") ? form : null;
    }
}
