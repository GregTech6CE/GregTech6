package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Double plants publish before the ordinary playerDestroy callback, on both loaders. */
@Mixin(DoublePlantBlock.class)
public abstract class DoublePlantHarvestMixin {
    @WrapOperation(
            method = "playerWillDestroy",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/DoublePlantBlock;dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private void gregtech$publishPlantDrops(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockEntity owner,
            Entity breaker,
            ItemStack tool,
            Operation<Void> publish) {
        if (level instanceof ServerLevel server && breaker instanceof Player player) {
            PlayerBlockHarvest.prepareEarlyPlantDrops(server, pos, state, player);
            PlayerBlockHarvest.publishPlayerHarvest(
                    level, pos, player, () -> publish.call(state, level, pos, owner, breaker, tool));
        } else {
            publish.call(state, level, pos, owner, breaker, tool);
        }
    }
}
