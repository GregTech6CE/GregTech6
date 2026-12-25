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
 * Root {@link BlockItem} bridge mixin forwarding {@link TooltipItem} at {@code TAIL} so block
 * tooltip lines always precede block-item tooltip lines across 1.20.1 / 1.21.1.
 */
@Mixin(BlockItem.class)
public abstract class BlockItemHooksMixin {

//? if >=1.21.1 {
    /*@Inject(method = "appendHoverText", at = @At("TAIL"))
    private void gt6ce$appendBlockItemTooltip(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag,
            CallbackInfo ci) {
        if ((Object) this instanceof TooltipItem item) {
            item.appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
        }
    }
*///?} else {
    @Inject(method = "appendHoverText", at = @At("TAIL"))
    private void gt6ce$appendBlockItemTooltip(
            ItemStack stack,
            @Nullable Level level,
            List<Component> tooltip,
            TooltipFlag flag,
            CallbackInfo ci) {
        if ((Object) this instanceof TooltipItem item) {
            item.appendTooltip(stack, level, null, tooltip, flag);
        }
    }
//?}
}
