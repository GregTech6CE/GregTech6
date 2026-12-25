package gregtech.content.block;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;

/**
 * Cross-version block tooltip capability dispatched from {@code BlockHooksMixin} without
 * duplicating {@code Block#appendHoverText} across block subclasses.
 */
public interface TooltipBlock {

    /** Appends block tooltip lines when registry lookup access may also be required on 1.21.1. */
    default void appendTooltip(
            ItemStack stack,
            @Nullable BlockGetter level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends block tooltip lines across 1.20.1 / 1.21.1. */
    default void appendTooltip(
            ItemStack stack, @Nullable BlockGetter level, List<Component> tooltip, TooltipFlag flag) {}
}
