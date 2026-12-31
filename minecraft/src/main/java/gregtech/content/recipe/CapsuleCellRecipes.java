package gregtech.content.recipe;

import gregtech.bridge.platform.Mc;
import gregtech.content.data.*;
import gregtech.engine.fluid.PortableFluidContainerSpec;
import gregtech.engine.material.ItemMaterialRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** capcellcon is a 1/9 U placeable vessel, not a second flat material item.
 * The forty variants all inherit EXTRUDER; only waxes, Plastic, Tin, TinAlloy and Aluminium inherit EXTRUDER_SIMPLE. */
public final class CapsuleCellRecipes {
    private CapsuleCellRecipes() {}

    public static int register() {
        // SourceExtruderRecipes registers native capsule forms together with the complete prefix matrix.
        return 0;
    }

    public static boolean simpleExtrusion(PortableFluidContainerSpec spec) {
        // Keep legacy/extension choices; the imported source profile supplies positive evidence only.
        return gregtech.engine.material.MaterialInfoRegistry.hasProcessingFlag(
                        spec.material(), gregtech.engine.material.MaterialProcessingFlag.EXTRUDABLE_SIMPLE)
                || spec.id().startsWith("cell_wax")
                || switch (spec.id()) {
                    case "cell_plastic", "cell_tin", "cell_tin_alloy", "cell_aluminium" -> true;
                    default -> false;
                };
    }
    /** RecipeMapHandlerPrefixForging.getCosts / OreDictMaterial.getWeight, at 96 GU/t. */
    public static long hotExtrusionTicks(gregtech.api.material.GTMaterial material, long units) {
        return ExtrusionWorkRules.hotExtrusionTicks(material, units);
    }

    /** RecipeMapShredder: an empty capcellcon recovers 1/9 U; a filled one is never recyclable. */
    public static int registerRecycling() {
        int count = 0;
        for (var spec : PortableFluidContainerSpec.values())
            if (spec.shapeId().equals("cell")) {
                var input =
                        new ItemStack(Mc.item(ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_" + spec.id())));
                var composition =
                        ItemMaterialRegistry.recoverableComposition(input).orElse(null);
                if (composition == null
                        || composition.components().size() != 1
                        || composition.material().resolve() != spec.material().resolve()) continue;
                var plan = MaterialRecoveryRules.planShredderStatic(
                        composition, MachineRecipeMaps.Shredder.itemOutputSlots);
                var proof = new RecoveryInputProof(input.getItem(), composition.components());
                var recipe = ShredderRecovery.bind(input, plan, proof);
                if (recipe == null) continue;
                recipe.withSource("recovery:capsule");
                if (RecoveryRecipePublisher.publish(
                                MachineRecipeMaps.Shredder, RecoveryRecipePublisher.explicit(recipe, "capsule-cell"))
                        != null) count++;
            }
        return count;
    }
}
