package gregtech.mixin;

import gregtech.content.cover.CoverDrops;
import gregtech.content.tool.EnchantmentHarvest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public abstract class CoverDropMixin {
    @Redirect(
            method =
                    //? if >=1.21.1 {
                    /*"dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
                    *///?} else {
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
                    //?}
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/level/block/Block;getDrops(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)Ljava/util/List;",
                            remap = true),
            //? if <1.21.1 {
            // Forge adds this overload. Only its call to the vanilla getDrops needs remapping.
            remap = false,
            //?}
            require = 1)
    private static List<ItemStack> gregtech$includeDetachedCovers(
            BlockState state, ServerLevel level, BlockPos pos, BlockEntity owner, Entity breaker, ItemStack tool) {
        var drops = Block.getDrops(state, level, pos, owner, breaker, tool);
        return CoverDrops.appendRemovalDrops(level, pos, owner, breaker, drops);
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
        // One return hook keeps material smelting and cover cleanup from canceling each other.
        var drops = cir.getReturnValue();
        if (entity instanceof net.minecraft.world.entity.player.Player)
            drops = EnchantmentHarvest.smelt(level, tool, drops);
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
