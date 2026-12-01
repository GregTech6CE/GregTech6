package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LecternBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LecternBlock.class)
public abstract class LecternRemovalDropsMixin {
    @WrapOperation(
            method = "popBook",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"),
            require = 1)
    private boolean gregtech$collectBook(
            Level level, Entity book, Operation<Boolean> spawn, @Local(argsOnly = true) BlockPos lectern) {
        return PlayerBlockHarvest.captureMachineRemovalDrop(level, lectern, book) || spawn.call(level, book);
    }
}
