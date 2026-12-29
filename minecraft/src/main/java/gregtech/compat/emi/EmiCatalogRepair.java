package gregtech.compat.emi;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStack;
import gregtech.GregTechConfig.Rule;
import gregtech.bridge.platform.Mc;
import gregtech.bridge.stack.RegistryContext;
import gregtech.bridge.stack.StackData;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.item.CatalogVisibility;
import gregtech.content.item.ElectricToolItem;
import gregtech.content.material.Materials;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import java.util.HashSet;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/** Wraps sidebar fluids and bare electric tools using EMI's public registry API. */
final class EmiCatalogRepair {
    private EmiCatalogRepair() {}

    static void apply(EmiRegistry registry) {
        var presentFluids = new HashSet<Fluid>();
        var presentCreativeTankFluids = new HashSet<Fluid>();
        var assembledElectricTools = new HashSet<Item>();
        var bareElectricTools = new HashSet<Item>();

        // Single read-only scan over EMI's stack list to see what creative/registry indexing populated.
        registry.addEmiStackAfter(EmiStack.of(Items.STONE), stack -> {
            if (stack instanceof CreativeFluidEmiStack) return false;
            var itemStack = stack.getItemStack();
            if (!itemStack.isEmpty()) {
                var item = itemStack.getItem();
                if (item instanceof ElectricToolItem) {
                    if (StackData.hasCustomData(itemStack)) assembledElectricTools.add(item);
                    else bareElectricTools.add(item);
                } else if (CreativeFluidTankData.hasFluid(itemStack)) {
                    var tankFluid = CreativeFluidTankData.readCurrent(itemStack);
                    if (!tankFluid.isEmpty()) presentCreativeTankFluids.add(tankFluid.fluid());
                }
            } else if (stack.getKey() instanceof Fluid fluid && fluid != Fluids.EMPTY && isPlainFluid(stack)) {
                presentFluids.add(fluid);
            }
            return false;
        });

        // Wrap only GT6CE's own fluids in EMI's sidebar; leave vanilla and third-party fluids native.
        var replacedFluids = new HashSet<Fluid>();
        boolean showHidden = Rule.HIDDEN_ITEMS.enabled();
        for (var entry : RegisteredFluids.all().entrySet()) {
            var flEntry = entry.getValue();
            if (flEntry.usesVanillaFluid()) continue;
            if (!showHidden && flEntry.isHidden()) continue;
            Fluid fluid = GTFluids.stillFluid(entry.getKey());
            if (fluid == null || fluid == Fluids.EMPTY || replacedFluids.contains(fluid)) continue;
            var wrapped = new CreativeFluidEmiStack(EmiStack.of(fluid));
            if (presentFluids.contains(fluid)) {
                boolean[] inserted = {false};
                registry.addEmiStackAfter(wrapped, candidate -> {
                    if (inserted[0] || candidate instanceof CreativeFluidEmiStack) return false;
                    if (candidate.getKey() == fluid && candidate.getItemStack().isEmpty() && isPlainFluid(candidate)) {
                        inserted[0] = true;
                        return true;
                    }
                    return false;
                });
                if (!inserted[0]) {
                    registry.addEmiStack(wrapped);
                }
            } else {
                registry.addEmiStack(wrapped);
            }
            replacedFluids.add(fluid);
        }

        registry.removeEmiStacks(stack -> !(stack instanceof CreativeFluidEmiStack)
                && stack.getKey() instanceof Fluid fluid
                && stack.getItemStack().isEmpty()
                && isPlainFluid(stack)
                && replacedFluids.contains(fluid));

        // Keep empty, water, and lava creative fluid tanks together in EMI's sidebar; hide other pre-filled variants.
        registry.removeEmiStacks(stack -> !(stack instanceof CreativeFluidEmiStack)
                && CreativeFluidTankData.hasFluid(stack.getItemStack())
                && !CreativeFluidTankData.isDefaultCatalogTank(stack.getItemStack()));

        // Ensure water and lava creative tanks appear directly after the empty tank even in REGISTERED mode.
        var lookup = RegistryContext.current();
        if (!presentCreativeTankFluids.contains(Fluids.LAVA)) {
            var lavaTank = CreativeFluidTankData.createStack(
                    FluidAmount.of(Fluids.LAVA, CreativeFluidTankData.CANONICAL_AMOUNT), lookup);
            if (!lavaTank.isEmpty()) {
                boolean[] inserted = {false};
                registry.addEmiStackAfter(EmiStack.of(lavaTank), candidate -> {
                    if (inserted[0]) return false;
                    var s = candidate.getItemStack();
                    boolean anchor = presentCreativeTankFluids.contains(Fluids.WATER)
                            ? CreativeFluidTankData.readCurrent(s).fluid() == Fluids.WATER
                            : CreativeFluidTankData.isCreativeTank(s) && !CreativeFluidTankData.hasFluid(s);
                    if (!anchor) return false;
                    inserted[0] = true;
                    return true;
                });
            }
        }
        if (!presentCreativeTankFluids.contains(Fluids.WATER)) {
            var waterTank = CreativeFluidTankData.createStack(
                    FluidAmount.of(Fluids.WATER, CreativeFluidTankData.CANONICAL_AMOUNT), lookup);
            if (!waterTank.isEmpty()) {
                boolean[] inserted = {false};
                registry.addEmiStackAfter(EmiStack.of(waterTank), candidate -> {
                    if (inserted[0]) return false;
                    var s = candidate.getItemStack();
                    if (!CreativeFluidTankData.isCreativeTank(s) || CreativeFluidTankData.hasFluid(s)) return false;
                    inserted[0] = true;
                    return true;
                });
            }
        }

        // In REGISTERED mode (only bare electric tools exist), insert a charged Adamantium stack alongside it.
        for (var item : Mc.items()) {
            if (!(item instanceof ElectricToolItem electric) || electric.isPowerUnitItem()) continue;
            var bare = electric.emptyChassis();
            if (!CatalogVisibility.visible(bare)
                    || assembledElectricTools.contains(electric)
                    || !bareElectricTools.contains(electric)) continue;
            var assembly = gregtech.content.tool.ElectricToolAssembly.byItem(electric);
            var charged = EmiStack.of(
                    assembly != null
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
        return EmiBridge.isPlainFluid(stack);
    }
}
