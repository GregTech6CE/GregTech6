package gregtech.content.recipe;

import gregtech.api.material.GTMaterial;
import gregtech.content.block.stone.StoneType;
import gregtech.content.block.stone.StoneVariant;
import gregtech.content.data.MaterialPrefix;
import gregtech.content.registry.GTBlocks;
import gregtech.content.registry.GTItems;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.engine.material.MaterialEquivalence;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.prefix.BlockMaterialPrefix;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeManager;

/** Recover old unlocks without registering aliases in the crafting table or changing data-pack lookups. */
public final class HandRecipeBookMigration {
    private static final String PREFIX = GregTechIdentity.REGISTRY_NAMESPACE + ":hand_material/";

    private HandRecipeBookMigration() {}

    public static ListTag migrate(ListTag saved, RecipeManager manager) {
        var result = saved;
        for (int i = 0; i < saved.size(); i++) {
            String key = saved.getString(i);
            if (!key.startsWith(PREFIX + "craft/stick_")
                    && !key.startsWith(PREFIX + "craft/casing_machine/")
                    && !key.startsWith(PREFIX + "rocks/")) continue;
            int slash = key.lastIndexOf('/');
            var target = replacement(key.substring(PREFIX.length(), slash), key.substring(slash + 1));
            if (target == null || manager.byKey(ResourceLocation.parse(key)).isPresent()) continue;
            if (!target.matches(manager)) continue;
            if (result == saved) result = saved.copy();
            result.set(i, StringTag.valueOf(target.id().toString()));
        }
        return result;
    }

    // The old pack lowercased names (steelgalvanized). Runtime IDs use material names (steel_galvanized).
    private static final class Materials {
        static final Map<String, GTMaterial> BY_SLUG = new HashMap<>();

        static {
            for (var material : GTMaterialRegistry.allMaterials()) {
                if (material.isValid()) BY_SLUG.put(HandMaterialCraftingRecipes.slug(material), material);
            }
        }
    }

    private static Target replacement(String family, String slug) {
        var material = Materials.BY_SLUG.get(slug);
        if (material == null) return null;
        if (family.equals("rocks")) {
            for (var type : StoneType.values()) {
                if (type.material() == material) {
                    return new Target("stone/" + type.registryId() + "/rocks_to_cobble",
                            StoneCraftingRecipeInjector.block(type, StoneVariant.COBBLE));
                }
            }
            return null;
        }
        if (family.equals("craft/stick_ingot") || family.equals("craft/stick_billet")) {
            String form = family.substring("craft/stick_".length());
            return new Target("hand/rod/" + form + "/" + MaterialEquivalence.materialName(material),
                    GTItems.getStack(MaterialPrefix.stick, material));
        }
        var grade = switch (family) {
            case "craft/casing_machine/plate" -> BlockMaterialPrefix.casingMachine;
            case "craft/casing_machine/plate_double" -> BlockMaterialPrefix.casingMachineDouble;
            case "craft/casing_machine/plate_quadruple" -> BlockMaterialPrefix.casingMachineQuadruple;
            case "craft/casing_machine/plate_dense" -> BlockMaterialPrefix.casingMachineDense;
            default -> null;
        };
        if (grade == null) return null;
        String path = "hand/machine_casing/" + grade.getRegistryName() + "/" + MaterialEquivalence.materialName(material);
        return new Target(path, GTBlocks.getStack(grade, material));
    }

    private record Target(ResourceLocation id, ItemStack output) {
        Target(String path, ItemStack output) {
            this(ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, path), output);
        }

        // A disabled row or a data pack producing an unrelated item must not grant a new unlock.
        boolean matches(RecipeManager manager) {
//? if >=1.21.1 {
            /*var recipe = manager.byKey(id).map(holder -> holder.value()).orElse(null);
*///?} else {
            var recipe = manager.byKey(id).orElse(null);
//?}
            return recipe instanceof ToolShapedRecipe shaped
                    && ItemStack.matches(output, shaped.getResultItem(RegistryAccess.EMPTY));
        }
    }
}
