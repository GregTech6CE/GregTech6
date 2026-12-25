package gregtech.bridge.mixin;

import gregtech.content.item.TooltipItem;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Root {@link Item} bridge mixin forwarding cross-version {@link TooltipItem} hooks (for non-{@link
 * BlockItem} items) without holding gameplay state.
 */
@Mixin(Item.class)
public abstract class ItemHooksMixin {

//? if >=1.21.1 {
    /*@Inject(method = "appendHoverText", at = @At("TAIL"))
    private void gt6ce$appendTooltip(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag,
            CallbackInfo ci) {
        if (!((Object) this instanceof BlockItem) && (Object) this instanceof TooltipItem item) {
            item.appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
        }
    }
*///?} else {
    @Inject(method = "appendHoverText", at = @At("TAIL"))
    private void gt6ce$appendTooltip(
            ItemStack stack,
            @Nullable Level level,
            List<Component> tooltip,
            TooltipFlag flag,
            CallbackInfo ci) {
        if (!((Object) this instanceof BlockItem) && (Object) this instanceof TooltipItem item) {
            item.appendTooltip(stack, level, null, tooltip, flag);
        }
    }
//?}
}
