package gregtech.content.cover;

import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Configures {@code dynamicShape()} for cover host blocks while preserving vanilla {@code isSolid()}
 * semantics that {@code BlockStateBase#calculateSolid()} otherwise loses when {@code cache == null}.
 */
public final class CoverHostProperties {
    private static final double VANILLA_SOLID_SIZE_THRESHOLD = 0.7291666666666666D;

    private CoverHostProperties() {}

    public static BlockBehaviour.Properties solid(BlockBehaviour.Properties properties) {
        return properties.dynamicShape().forceSolidOn();
    }

    public static BlockBehaviour.Properties nonSolid(BlockBehaviour.Properties properties) {
        return properties.dynamicShape();
    }

    public static BlockBehaviour.Properties of(BlockBehaviour.Properties properties, boolean solid) {
        return solid ? solid(properties) : nonSolid(properties);
    }

    public static boolean isSolidShape(VoxelShape shape) {
        if (shape == null || shape.isEmpty()) return false;
        AABB bounds = shape.bounds();
        return bounds.getSize() >= VANILLA_SOLID_SIZE_THRESHOLD || bounds.getYsize() >= 1.0D;
    }

    public static boolean isSolidBox(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        double dx = (maxX - minX) / 16.0D;
        double dy = (maxY - minY) / 16.0D;
        double dz = (maxZ - minZ) / 16.0D;
        return (dx + dy + dz) / 3.0D >= VANILLA_SOLID_SIZE_THRESHOLD || dy >= 1.0D;
    }
}
