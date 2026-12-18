package gregtech.content.worldgen.center;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** New-world spawn agrees with the original Nexus instead of vanilla's distant terrain search. */
public final class OriginSpawnEvents {
    private OriginSpawnEvents() {}

    public static boolean createSpawn(LevelAccessor levelAccessor) {
        if (!gregtech.GregTechConfig.Worldgen.NEXUS.enabled()
                && !gregtech.GregTechConfig.Rule.STREETS.enabled()
                && !gregtech.GregTechConfig.Rule.BEACON.enabled()) return false;
        if (levelAccessor instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            level.setDefaultSpawnPos(new BlockPos(0, gregtech.GregTechConfig.Number.CENTER_HEIGHT.value() + 5, 0), 0);
            return true;
        }
        return false;
    }
}
