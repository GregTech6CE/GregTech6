package gregtech.content.recipe;

import gregtech.engine.material.ItemMaterialForms;
import gregtech.engine.material.ItemMaterialRegistry;
import gregtech.engine.material.MaterialFormContent;

/** One rollback boundary for the two independent snapshots used by recipe publication. */
record MaterialTagGeneration(
        ItemMaterialRegistry.TagGenerationCheckpoint compositions, ItemMaterialForms.Checkpoint forms) {
    static MaterialTagGeneration begin() {
        return new MaterialTagGeneration(
                ItemMaterialRegistry.beginTagGeneration(), ItemMaterialForms.beginTagGeneration());
    }

    void restore() {
        ItemMaterialRegistry.restoreTagGeneration(compositions);
        ItemMaterialForms.restoreTagGeneration(forms);
        MaterialFormContent.publish();
    }
}
