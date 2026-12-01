package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gregtech.content.cover.CoverDrops;
import gregtech.content.tool.EnchantmentHarvest;
import gregtech.content.tool.PlayerBlockHarvest;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
//? if >=1.21.1 {
/*import net.minecraft.world.entity.item.ItemEntity;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Block.class)
public abstract class CoverDropMixin {
    @WrapMethod(
            method =
                    //? if >=1.21.1 {
                    /*"dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
                    *///?} else {
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
                    remap = false,
                    //?}
            require = 1)
    private static void gregtech$publishDrops(BlockState state, Level level, BlockPos pos,
            BlockEntity owner, Entity breaker, ItemStack tool,
            //? if <1.21.1 {
            boolean dropXp,
            //?}
            Operation<Void> publish) {
        PlayerBlockHarvest.publishDrops(state, level, pos, breaker, () ->
                //? if >=1.21.1 {
                /*publish.call(state, level, pos, owner, breaker, tool));
                *///?} else {
                publish.call(state, level, pos, owner, breaker, tool, dropXp));
                //?}
    }

    //? if >=1.21.1 {
    /*@WrapOperation(
            method =
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
            at = @At(value = "INVOKE", remap = false,
                    target = "Lnet/neoforged/neoforge/common/CommonHooks;handleBlockDrops(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Ljava/util/List;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private static void gregtech$publishFinalDropEvent(ServerLevel level, BlockPos pos, BlockState state,
            BlockEntity owner, List<ItemEntity> drops, Entity breaker, ItemStack tool, Operation<Void> publish) {
        PlayerBlockHarvest.publishDropEvent(drops, () -> publish.call(level, pos, state, owner, drops, breaker, tool));
    }
    *///?}

    @Inject(
            method =
                    //? if >=1.21.1 {
                    /*"dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;)V",
                    *///?} else {
                    "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Z)V",
                    remap = false,
                    //?}
            at = @At("HEAD"),
            cancellable = true,
            require = 1)
    private static void gregtech$deferMachineLoot(
            BlockState state, Level level, BlockPos pos, BlockEntity owner, Entity breaker, ItemStack tool,
            //? if <1.21.1 {
            boolean dropXp,
            //?}
            CallbackInfo ci) {
        if (PlayerBlockHarvest.defersMachineLoot(level, pos, state, owner, breaker)) ci.cancel();
    }

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void gregtech$deferMachineLootWithoutOwner(BlockState state, Level level, BlockPos pos, CallbackInfo ci) {
        if (PlayerBlockHarvest.defersMachineLoot(level, pos, state, null, null)) ci.cancel();
    }

    @Inject(method = "dropResources(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/BlockEntity;)V",
            at = @At("HEAD"), cancellable = true, require = 1)
    private static void gregtech$deferMachineLootWithoutBreaker(
            BlockState state, LevelAccessor level, BlockPos pos, BlockEntity owner, CallbackInfo ci) {
        if (PlayerBlockHarvest.defersMachineLoot(level, pos, state, owner, null)) ci.cancel();
    }

    @WrapOperation(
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
    private static List<ItemStack> gregtech$resolvePlayerLoot(
            BlockState state, ServerLevel level, BlockPos pos, BlockEntity owner, Entity breaker, ItemStack tool,
            Operation<List<ItemStack>> loot) {
        return PlayerBlockHarvest.drops(state, level, pos, owner, breaker, tool,
                () -> loot.call(state, level, pos, owner, breaker, tool));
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
