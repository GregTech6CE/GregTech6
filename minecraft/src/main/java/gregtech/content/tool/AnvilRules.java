package gregtech.content.tool;

import net.minecraft.core.Direction;
import net.minecraft.world.phys.BlockHitResult;

public final class AnvilRules {
    public enum Surface {
        TOP,
        SMALL,
        BIG
    }

    private AnvilRules() {}

    public record Target(Surface surface, int slot) {}

    public static boolean canInteract(BlockHitResult hit) {
        return hit.getDirection() != Direction.DOWN
                && hit.getLocation().y - hit.getBlockPos().getY() >= .25;
    }

    public static Target target(Direction facing, BlockHitResult hit) {
        var pos = hit.getBlockPos();
        double half = facing.getAxis() == Direction.Axis.Z
                ? hit.getLocation().x - pos.getX()
                : hit.getLocation().z - pos.getZ();
        return new Target(surface(facing, hit.getDirection(), half), half < .5 ? 0 : 1);
    }

    public static Surface surface(Direction facing, Direction side, double half) {
        return surface(facing, side, half, false);
    }

    public static Surface surface(Direction facing, Direction side, double half, boolean powered) {
        return Surface.values()[AnvilDomainRules.surface(facing.ordinal(), side.ordinal(), half, powered)];
    }

    public static AnvilDomainRules.IoRole ioRole(Direction facing, Direction side) {
        return AnvilDomainRules.ioRole(facing.ordinal(), side.ordinal());
    }

    public static long wear(long energy, long duration, int fatigue, int haste) {
        return AnvilDomainRules.wear(energy, duration, fatigue, haste);
    }
}
