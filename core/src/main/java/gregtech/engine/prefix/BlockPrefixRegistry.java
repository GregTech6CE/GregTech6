package gregtech.engine.prefix;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class BlockPrefixRegistry {
    private static final List<BlockMaterialPrefix> ALL = new ArrayList<>();
    private static volatile boolean ready;

    private BlockPrefixRegistry() {}

    static void register(BlockMaterialPrefix prefix) {
        ALL.add(prefix);
    }

    /**
     * Defines the block prefixes for callers outside the boot orchestrator (tests, tools and data
     * generation). The orchestrator does this in DATA after initializing the item prefixes.
     */
    public static void initialize() {
        gregtech.content.data.MaterialPrefixes.initialize();
        ready = true;
    }

    private static void requireLoaded() {
        if (ready) return;
        throw new IllegalStateException(
                "BlockPrefixRegistry read before prefixes were initialized; the boot orchestrator initializes them"
                        + " in DATA, and standalone callers must call BlockPrefixRegistry.initialize() first");
    }

    public static List<BlockMaterialPrefix> all() {
        requireLoaded();
        return Collections.unmodifiableList(ALL);
    }

    /** GT6-name lookup ({@code "blockIngot"}, {@code "blockPlateGem"}, …); null when missing. */
    public static BlockMaterialPrefix byName(String name) {
        for (BlockMaterialPrefix prefix : all()) if (prefix.getName().equals(name)) return prefix;
        return null;
    }
}
