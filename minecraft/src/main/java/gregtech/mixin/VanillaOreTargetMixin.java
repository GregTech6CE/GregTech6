package gregtech.mixin;

import gregtech.content.worldgen.VanillaOreGeneration;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(OreFeature.class)
public abstract class VanillaOreTargetMixin {
    @Inject(method = "canPlaceOre", at = @At("HEAD"), cancellable = true, require = 1)
    private static void gt6ce$checkOreTarget(
            BlockState state,
            Function<BlockPos, BlockState> lookup,
            RandomSource random,
            OreConfiguration config,
            OreConfiguration.TargetBlockState target,
            BlockPos.MutableBlockPos pos,
            CallbackInfoReturnable<Boolean> result) {
        if (!VanillaOreGeneration.enabled(target.state)) result.setReturnValue(false);
    }
}
