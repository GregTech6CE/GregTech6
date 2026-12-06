package gregtech.content.worldgen;

import gregtech.api.material.GTMaterial;

/** Shared placement callback for scattered ores consumed by features, prospecting and offline surveys. */
@FunctionalInterface
public interface OrePlacementSink {
    boolean place(int x, int y, int z, GTMaterial material, boolean small);
}
