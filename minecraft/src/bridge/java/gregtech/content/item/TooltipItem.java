package gregtech.content.item;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * Cross-version item tooltip capability dispatched from root {@code Item} / {@code BlockItem}
 * bridge mixins without requiring thin item subclasses to duplicate {@code appendHoverText}.
 */
public interface TooltipItem {

    /** Appends item tooltip lines when registry lookup access may also be required on 1.21.1. */
    default void appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            @Nullable HolderLookup.Provider registries,
            List<Component> tooltip,
            TooltipFlag flag) {
        appendTooltip(stack, level, tooltip, flag);
    }

    /** Appends item tooltip lines across 1.20.1 / 1.21.1. */
    default void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {}
}
