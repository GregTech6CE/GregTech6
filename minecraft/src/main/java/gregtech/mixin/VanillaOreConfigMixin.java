package gregtech.mixin;

import gregtech.content.worldgen.VanillaOreGeneration;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin({OreFeature.class, ScatteredOreFeature.class})
public abstract class VanillaOreConfigMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true, require = 1)
    private void gt6ce$vanillaOres(
            FeaturePlaceContext<OreConfiguration> context, CallbackInfoReturnable<Boolean> result) {
        // Skip disabled-only features before vanilla does any generation work.
        var targets = context.config().targetStates;
        for (var target : targets) {
            if (VanillaOreGeneration.enabled(target.state)) return;
        }
        if (!targets.isEmpty()) result.setReturnValue(false);
    }
}
