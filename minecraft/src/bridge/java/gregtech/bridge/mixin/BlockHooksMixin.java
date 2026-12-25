package gregtech.bridge.mixin;

import gregtech.content.block.TooltipBlock;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Root {@link Block} bridge mixin forwarding cross-version {@link TooltipBlock} hooks without
 * holding gameplay state.
 */
@Mixin(Block.class)
public abstract class BlockHooksMixin {

//? if >=1.21.1 {
    /*@Inject(method = "appendHoverText", at = @At("TAIL"))
    private void gt6ce$appendBlockTooltip(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltip,
            TooltipFlag flag,
            CallbackInfo ci) {
        if ((Object) this instanceof TooltipBlock block) {
            block.appendTooltip(stack, context.level(), context.registries(), tooltip, flag);
        }
    }
*///?} else {
    @Inject(method = "appendHoverText", at = @At("TAIL"))
    private void gt6ce$appendBlockTooltip(
            ItemStack stack,
            @Nullable BlockGetter level,
            List<Component> tooltip,
            TooltipFlag flag,
            CallbackInfo ci) {
        if ((Object) this instanceof TooltipBlock block) {
            block.appendTooltip(stack, level, null, tooltip, flag);
        }
    }
//?}
}
