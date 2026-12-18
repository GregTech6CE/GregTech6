package gregtech.client;

import gregtech.GregTechConfig;
import gregtech.engine.mod.GregTechIdentity;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/** Suppresses configured tool sounds when {@link GregTechConfig.Rule#TOOL_SOUNDS} is disabled. */
public final class ConfiguredToolSounds {
    private static final Set<String> MUTED_PATHS = Set.of("wrench", "screwdriver");

    private ConfiguredToolSounds() {}

    public static boolean shouldMute(@Nullable ResourceLocation soundId) {
        if (GregTechConfig.Rule.TOOL_SOUNDS.enabled() || soundId == null) return false;
        return soundId.getNamespace().equals(GregTechIdentity.REGISTRY_NAMESPACE)
                && MUTED_PATHS.contains(soundId.getPath());
    }
}
