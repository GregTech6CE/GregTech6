package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.content.data.GregTechTags;
import gregtech.content.item.CatalogVisibility;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluidItems;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.stack.StackData;
import gregtech.platform.Mc;
import java.util.HashSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Wraps GT fluid displays, native fluids, and bare electric tools using EMI's public registry API. */
final class EmiCatalogRepair {
    private EmiCatalogRepair() {}

    static void apply(EmiRegistry registry) {
        var presentDisplayItems = new HashSet<Item>();
        var presentNativeFluids = new HashSet<Fluid>();
        var assembledElectricTools = new HashSet<Item>();
        var bareElectricTools = new HashSet<Item>();

        // Single read-only scan over EMI's stack list to see what creative/registry indexing populated.
        registry.addEmiStackAfter(EmiStack.of(Items.STONE), stack -> {
            if (stack instanceof FluidDisplayEmiStack || stack instanceof NativeFluidEmiStack) return false;
            var itemStack = stack.getItemStack();
            if (!itemStack.isEmpty()) {
                var item = itemStack.getItem();
                if (item instanceof FluidDisplayItemLike) presentDisplayItems.add(item);
                if (item instanceof ElectricToolItem) {
                    if (StackData.hasCustomData(itemStack)) assembledElectricTools.add(item);
                    else bareElectricTools.add(item);
                }
            } else if (stack.getKey() instanceof Fluid fluid && fluid != Fluids.EMPTY && isPlainFluid(stack)) {
                presentNativeFluids.add(fluid);
            }
            return false;
        });

        // Wrap GT and addon fluid display items in place and collect fluids represented by gt6ce displays.
        var genericDisplay = GTFluidItems.generic();
        var lavaDisplayId =
                ResourceLocation.fromNamespaceAndPath(GregTechIdentity.REGISTRY_NAMESPACE, "fluid_item_lava");
        var representedGtFluids = new HashSet<Fluid>();
        for (var item : Mc.items()) {
            if (!(item instanceof FluidDisplayItemLike displayItem) || item == genericDisplay) continue;
            var itemId = BuiltInRegistries.ITEM.getKey(item);
            if (lavaDisplayId.equals(itemId) || displayItem.fluidEntry().isVanillaLava()) continue;
            var rawStack = new ItemStack(item);
            if (!CatalogVisibility.visible(rawStack)) continue;
            var fluid = FluidDisplayBinding.resolveCurrent(rawStack);
            if (fluid.isEmpty()) continue;
            var resolvedFluid = fluid.getFluid();
            if (GregTechIdentity.REGISTRY_NAMESPACE.equals(itemId.getNamespace())
                    && resolvedFluid != Fluids.WATER
                    && resolvedFluid != Fluids.LAVA) {
                representedGtFluids.add(resolvedFluid);
            }
            var wrapped = new FluidDisplayEmiStack(
//? if >=1.21.1 {
                    /*EmiStack.of(resolvedFluid, fluid.getComponentsPatch(), fluid.getAmount()),
*///?} else {
                    EmiStack.of(resolvedFluid, fluid.getTag(), fluid.getAmount()),
//?}
                    EmiStack.of(rawStack),
                    true);
            if (presentDisplayItems.contains(item)) {
                boolean[] inserted = {false};
                registry.addEmiStackAfter(wrapped, candidate -> {
                    if (inserted[0]
                            || candidate instanceof FluidDisplayEmiStack
                            || candidate instanceof NativeFluidEmiStack) return false;
                    var stack = candidate.getItemStack();
                    if (stack.isEmpty() || stack.getItem() != item) return false;
                    inserted[0] = true;
                    return true;
                });
                if (!inserted[0]) registry.addEmiStack(wrapped);
            } else {
                registry.addEmiStack(wrapped);
            }
        }

        registry.removeEmiStacks(stack -> !(stack instanceof FluidDisplayEmiStack)
                && !(stack instanceof NativeFluidEmiStack)
                && stack.getItemStack().getItem() instanceof FluidDisplayItemLike);
        registry.removeEmiStacks(stack -> !(stack instanceof FluidDisplayEmiStack)
                && !(stack instanceof NativeFluidEmiStack)
                && stack.getKey() instanceof Fluid fluid
                && stack.getItemStack().isEmpty()
                && representedGtFluids.contains(fluid)
                && GregTechIdentity.REGISTRY_NAMESPACE.equals(stack.getId().getNamespace()));

        // Wrap vanilla and third-party fluids already indexed in EMI's sidebar in place.
        var replacedNativeFluids = new HashSet<Fluid>();
        for (var fluid : BuiltInRegistries.FLUID) {
            if (fluid == Fluids.EMPTY
                    || representedGtFluids.contains(fluid)
                    || !presentNativeFluids.contains(fluid)) continue;
            var wrapped = new NativeFluidEmiStack(EmiStack.of(fluid));
            boolean[] inserted = {false};
            registry.addEmiStackAfter(wrapped, candidate -> {
                if (inserted[0]
                        || candidate instanceof NativeFluidEmiStack
                        || candidate instanceof FluidDisplayEmiStack) return false;
                if (candidate.getKey() == fluid && candidate.getItemStack().isEmpty() && isPlainFluid(candidate)) {
                    inserted[0] = true;
                    return true;
                }
                return false;
            });
            if (inserted[0]) replacedNativeFluids.add(fluid);
        }

        registry.removeEmiStacks(stack -> !(stack instanceof NativeFluidEmiStack)
                && !(stack instanceof FluidDisplayEmiStack)
                && stack.getKey() instanceof Fluid fluid
                && stack.getItemStack().isEmpty()
                && isPlainFluid(stack)
                && replacedNativeFluids.contains(fluid));

        // In REGISTERED mode (only bare electric tools exist), insert a charged Adamantium stack alongside it.
        for (var item : Mc.items()) {
            if (!(item instanceof ElectricToolItem electric) || electric.isPowerUnitItem()) continue;
            var bare = electric.emptyChassis();
            if (!CatalogVisibility.visible(bare)
                    || assembledElectricTools.contains(electric)
                    || !bareElectricTools.contains(electric)) continue;
            var assembly = gregtech.content.tool.ElectricToolAssembly.byItem(electric);
            var charged = EmiStack.of(assembly != null
                    ? electric.assembledCharged(Materials.Adamantium, assembly.defaultBattery())
                    : electric.assembledCharged(Materials.Adamantium, electric.defaultCapacity()));
            boolean[] inserted = {false};
            registry.addEmiStackAfter(charged, candidate -> {
                if (inserted[0]) return false;
                var stack = candidate.getItemStack();
                if (stack.isEmpty() || stack.getItem() != electric || StackData.hasCustomData(stack)) return false;
                inserted[0] = true;
                return true;
            });
        }
    }

    private static boolean isPlainFluid(EmiStack stack) {
//? if >=1.21.1 {
        /*return stack.getComponentChanges().isEmpty();
*///?} else {
        return !stack.hasNbt();
//?}
    }
}
