package gregtech.bridge.resource;

import java.nio.charset.StandardCharsets;
import java.util.function.Function;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.jetbrains.annotations.Nullable;
//? if >=1.21.1 {
/*import java.util.Optional;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackSelectionConfig;
*///?}

/**
 * Thin base class and factory for built-in virtual packs, shielding subclasses from the
 * 1.20.1/1.21.1 {@code AbstractPackResources} constructor and {@link Pack#readMetaAndCreate}
 * signature differences.
 */
public abstract class BuiltInPackResources extends AbstractPackResources {
//? if >=1.21.1 {
    /*public static final int CLIENT_PACK_FORMAT = 34;

    public static final class Descriptor {
        private final PackLocationInfo info;

        private Descriptor(PackLocationInfo info) {
            this.info = info;
        }
    }

    public static Descriptor descriptor(String id) {
        return new Descriptor(new PackLocationInfo(id, Component.literal(id), PackSource.BUILT_IN, Optional.empty()));
    }

    protected BuiltInPackResources(Descriptor descriptor) {
        super(descriptor.info);
    }

    public static @Nullable Pack createPack(
            String id,
            Component title,
            PackType type,
            Pack.Position position,
            Function<Descriptor, PackResources> factory) {
        var location = new PackLocationInfo(id, title, PackSource.BUILT_IN, Optional.empty());
        return Pack.readMetaAndCreate(
                location,
                new Pack.ResourcesSupplier() {
                    @Override
                    public PackResources openPrimary(PackLocationInfo info) {
                        return factory.apply(new Descriptor(info));
                    }

                    @Override
                    public PackResources openFull(PackLocationInfo info, Pack.Metadata metadata) {
                        return factory.apply(new Descriptor(info));
                    }
                },
                type,
                new PackSelectionConfig(true, position, true));
    }
*///?} else {
    public static final int CLIENT_PACK_FORMAT = 15;

    public static final class Descriptor {
        private final String id;

        private Descriptor(String id) {
            this.id = id;
        }
    }

    public static Descriptor descriptor(String id) {
        return new Descriptor(id);
    }

    protected BuiltInPackResources(Descriptor descriptor) {
        super(descriptor.id, true);
    }

    public static @Nullable Pack createPack(
            String id,
            Component title,
            PackType type,
            Pack.Position position,
            Function<Descriptor, PackResources> factory) {
        return Pack.readMetaAndCreate(
                id,
                title,
                true,
                packId -> factory.apply(new Descriptor(packId)),
                type,
                position,
                PackSource.BUILT_IN);
    }
//?}

    public static byte[] packMcmetaBytes(int packFormat, String descriptionKey) {
        return ("{\"pack\":{\"pack_format\":" + packFormat + ",\"description\":{\"translate\":\"" + descriptionKey
                        + "\"}}}")
                .getBytes(StandardCharsets.UTF_8);
    }
}
