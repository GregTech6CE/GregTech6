package gregtech.mixin;

import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(CreateWorldScreen.class)
public interface CreateWorldScreenAccessor {
    @Invoker("<init>")
    static CreateWorldScreen gt6ce$create(
            Minecraft minecraft,
            @Nullable Screen parent,
            WorldCreationContext context,
            Optional<ResourceKey<WorldPreset>> preset,
            OptionalLong seed) {
        throw new AssertionError();
    }
}
