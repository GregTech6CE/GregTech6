package gregtech.platform.forge.fluid;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.item.FluidDisplayItemLike;
import gregtech.content.registry.GTFluidType;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.Fluid;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** Item proxy for each GT6 fluid that carries tooltip data and acts as a fluid container. */
public class FluidItem extends Item implements FluidDisplayItemLike {
    private final RegisteredFluids.FluidEntry fluidEntry;

    public FluidItem(RegisteredFluids.FluidEntry fluidEntry, Properties properties) {
        super(properties);
        this.fluidEntry = fluidEntry;
    }

    @Override
    public net.minecraft.world.InteractionResult onItemUseFirst(
            ItemStack stack, net.minecraft.world.item.context.UseOnContext context) {
        return gregtech.engine.fluid.FluidDisplayInteraction.useFirst(stack, context);
    }

    @Override
    public RegisteredFluids.FluidEntry fluidEntry() {
        return fluidEntry;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (gregtech.engine.fluid.FluidDisplayBinding.hasPayload(stack)) {
            var fluid = gregtech.engine.fluid.FluidDisplayBinding.resolve(stack, null);
            if (!fluid.isEmpty()) {
                // entryForFluid, not FluidStack#getDisplayName: the display name does not carry the
                // GT6 metadata. Resolve the GT6 entry of the fluid the payload actually carries.
                var entry = gregtech.content.registry.GTFluids.entryForFluid(fluid.fluid());
                if (entry == null) return fluid.displayName();
                String path = gregtech.content.registry.GTFluids.sanitizePath(entry.registryName());
                return GTFluidType.describe(entry, path);
            }
        }
        String path = RegisteredFluids.sanitizePath(fluidEntry.registryName());
        return GTFluidType.describe(fluidEntry, path);
    }

    /** Display carriers are not drinks: using one never consumes the stack or a bottle. */
    @Override
    public net.minecraft.world.InteractionResultHolder<ItemStack> use(
            net.minecraft.world.level.Level level,
            net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        return net.minecraft.world.InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        var actual = gregtech.engine.fluid.FluidDisplayBinding.resolve(stack, null);
        long amount = gregtech.engine.fluid.FluidDisplayBinding.hasPayload(stack) ? actual.amount() : 0;
        tooltip.addAll(GTFluidType.describeTooltip(actual, amount, flag.isAdvanced()));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        var entry = fluidEntry;
        if (gregtech.engine.fluid.FluidDisplayBinding.hasPayload(stack)) {
            var actual = gregtech.engine.fluid.FluidDisplayBinding.resolve(stack, null);
            entry = actual.isEmpty() ? null : gregtech.content.registry.GTFluids.entryForFluid(actual.fluid());
            if (entry == null) return false;
        }
        if (entry.glint()) return true;
        if (entry.registryName().startsWith("potion.")) return true;
        GTMaterial material = resolveMaterial(entry);
        return material.isValid()
                && (material.has(MaterialProperty.MAGICAL) || material.has(MaterialProperty.ANTIMATTER));
    }

    private GTMaterial resolveMaterial(RegisteredFluids.FluidEntry fluidEntry) {
        if (fluidEntry.materialKey() != null) {
            return GTMaterialRegistry.get(fluidEntry.materialKey()).resolve();
        }
        if (fluidEntry.registryName().startsWith("molten.")) {
            return GTMaterialRegistry.get(fluidEntry.registryName().substring("molten.".length()))
                    .resolve();
        }
        return GTMaterialRegistry.get("NULL");
    }

    @Override
    public @Nullable ICapabilityProvider initCapabilities(ItemStack stack, @Nullable CompoundTag nbt) {
        return new FluidHandler(stack);
    }

    /** Inexhaustible per-stack source; this handler does not check player permissions or consume its carrier. */
    private static class FluidHandler implements IFluidHandlerItem, ICapabilityProvider {
        private final ItemStack container;
        private final net.minecraftforge.common.util.LazyOptional<IFluidHandlerItem> holder;

        FluidHandler(ItemStack container) {
            this.container = container;
            this.holder = net.minecraftforge.common.util.LazyOptional.of(() -> this);
        }

        private Fluid resolveFluid() {
            var fluid = gregtech.engine.fluid.FluidDisplayBinding.resolve(container, null);
            return fluid.isEmpty() ? null : fluid.fluid();
        }

        private FluidStack contents(int amount) {
            var fluid = gregtech.engine.fluid.FluidDisplayBinding.resolve(container, null);
            return gregtech.bridge.fluid.FluidCompat.toNative(fluid.withAmount(amount));
        }

        @Override
        public @NotNull ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @NotNull
        @Override
        public FluidStack getFluidInTank(int tank) {
            Fluid resolvedFluid = resolveFluid();
            if (resolvedFluid == null) return FluidStack.EMPTY;
            return contents(Integer.MAX_VALUE);
        }

        @Override
        public int getTankCapacity(int tank) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int tank, @NotNull FluidStack stack) {
            Fluid resolvedFluid = resolveFluid();
            return resolvedFluid != null && stack.getFluid() == resolvedFluid;
        }

        @Override
        public int fill(FluidStack resource, FluidAction action) {
            return 0;
        }

        @NotNull
        @Override
        public FluidStack drain(FluidStack resource, FluidAction action) {
            Fluid resolvedFluid = resolveFluid();
            if (resolvedFluid == null
                    || !gregtech.engine.fluid.FluidDisplayBinding.resolve(container, null)
                            .sameFluid(gregtech.bridge.fluid.FluidCompat.fromNative(resource))) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }

        @NotNull
        @Override
        public FluidStack drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return FluidStack.EMPTY;
            Fluid resolvedFluid = resolveFluid();
            if (resolvedFluid == null) return FluidStack.EMPTY;
            return contents(maxDrain);
        }

        @Override
        public @NotNull <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
                @NotNull net.minecraftforge.common.capabilities.Capability<T> cap,
                @Nullable net.minecraft.core.Direction side) {
            if (cap == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER_ITEM) {
                return holder.cast();
            }
            return net.minecraftforge.common.util.LazyOptional.empty();
        }
    }
}
