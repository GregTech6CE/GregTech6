package gregtech.content.item;

import gregtech.api.material.GTMaterial;
import gregtech.api.material.MaterialProperty;
import gregtech.bridge.item.GTItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluidType;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.FluidDisplayBinding;
import gregtech.engine.fluid.FluidDisplayInteraction;
import gregtech.engine.fluid.GTFluidHandlerItem;
import gregtech.engine.material.GTMaterialRegistry;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** Shared fluid display item carrying tooltip data and an inexhaustible source fluid handler. */
public final class FluidDisplayItem extends GTItem implements FluidDisplayItemLike, TooltipItem {
    private final RegisteredFluids.FluidEntry fluidEntry;

    public FluidDisplayItem(RegisteredFluids.FluidEntry fluidEntry, Properties properties) {
        super(properties);
        this.fluidEntry = fluidEntry;
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        return FluidDisplayInteraction.useFirst(stack, context);
    }

    @Override
    public RegisteredFluids.FluidEntry fluidEntry() {
        return fluidEntry;
    }

    @Override
    public Component getName(ItemStack stack) {
        if (FluidDisplayBinding.hasPayload(stack)) {
            var fluid = FluidDisplayBinding.resolveCurrent(stack);
            if (!fluid.isEmpty()) {
                // entryForFluid, not FluidStack#getDisplayName: the display name does not carry the
                // GT6 metadata. Resolve the GT6 entry of the fluid the payload actually carries.
                var entry = GTFluids.entryForFluid(fluid.fluid());
                if (entry == null) return fluid.displayName();
                String path = GTFluids.sanitizePath(entry.registryName());
                return GTFluidType.describe(entry, path);
            }
        }
        String path = RegisteredFluids.sanitizePath(fluidEntry.registryName());
        return GTFluidType.describe(fluidEntry, path);
    }

    /** Display carriers are not drinks: using one never consumes the stack or a bottle. */
    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        return InteractionResultHolder.pass(player.getItemInHand(hand));
    }

    @Override
    public void appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        var actual = FluidDisplayBinding.resolve(stack, registries);
        long amount = FluidDisplayBinding.hasPayload(stack) ? actual.amount() : 0;
        tooltip.addAll(GTFluidType.describeTooltip(actual, amount, flag.isAdvanced()));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        var entry = fluidEntry;
        if (FluidDisplayBinding.hasPayload(stack)) {
            var actual = FluidDisplayBinding.resolveCurrent(stack);
            entry = actual.isEmpty() ? null : GTFluids.entryForFluid(actual.fluid());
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
    public GTFluidHandlerItem createFluidHandler(ItemStack stack) {
        return new InexhaustibleFluidHandler(stack);
    }

    /** Inexhaustible per-stack source; this handler does not check player permissions or consume its carrier. */
    private static final class InexhaustibleFluidHandler implements GTFluidHandlerItem {
        private final ItemStack container;

        InexhaustibleFluidHandler(ItemStack container) {
            this.container = container;
        }

        @Override
        public ItemStack getContainer() {
            return container;
        }

        @Override
        public int getTanks() {
            return 1;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            FluidAmount fluid = FluidDisplayBinding.resolveCurrent(container);
            return fluid.isEmpty() ? FluidAmount.EMPTY : fluid.withAmount(Integer.MAX_VALUE);
        }

        @Override
        public int getTankCapacity(int tank) {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean isFluidValid(int tank, FluidAmount stack) {
            if (stack == null || stack.isEmpty()) return false;
            FluidAmount resolved = FluidDisplayBinding.resolveCurrent(container);
            return !resolved.isEmpty() && stack.fluid() == resolved.fluid();
        }

        @Override
        public int fill(FluidAmount resource, FluidAction action) {
            return 0;
        }

        @Override
        public FluidAmount drain(FluidAmount resource, FluidAction action) {
            if (resource == null || resource.isEmpty()) return FluidAmount.EMPTY;
            FluidAmount resolved = FluidDisplayBinding.resolveCurrent(container);
            if (resolved.isEmpty() || !resolved.sameFluid(resource)) return FluidAmount.EMPTY;
            return drain(resource.amountInt(), action);
        }

        @Override
        public FluidAmount drain(int maxDrain, FluidAction action) {
            if (maxDrain <= 0) return FluidAmount.EMPTY;
            FluidAmount resolved = FluidDisplayBinding.resolveCurrent(container);
            return resolved.isEmpty() ? FluidAmount.EMPTY : resolved.withAmount(maxDrain);
        }
    }
}
