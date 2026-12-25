package gregtech.content.registry;

import static gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE;

import gregtech.bridge.registry.DeferredRegistry;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** GT6 custom sound events — registered to the native sound registry. */
public final class GTSounds {
    public static final DeferredRegistry<SoundEvent> REGISTRY =
            DeferredRegistry.create(Registries.SOUND_EVENT, REGISTRY_NAMESPACE);
    public static final Supplier<SoundEvent> WRENCH = register("wrench");
    public static final Supplier<SoundEvent> SCREWDRIVER = register("screwdriver");
    public static final Supplier<SoundEvent> BEEP = register("beep");

    private GTSounds() {}

    private static Supplier<SoundEvent> register(String name) {
        return REGISTRY.register(
                name,
                () -> SoundEvent.createVariableRangeEvent(
                        ResourceLocation.fromNamespaceAndPath(REGISTRY_NAMESPACE, name)));
    }
}
