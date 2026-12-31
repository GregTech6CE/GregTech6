package gregtech.mixin;

import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverDrops;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Block.class)
public abstract class CoverDropMixin {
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

    @Redirect(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
                            remap = true),
            // Forge adds this overload. Only its call to the vanilla getDrops needs remapping.
            remap = false,
            require = 1)
    private static List<ItemStack> gregtech$includeDetachedCovers(
            BlockState state, ServerLevel level, BlockPos pos, BlockEntity owner, Entity breaker, ItemStack tool) {
        var drops = Block.getDrops(state, level, pos, owner, breaker, tool);
        return CoverDrops.appendRemovalDrops(level, pos, owner, breaker, drops);
    }
}
