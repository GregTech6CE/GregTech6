package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Uses a block drop's source position even when the item spawns on the other side of a face. */
@Mixin(Block.class)
public abstract class BlockRemovalDropsMixin {
    @WrapMethod(
            method =
                    "popResource(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/item/ItemStack;)V",
            require = 1)
    private static void gregtech$withDropSource(Level level, BlockPos source, ItemStack stack, Operation<Void> spawn) {
        PlayerBlockHarvest.withRemovalDropSource(level, source, () -> spawn.call(level, source, stack));
    }

    @WrapMethod(method = "popResourceFromFace", require = 1)
    private static void gregtech$withFaceDropSource(
            Level level, BlockPos source, Direction face, ItemStack stack, Operation<Void> spawn) {
        PlayerBlockHarvest.withRemovalDropSource(level, source, () -> spawn.call(level, source, face, stack));
    }

    @WrapOperation(
            method =
                    "popResource(Lnet/minecraft/world/level/Level;Ljava/util/function/Supplier;Lnet/minecraft/world/item/ItemStack;)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1)
    private static boolean gregtech$deferMachineRemovalDrop(Level level, Entity entity, Operation<Boolean> spawn) {
        return PlayerBlockHarvest.captureSourcedRemovalDrop(level, entity) || spawn.call(level, entity);
    }
}
