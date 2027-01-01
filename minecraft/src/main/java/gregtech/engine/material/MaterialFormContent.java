package gregtech.engine.material;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialKey;
import gregtech.api.material.form.FormKey;
import gregtech.api.material.form.MaterialFormBinding;
import gregtech.api.material.form.MaterialFormKind;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTFluids;
import gregtech.content.registry.GTItems;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;

/** Projects registered native content into the definition catalog without adding another registry. */
public final class MaterialFormContent {
    private MaterialFormContent() {}

    public static synchronized void publish() {
        var bindings = new ArrayList<MaterialFormBinding>();
        for (var definition : MaterialItemDefinitions.all()) {
            var registered = GTItems.getObject(definition.prefix(), definition.material());
            if (registered == null || !registered.isPresent()) continue;
            GTMaterial material = definition.material().resolve();
            if (!material.isValid()) continue;
            bindings.add(new MaterialFormBinding(
                    new MaterialKey(material.getName()),
                    new FormKey(definition.prefix().getName()),
                    MaterialFormKind.ITEM,
                    registered.getId().toString(),
                    definition.prefix().getMaterialWeight()));
        }
        for (var definition : MaterialBlockDefinitions.all()) {
            var registered = GTBlocks.getObject(definition.prefix(), definition.material());
            if (registered == null || !registered.isPresent()) continue;
            GTMaterial material = definition.material().resolve();
            if (!material.isValid()) continue;
            bindings.add(new MaterialFormBinding(
                    new MaterialKey(material.getName()),
                    new FormKey(definition.prefix().getName()),
                    MaterialFormKind.BLOCK,
                    registered.getId().toString(),
                    definition.prefix().getMaterialWeight()));
        }
        for (var entry : ItemMaterialRegistry.entries().entrySet()) {
            var composition = entry.getValue();
            if (composition.prefix() == null
                    || composition.components().size() != 1
                    || composition.amount() != composition.prefix().getMaterialWeight()) continue;
            // GT ore blocks are already published under BlockMaterialPrefix.ore; their oreVanillastone
            // composition entry only marks ordinary 2U ore payload for crucible/composition lookups.
            if (composition.prefix() == gregtech.content.data.MaterialPrefix.oreVanillastone
                    && entry.getKey() instanceof net.minecraft.world.item.BlockItem blockItem
                    && blockItem.getBlock() instanceof gregtech.content.block.OreBlock) continue;
            GTMaterial material = composition.material().resolve();
            if (!material.isValid()) continue;
            bindings.add(new MaterialFormBinding(
                    new MaterialKey(material.getName()),
                    new FormKey(composition.prefix().getName()),
                    MaterialFormKind.ITEM,
                    BuiltInRegistries.ITEM.getKey(entry.getKey()).toString(),
                    composition.amount()));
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
        MaterialViews.publishContent(List.copyOf(bindings));
    }
}
