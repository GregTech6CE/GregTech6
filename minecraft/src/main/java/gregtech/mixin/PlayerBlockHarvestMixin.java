package gregtech.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Cancellable;
//? if >=1.21.1 {
/*import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
*///?}
import gregtech.content.item.behavior.ToolPlantHarvest;
import gregtech.content.tool.PlayerBlockHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Gives the native player break a scope for detached covers and tool loot. */
@Mixin(ServerPlayerGameMode.class)
public abstract class PlayerBlockHarvestMixin {
    @Shadow
    protected ServerLevel level;

    @Shadow
    @Final
    protected ServerPlayer player;

    @WrapMethod(method = "destroyBlock", require = 1)
    private boolean gregtech$harvest(BlockPos pos, Operation<Boolean> destroy) {
        return PlayerBlockHarvest.run(player, level, pos, () -> destroy.call(pos));
    }

    @WrapOperation(
            method = "destroyBlock",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/Block;playerDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/block/entity/BlockEntity;Lnet/minecraft/world/item/ItemStack;)V"),
            require = 1)
    private void gregtech$publishPlayerHarvest(Block block, Level level, Player player, BlockPos pos, BlockState state,
            BlockEntity owner, ItemStack tool, Operation<Void> destroy) {
        PlayerBlockHarvest.publishPlayerHarvest(level, pos, player,
                () -> destroy.call(block, level, player, pos, state, owner, tool));
    }

    //? if >=1.21.1 {
    /*@WrapOperation(
            method = "destroyBlock",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/level/block/Block;playerWillDestroy(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/world/level/block/state/BlockState;"),
            require = 1)
    private BlockState gregtech$checkGrassBeforeDrops(Block block, Level level, BlockPos pos, BlockState state,
            Player player, Operation<BlockState> destroy, @Share("approvedGrass") LocalRef<BlockState> approvedGrass,
            @Cancellable CallbackInfoReturnable<Boolean> result) {
        var tool = player.getMainHandItem();
        if (ToolPlantHarvest.isGrass(state) && PlayerBlockHarvest.usesGrassToolRules(player, tool)) {
            if (!tool.isCorrectToolForDrops(state) || !state.canHarvestBlock(level, pos, player)) {
                result.setReturnValue(false);
                return state;
            }
            approvedGrass.set(state);
            PlayerBlockHarvest.prepareEarlyGrassDrops(this.level, pos, state, player);
        }
        return destroy.call(block, level, pos, state, player);
    }

    @WrapOperation(
            method = "destroyBlock",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/item/ItemStack;mineBlock(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)V"),
            require = 1)
    private void gregtech$chargeTheEarlyConversionTool(ItemStack tool, Level level, BlockState state, BlockPos pos,
            Player player, Operation<Void> mine) {
        mine.call(PlayerBlockHarvest.earlyConversionTool(tool, level, pos, player), level, state, pos, player);
    }
    *///?}

    @WrapOperation(
            method = "destroyBlock",
            at =
                    @At(
                            value = "INVOKE",
                            remap = false,
                            target =
                                    "Lnet/minecraft/world/level/block/state/BlockState;canHarvestBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Z"),
            require = 1)
    private boolean gregtech$prepareToolLoot(
            BlockState state, BlockGetter level, BlockPos pos, Player player, Operation<Boolean> check,
            //? if >=1.21.1 {
            /*@Share("approvedGrass") LocalRef<BlockState> approvedGrass) {
        boolean approved = approvedGrass.get() == state;
        boolean harvest = approved || PlayerBlockHarvest.checkHarvest(level, pos, state, player,
                () -> check.call(state, level, pos, player));
        if (!approved && ToolPlantHarvest.isGrass(state)) return harvest;
            *///?} else {
            @Cancellable CallbackInfoReturnable<Boolean> result) {
        var tool = player.getMainHandItem();
        boolean harvest = PlayerBlockHarvest.checkHarvest(level, pos, state, player,
                () -> check.call(state, level, pos, player));
        if (ToolPlantHarvest.isGrass(state)) {
            if (!PlayerBlockHarvest.usesGrassToolRules(player, tool)) return harvest;
            if (!harvest || !tool.isCorrectToolForDrops(state)) {
                result.setReturnValue(false);
                return false;
            }
        }
            //?}
        if (harvest && level instanceof ServerLevel server) PlayerBlockHarvest.prepare(server, pos, state, player);
        return harvest;
    }
}
