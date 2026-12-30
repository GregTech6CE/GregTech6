package gregtech.mixin;

import gregtech.content.blockentity.machine.TankBlockEntity;
import gregtech.content.cover.CoverDrops;
import gregtech.content.tool.EnchantmentHarvest;
import gregtech.content.tool.ManualToolHarvest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public abstract class CoverGetDropsMixin {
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
                    "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            require = 1)
    private static void gregtech$coverDrops(
            BlockState state,
            ServerLevel level,
            BlockPos pos,
            BlockEntity owner,
            Entity entity,
            ItemStack tool,
            CallbackInfoReturnable<List<ItemStack>> cir) {
        // GT6 converts tool drops before material smelting; keep cover cleanup last.
        var drops = cir.getReturnValue();
        if (entity instanceof Player) {
            drops = ManualToolHarvest.convertDrops(state, tool, drops);
            drops = EnchantmentHarvest.smelt(level, tool, drops);
        }
        cir.setReturnValue(CoverDrops.capture(state, level, owner, drops));
    }

    @Inject(
            method =
                    "getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)Ljava/util/List;",
            at = @At("RETURN"),
            cancellable = true,
            require = 1)
    private static void gregtech$coverDropsWithoutTool(
            BlockState state,
            ServerLevel level,
            BlockPos pos,
            BlockEntity owner,
            CallbackInfoReturnable<List<ItemStack>> cir) {
        cir.setReturnValue(CoverDrops.capture(state, level, owner, cir.getReturnValue()));
    }
}
