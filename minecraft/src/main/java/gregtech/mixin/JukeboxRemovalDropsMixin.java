package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(JukeboxBlockEntity.class)
public abstract class JukeboxRemovalDropsMixin {
    @WrapOperation(method =
            //? if >=1.21.1 {
            /*"popOutTheItem",
            *///?} else {
            "popOutRecord",
            //?}
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/Level;addFreshEntity(Lnet/minecraft/world/entity/Entity;)Z"), require = 1)
    private boolean gregtech$collectRecord(Level level, Entity record, Operation<Boolean> spawn) {
        var jukebox = (JukeboxBlockEntity) (Object) this;
        return PlayerBlockHarvest.captureMachineRemovalDrop(level, jukebox.getBlockPos(), record) || spawn.call(level, record);
    }
}
