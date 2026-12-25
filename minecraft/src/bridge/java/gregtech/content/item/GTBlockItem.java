package gregtech.content.item;

import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
*///?} else {
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
//?}

/**
 * Thin {@link BlockItem} adapter that absorbs 1.20.1 / 1.21.1 use-duration, custom item renderer,
 * component verification, and fluid capability signature differences without holding gameplay
 * fields or state.
 */
public class GTBlockItem extends BlockItem {

    public GTBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

//? if >=1.21.1 {
    /*@Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        int duration = onGetUseDuration(stack, entity);
        return duration >= 0 ? duration : super.getUseDuration(stack, entity);
    }

    @Override
    public void verifyComponentsAfterLoad(ItemStack stack) {
        super.verifyComponentsAfterLoad(stack);
        onVerifyComponentsAfterLoad(stack);
    }
*///?} else {
    @Override
    public int getUseDuration(ItemStack stack) {
        int duration = onGetUseDuration(stack, null);
        return duration >= 0 ? duration : super.getUseDuration(stack);
    }

    @Override
    public void initializeClient(
            java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
        Supplier<Object> renderer = customItemRenderer();
        if (renderer == null) return;
        consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions() {
            @Override
            public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer() {
                return (net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer) renderer.get();
            }
        });
    }

    @Override
    public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(
            ItemStack stack, @Nullable net.minecraft.nbt.CompoundTag nbt) {
        IFluidHandlerItem handler = createFluidHandler(stack);
        if (handler == null) return super.initCapabilities(stack, nbt);
        if (handler instanceof net.minecraftforge.common.capabilities.ICapabilityProvider provider) {
            return provider;
        }
        return new net.minecraftforge.common.capabilities.ICapabilityProvider() {
            private final net.minecraftforge.common.util.LazyOptional<IFluidHandlerItem> optional =
                    net.minecraftforge.common.util.LazyOptional.of(() -> handler);

            @Override
            public <T> net.minecraftforge.common.util.LazyOptional<T> getCapability(
                    net.minecraftforge.common.capabilities.Capability<T> capability,
                    @Nullable net.minecraft.core.Direction side) {
                return capability == net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER_ITEM
                        ? optional.cast()
                        : net.minecraftforge.common.util.LazyOptional.empty();
            }
        };
    }
//?}

    /** Returning {@code >= 0} overrides item use duration across 1.20.1 / 1.21.1. */
    protected int onGetUseDuration(ItemStack stack, @Nullable LivingEntity entity) {
        return -1;
    }

    /**
     * Declares an item fluid capability handler across 1.20.1 / 1.21.1.
     *
     * <p>On 1.20.1 Forge, {@code initCapabilities} exposes non-null handlers as
     * {@code FLUID_HANDLER_ITEM} (returning {@code handler} directly if it already implements
     * {@code ICapabilityProvider}, otherwise wrapping it in a {@code LazyOptional}). On 1.21.1
     * NeoForge, {@code FluidCapabilities} binds this hook during {@code RegisterCapabilitiesEvent}.</p>
     */
    @Nullable
    public IFluidHandlerItem createFluidHandler(ItemStack stack) {
        return null;
    }

    /**
     * Lazy supplier of a client {@code BlockEntityWithoutLevelRenderer} for 1.20.1
     * {@code initializeClient}, or {@code null} for standard baked models.
     *
     * <p>Called during {@code Item} construction on the client; implementations must not read
     * subclass instance fields and must return a lambda so client renderer classes are never
     * loaded on a dedicated server.</p>
     */
    @Nullable
    protected Supplier<Object> customItemRenderer() {
        return null;
    }

    /** Hook invoked on 1.21.1 after item components are loaded; no-op on 1.20.1. */
    protected void onVerifyComponentsAfterLoad(ItemStack stack) {
    }
}
