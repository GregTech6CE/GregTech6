package gregtech.content.recipe;
import gregtech.api.material.GTMaterial;
import gregtech.engine.fluid.MaterialFluidUnits;
import gregtech.engine.recipe.UnitConversion;
import gregtech.engine.addon.AddonMaterials;
import gregtech.engine.material.GTMaterialRegistry;
import gregtech.content.registry.GTFluids;
import net.minecraft.core.registries.BuiltInRegistries;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.FluidStack;
*///?} else {
import net.minecraftforge.fluids.FluidStack;
//?}
/** Opt-in original-unit adapter. Unsupported/mismatched bindings never silently fall back. */
public final class OreFluidBindingAdapter {
 private OreFluidBindingAdapter() {}
 public static FluidStack liquid(GTMaterial material,long sourceAmount,boolean roundUp) {
  if (material==null||!material.isValid()||AddonMaterials.owns(material))return FluidStack.EMPTY;
  material=material.resolve();
  return sourceLiquid(material.getId(),material.getName(),sourceAmount,roundUp);
 }
 /** A source material need not have a port item/material object when its exact builtin fluid exists.
  * Only the reviewed ID/name binding table can resolve here; never infer an arbitrary fluid alias.
  */
 static FluidStack sourceLiquid(int sourceId,String sourceName,long sourceAmount,boolean roundUp) {
  var material=GTMaterialRegistry.get(sourceId);
  if (!material.isValid()||!material.getName().equals(sourceName))return FluidStack.EMPTY;
  var b=MaterialFluidUnits.explicit(material,"liquid").orElse(null);
  int mb=b==null?-1:UnitConversion.fluidAmount(
      b.referenceUnits(),b.referenceMillibuckets(),sourceAmount,roundUp);
  if (b==null||mb<=0)return FluidStack.EMPTY;
  var stack=GTFluids.stack(b.fluidField(),mb);
  if (stack==null||stack.isEmpty())return FluidStack.EMPTY;
  var key=BuiltInRegistries.FLUID.getKey(stack.getFluid());
  String nativePath=switch (b.fluidField()) {
   case "GenMolten_Wax" -> "molten_wax";
   case "GenMolten_WaxBee" -> "molten_waxbee";
   case "GenMolten_WaxParaffin" -> "molten_waxparaffin";
   case "GenMolten_WaxPlant" -> "molten_waxplant";
   case "Mercury" -> "mercury";
   default -> throw new IllegalStateException("No reviewed native identity: "+b.fluidField());
  };
  var entry=gregtech.content.data.RegisteredFluids.get(b.fluidField());
  if (entry==null||!gregtech.content.data.RegisteredFluids.isBuiltInDefinition(entry)||!entry.registryName().equals(b.registryName()))
   throw new IllegalStateException("Reviewed source catalog identity mismatch: "+b);
  if (!key.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)||!key.getPath().equals(nativePath))
   throw new IllegalStateException("Reviewed source fluid binding identity mismatch: "+b+" -> "+key);
  return stack;
 }
}
