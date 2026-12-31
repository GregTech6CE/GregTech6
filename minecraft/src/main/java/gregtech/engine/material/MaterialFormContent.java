package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.content.registry.GTFluids;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.BlockItem;

/** Projects the effective identities and registered fluids into the public material catalog. */
public final class MaterialFormContent {
    private MaterialFormContent() {}

    public static void publish() {
        var startup = build();
        MaterialViews.bindContent(() -> startup);
    }

    public static void sealBaseline() {
        MaterialGeneration.initialize(
                ItemMaterialForms.baseline(),
                ItemMaterialRegistry.baseline(),
                MaterialViews.catalog().formBindings());
    }

    static gregtech.api.material.form.MaterialFormBindings build() {
        var bindings = new ArrayList<MaterialFormBinding>();
        for (var item : BuiltInRegistries.ITEM) {
            var form = ItemMaterialForms.formOf(item);
            if (form != null && form.material().isValid()) {
                // The delegate determines the public kind and declared name. A pane is an item
                // plate; a named vanilla ore host alone does not declare a GT processing form.
                if (form.prefix() != null) {
                    bindings.add(new MaterialFormBinding(
                            new MaterialKey(form.material().getName()),
                            new FormKey(form.prefix().getName()),
                            MaterialFormKind.ITEM,
                            BuiltInRegistries.ITEM.getKey(item).toString(),
                            form.prefix().getMaterialWeight()));
                } else if (form.blockPrefix() != null && item instanceof BlockItem block) {
                    bindings.add(new MaterialFormBinding(
                            new MaterialKey(form.material().getName()),
                            new FormKey(form.blockPrefix().getName()),
                            MaterialFormKind.BLOCK,
                            BuiltInRegistries.BLOCK.getKey(block.getBlock()).toString(),
                            form.blockPrefix().getMaterialWeight()));
                }
            }
        }
        for (var entry : GTFluids.entries().entrySet()) {
            var definition = entry.getValue();
            String materialName = definition.boundMaterialName();
            if (materialName == null) continue;
            GTMaterial material = GTMaterialRegistry.get(materialName);
            if (!material.isValid()) continue;
            bindings.add(new MaterialFormBinding(
                    new MaterialKey(material.getName()),
                    new FormKey(definition.materialForm()),
                    MaterialFormKind.FLUID,
                    entry.getKey().toString(),
                    0));
        }
        // These material phases reuse vanilla fluids and have no GT fluid registration entry.
        for (String name : List.of("Water", "Lava")) {
            var fluid = name.equals("Water")
                    ? net.minecraft.world.level.material.Fluids.WATER
                    : net.minecraft.world.level.material.Fluids.LAVA;
            bindings.add(new MaterialFormBinding(
                    new MaterialKey(name),
                    new FormKey("liquid"),
                    MaterialFormKind.FLUID,
                    BuiltInRegistries.FLUID.getKey(fluid).toString(),
                    0));
        }
        return MaterialViews.buildContent(bindings);
    }
}
