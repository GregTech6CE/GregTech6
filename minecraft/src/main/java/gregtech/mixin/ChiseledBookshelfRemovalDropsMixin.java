package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChiseledBookShelfBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChiseledBookShelfBlock.class)
public abstract class ChiseledBookshelfRemovalDropsMixin {
    @WrapOperation(
            method = "onRemove",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/Containers;dropItemStack(Lnet/minecraft/world/level/Level;DDDLnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private void gregtech$withBookshelfSource(
            Level level,
            double x,
            double y,
            double z,
            ItemStack book,
            Operation<Void> drop,
            @Local(argsOnly = true) BlockPos shelf) {
        PlayerBlockHarvest.withRemovalDropSource(level, shelf, () -> drop.call(level, x, y, z, book));
    }
}
