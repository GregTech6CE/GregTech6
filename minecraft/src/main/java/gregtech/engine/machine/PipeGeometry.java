package gregtech.engine.machine;

import gregtech.engine.energy.WireMaterialLike;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Shared connection-arm geometry for pipes/wires (GT6 rules), in 1/16 px units.
 * Rendered extensions retain the thin pipe's material. Physical and selection
 * shapes divide the same connection at the cell boundary via {@link #localArmBox}.
 *
 * <p>GT6 sizing rules per connected side:</p>
 * <ul>
 *   <li>neighbor pipe thinner — we draw nothing; the thin pipe reaches into us</li>
 *   <li>neighbor pipe equal — arm to the block boundary (both halves meet)</li>
 *   <li>neighbor pipe thicker — arm extends past the boundary up to the
 *       neighbor's core surface</li>
 *   <li>anything else (machine, chest, …) — arm to the boundary with an end cap</li>
 * </ul>
 */
public final class PipeGeometry {

    /** Sentinel for "connected to something that is not a pipe/wire". */
    public static final double NONE = PipeConnectionGeometry.NONE;

    private PipeGeometry() {}

    /** Inventory connectors are a straight north/south segment with two exposed ends. */
    public static boolean itemConnected(Direction side) {
        return side.getAxis() == Direction.Axis.Z;
    }

    // ── Virtual pipe neighbors ───────────────────────────────────────────────
    // Machines with GT6 pipe connectors (steam engines: tiny on the water
    // sides, medium on the steam input) act as virtual pipes of that size.
    // Encoded below NONE so the value still travels through one double/float.

    /** Encode a virtual connector size (px half-thickness). */
    public static double virtual(double half) {
        return PipeConnectionGeometry.virtual(half);
    }

    public static boolean isVirtual(double n) {
        return PipeConnectionGeometry.isVirtual(n);
    }

    /** Decode {@link #virtual}. */
    public static double virtualSize(double n) {
        return PipeConnectionGeometry.virtualSize(n);
    }

    /**
     * Arm cuboid toward {@code dir}: {x0, y0, z0, x1, y1, z1} in px (may extend
     * past 0/16 into the neighbor), or null when the thinner-neighbor rule
     * suppresses the arm.
     */
    @Nullable
    public static double[] armBox(Direction dir, double half, double neighborHalf) {
        return PipeConnectionGeometry.renderArm(
                dir.getAxis().ordinal(),
                dir.getAxisDirection() == Direction.AxisDirection.POSITIVE,
                half,
                neighborHalf);
    }

    /** One cell's part of a connection; used by both collision and selection queries. */
    @Nullable
    public static double[] localArmBox(Direction dir, double half, double neighborHalf) {
        return PipeConnectionGeometry.localArm(
                dir.getAxis().ordinal(),
                dir.getAxisDirection() == Direction.AxisDirection.POSITIVE,
                half,
                neighborHalf);
    }

    /** Whether the arm toward this neighbor carries an end cap at the boundary. */
    public static boolean hasEndCap(double neighborHalf) {
        return neighborHalf == NONE || isVirtual(neighborHalf);
    }

    /**
     * Thin stub toward a virtual connector smaller than this pipe: the machine's
     * virtual pipe (e.g. steam engine tiny/medium socket) reaches from the block
     * boundary to this pipe's core surface, rendered by this pipe.
     * @return {x0, y0, z0, x1, y1, z1} in px, or null when no stub applies
     */
    @Nullable
    public static double[] stubBox(Direction dir, double half, double neighborHalf) {
        return PipeConnectionGeometry.virtualStub(
                dir.getAxis().ordinal(),
                dir.getAxisDirection() == Direction.AxisDirection.POSITIVE,
                half,
                neighborHalf);
    }

    /**
     * Neighbor half-thickness as seen by a fluid pipe: real pipes report their
     * size; GT6 steam engines act as virtual pipes — tiny (2 px half) on the
     * four distilled-water sides, medium (4 px half) on the steam input face,
     * nothing on the kinetic output front.
     * @param direction direction from the pipe toward the neighbor
     */
    public static double fluidNeighborHalf(BlockState state, Direction direction) {
        double half = pipeHalfOf(state);
        if (half != NONE) return half;
        return state.getBlock() instanceof FluidConnectorGeometry connector
                ? connector.fluidConnectorHalf(state, direction.getOpposite())
                : NONE;
    }

    /**
     * Neighbor half-thickness as seen by a fluid pipe, ignoring adjacent pipes whose opposite face
     * is not connected back (so one-sided open ends keep their end cap).
     */
    public static double connectedFluidNeighborHalf(BlockState state, Direction direction) {
        double half = connectedPipeHalfOf(state, direction);
        if (half != NONE) return half;
        return state.getBlock() instanceof FluidConnectorGeometry connector
                ? connector.fluidConnectorHalf(state, direction.getOpposite())
                : NONE;
    }

    /** A machine socket exposes its original attachment width to adjoining pipe geometry. */
    public interface FluidConnectorGeometry {
        double fluidConnectorHalf(BlockState state, Direction face);
    }

    /** px box from {@link #armBox} → block-unit VoxelShape. */
    public static net.minecraft.world.phys.shapes.VoxelShape boxShape(double[] b) {
        return net.minecraft.world.phys.shapes.Shapes.box(
                b[0] / 16.0, b[1] / 16.0, b[2] / 16.0, b[3] / 16.0, b[4] / 16.0, b[5] / 16.0);
    }

    /** Half-thickness of a pipe-family neighbor (fluid/item pipes connect to each other). */
    public static double pipeHalfOf(BlockState state) {
        return state.getBlock() instanceof PipeConnectorGeometry pipe ? pipe.pipeHalfThickness() : NONE;
    }

    /** Half-thickness of a pipe-family neighbor when its opposite face is connected back. */
    public static double connectedPipeHalfOf(BlockState state, Direction towardNeighbor) {
        return state.getBlock() instanceof PipeConnectorGeometry pipe
                        && pipe.isConnected(state, towardNeighbor.getOpposite())
                ? pipe.pipeHalfThickness()
                : NONE;
    }

    /** A fluid or item pipe exposes its half-thickness to adjoining pipe geometry. */
    public interface PipeConnectorGeometry {
        double pipeHalfThickness();

        default boolean isConnected(BlockState state, Direction face) {
            return true;
        }
    }

    /** Half-thickness of a wire-family neighbor. */
    public static double wireHalfOf(BlockState state) {
        if (state.getBlock() instanceof WireConnectorGeometry wire) return wire.wireHalfThickness();
        return state.getBlock() instanceof WireMaterialLike wire ? wire.spec().halfThickness() : NONE;
    }

    /** Half-thickness of a wire-family neighbor when its opposite face is connected back. */
    public static double connectedWireHalfOf(BlockState state, Direction towardNeighbor) {
        if (state.getBlock() instanceof WireConnectorGeometry wire) {
            return wire.isConnected(state, towardNeighbor.getOpposite()) ? wire.wireHalfThickness() : NONE;
        }
        return state.getBlock() instanceof WireMaterialLike wire ? wire.spec().halfThickness() : NONE;
    }

    /** A wire with its own geometry exposes its half-thickness to adjoining wires. */
    public interface WireConnectorGeometry {
        double wireHalfThickness();

        default boolean isConnected(BlockState state, Direction face) {
            return true;
        }
    }

    /** Half-thickness of an axle-family neighbor. */
    public static double axleHalfOf(BlockState state) {
        return state.getBlock() instanceof AxleConnectorGeometry axle ? axle.axleHalfThickness() : NONE;
    }

    /** Half-thickness of an axle-family neighbor when its opposite face is connected back. */
    public static double connectedAxleHalfOf(BlockState state, Direction towardNeighbor) {
        return state.getBlock() instanceof AxleConnectorGeometry axle
                        && axle.isConnected(state, towardNeighbor.getOpposite())
                ? axle.axleHalfThickness()
                : NONE;
    }

    /** An axle-family neighbor exposes its half-thickness to adjoining pipe geometry. */
    public interface AxleConnectorGeometry {
        double axleHalfThickness();

        default boolean isConnected(BlockState state, Direction face) {
            return true;
        }
    }
}
