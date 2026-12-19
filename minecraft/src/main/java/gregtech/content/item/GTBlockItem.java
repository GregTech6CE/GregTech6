package gregtech.content.item;

import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.List;
import java.util.function.Supplier;

/**
 * Thin {@link BlockItem} adapter that absorbs 1.20.1 / 1.21.1 tooltip signature differences
 * without holding gameplay fields or state.
 */
public class GTBlockItem extends BlockItem {

    public GTBlockItem(Block block, Properties properties) {
        super(block, properties);
    }

//? if >=1.21.1 {
    /*@Override
    public void appendHoverText(ItemStack stack, TooltipContext context,
            List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
    }

    @Override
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
    public void appendHoverText(ItemStack stack, @Nullable Level level,
            List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        appendTooltip(stack, level, null, tooltip, flag);
    }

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
//?}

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

    /** Returns custom block-item use duration in ticks, or negative to delegate to vanilla defaults. */
    protected int onGetUseDuration(ItemStack stack, @Nullable LivingEntity entity) {
        return -1;
    }

    /** Appends block-item tooltip lines when registry lookup access may also be required on 1.21.1. */
    protected void appendTooltip(ItemStack stack, @Nullable Level level,
            @Nullable HolderLookup.Provider registries, List<Component> tooltip, TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends block-item tooltip lines across 1.20.1 / 1.21.1. */
    protected void appendTooltip(ItemStack stack, @Nullable Level level,
            List<Component> tooltip, TooltipFlag flag) {
    }

    /** Hook invoked on 1.21.1 after item components are loaded; no-op on 1.20.1. */
    protected void onVerifyComponentsAfterLoad(ItemStack stack) {
    }
}
