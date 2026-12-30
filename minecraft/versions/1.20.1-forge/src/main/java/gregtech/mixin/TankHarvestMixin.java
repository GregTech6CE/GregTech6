package gregtech.mixin;

import gregtech.content.blockentity.machine.TankBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Defers tank resource drops while an auto-output delivery is settling so receiver-triggered breaks keep exact fluid. */
@Mixin(Block.class)
public abstract class TankHarvestMixin {
    // A getDrops query alone may just be a preview. Defer only actual dropResources calls.
    @Inject(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("HEAD"),
            cancellable = true,
            require = 1)
    private static void gregtech$deferTankHarvestWithoutTool(
            BlockState state, LevelAccessor level, BlockPos pos, BlockEntity owner, CallbackInfo ci) {
        if (owner instanceof TankBlockEntity tank && tank.deliveringFluid()) {
            var location = pos.immutable();
            tank.deferHarvest(() -> Block.dropResources(state, level, location, owner));
            ci.cancel();
        }
    }

    @Inject(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
            at = @At("HEAD"),
            remap = false,
            cancellable = true,
            require = 1)
    private static void gregtech$deferTankHarvest(
            BlockState state,
            Level level,
            BlockPos pos,
            BlockEntity owner,
            Entity breaker,
            ItemStack tool,
            boolean dropXp,
            CallbackInfo ci) {
        if (owner instanceof TankBlockEntity tank && tank.deliveringFluid()) {
            var location = pos.immutable();
            var held = tool.copy();
            tank.deferHarvest(() -> Block.dropResources(state, level, location, owner, breaker, held, dropXp));
            ci.cancel();
        }
    }
}
