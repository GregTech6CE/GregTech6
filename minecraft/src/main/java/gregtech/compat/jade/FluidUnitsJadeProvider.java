package gregtech.compat.jade;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.Accessor;
import snownee.jade.api.fluid.JadeFluidObject;
import snownee.jade.api.view.*;

/** Keep Jade's ordinary GT storage bars on the same unit policy as explicit machine providers. */
public enum FluidUnitsJadeProvider implements IClientExtensionProvider<CompoundTag, FluidView> {
    INSTANCE;

    @Override
    public ResourceLocation getUid() {
        return ResourceLocation.fromNamespaceAndPath("gt6ce", "fluid_units");
    }

    @Override
    public int getDefaultPriority() {
        return -100;
    }

    public List<ViewGroup<CompoundTag>> groups(BlockEntity entity) {
        if (entity == null
                || entity.getLevel() == null
                || !BuiltInRegistries.BLOCK
                        .getKey(entity.getBlockState().getBlock())
                        .getNamespace()
                        .equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE)) return null;
        // Molds and basins report casting content via MoldJadeProvider; hide the always-empty fluid bar.
        if (entity instanceof gregtech.content.blockentity.machine.MoldAutomation.Access) return List.of();
        var handler = gregtech.bridge.capability.BlockCapabilities.fluidHandler(entity, null);
        if (handler == null) return null;
        var tanks = new ArrayList<CompoundTag>();
        for (int i = 0; i < handler.getTanks(); i++) {
            var fluid = handler.getFluidInTank(i);
            long amount = fluid.amount(), capacity = handler.getTankCapacityLong(i);
            if (handler instanceof gregtech.engine.fluid.FluidTankGT tank) {
                amount = tank.getAmount();
                capacity = tank.capacity();
            } else if (handler.getTanks() == 1) {
                var storage = gregtech.engine.fluid.FluidStorageInspection.read(entity, handler);
                amount = storage.amount();
                capacity = storage.capacity();
            }
            if (capacity > 0) tanks.add(FluidView.writeDefault(JadeFluidObject.of(fluid.fluid(), amount), capacity));
        }
        return tanks.isEmpty() ? List.of() : List.of(new ViewGroup<>(tanks));
    }

    @Override
    public List<ClientViewGroup<FluidView>> getClientGroups(Accessor<?> accessor, List<ViewGroup<CompoundTag>> groups) {
        return ClientViewGroup.map(groups, JadeBars::readFluid, null);
    }
}
