package gregtech.content.cover;

import gregtech.content.block.misc.AdvancedCraftingTableBlockEntity;
import gregtech.content.blockentity.BushBlockEntity;
import gregtech.content.blockentity.SapBagBlockEntity;
import gregtech.content.blockentity.TreeHoleBlockEntity;
import gregtech.content.blockentity.energy.EnergyNodeBlockEntity;
import gregtech.content.blockentity.energy.PlacedReactorRodBlockEntity;
import gregtech.content.blockentity.inventory.BookShelfBlockEntity;
import gregtech.content.blockentity.inventory.BottleCrateBlockEntity;
import gregtech.content.blockentity.inventory.DrawerQuadBlockEntity;
import gregtech.content.blockentity.inventory.EnderGarbageBlockEntity;
import gregtech.content.blockentity.inventory.EnderGarbageDumpBlockEntity;
import gregtech.content.blockentity.inventory.MassStorageBlockEntity;
import gregtech.content.blockentity.inventory.SafeBlockEntity;
import gregtech.content.blockentity.machine.CrucibleCrossingBlockEntity;
import gregtech.content.blockentity.machine.CrucibleFaucetBlockEntity;
import gregtech.content.blockentity.machine.HopperBlockEntity;
import gregtech.content.blockentity.machine.KineticSteamEngineBlockEntity;
import gregtech.content.blockentity.machine.LargeCrucibleControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeGasTurbineControllerBlockEntity;
import gregtech.content.blockentity.machine.LargeTurbineControllerBlockEntity;
import gregtech.content.blockentity.machine.MoldBasinBlockEntity;
import gregtech.content.blockentity.machine.MoldBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.blockentity.machine.PistonEngineBlockEntity;
import gregtech.content.blockentity.machine.QueueHopperBlockEntity;
import gregtech.content.blockentity.misc.BumbleHiveBlockEntity;
import gregtech.content.blockentity.misc.PileBlockEntity;
import gregtech.content.blockentity.sensor.SensorBlockEntity;
import gregtech.content.blockentity.tool.AdvancedButtonBlockEntity;
import gregtech.content.blockentity.tool.BumbliaryBlockEntity;
import gregtech.content.blockentity.tool.DustFunnelBlockEntity;
import gregtech.content.blockentity.tool.DynamiteBlockEntity;
import gregtech.content.blockentity.tool.ManualToolBlockEntity;
import gregtech.content.blockentity.tool.MaterialAnvilBlockEntity;
import gregtech.content.blockentity.tool.PortableContainerBlockEntity;
import gregtech.content.blockentity.tool.ProcessingToolBlockEntity;
import gregtech.engine.multiblock.tracking.StructurePlan;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DirectionProperty;

/**
 * Host admission for covers: the port of GT6 {@code TileEntityBase04Covers.allowCovers(aSide)} and
 * {@code allowCover(aSide, aCover)}.
 *
 * <p>{@link gregtech.content.blockentity.CoveredBlockEntity} supplies default cover slots, so
 * "the entity has a cover slot" is not the same as "GT6 lets a cover be attached here". Every attach
 * path — the cover interaction handler, the native {@code attachCover} stores, the fallback and
 * the panel items' {@code useOn} — must ask this class, otherwise the panel items bypass the
 * interaction handler and still attach covers to hosts GT6 refuses.</p>
 */
public final class CoverAdmission {
    private CoverAdmission() {}

    /** Physical slots survive formation. Only their effects, not pickup or persistence, depend on the shell. */
    public static ItemStack activeCover(PanelCoverHost host, Direction side) {
        var stack = host.getCover(side);
        return stack.isEmpty() || activeSide(host.coverOwner(), side) ? stack : ItemStack.EMPTY;
    }

    public static boolean activeSide(BlockEntity owner, Direction side) {
        return allowsStructureSide(owner, side, false);
    }

    private static boolean allowsStructureSide(BlockEntity owner, Direction side, boolean placing) {
        TrackedMultiblock machine;
        if (owner instanceof MultiblockPortBlockEntity part) machine = part.coverController();
        else if (owner instanceof TrackedMultiblock controller) machine = controller;
        else return true;

        if (machine == null) return !placing;
        return switch (StructurePlan.locate(machine, owner.getBlockPos().relative(side))) {
            // Loose parts and the large crucible already require formation for new attachments.
            case UNFORMED ->
                !placing
                        || !(owner instanceof MultiblockPortBlockEntity
                                || owner instanceof LargeCrucibleControllerBlockEntity);
            case INSIDE -> false;
            // Even the outer rim of the open crucible must stay clear at the top.
            case OUTSIDE -> !(machine instanceof LargeCrucibleControllerBlockEntity && side == Direction.UP);
        };
    }

    /** GT6 {@code allowCovers(aSide)} for one host face. */
    public static boolean allowCovers(BlockEntity owner, Direction side) {
        if (side == null || !ComponentCoverFallback.ownClass(owner)) return false;
        if (!allowsStructureSide(owner, side, true)) return false;
        // These also implement ITileEntityCrucible, but are not single-block crucibles.
        if (owner instanceof LargeCrucibleControllerBlockEntity || owner instanceof MultiblockPortBlockEntity)
            return true;
        // Original base classes below TileEntityBase06Covers never carry covers.
        if (recoveryOnly(owner)) return false;
        // Hosts whose allowCovers(aSide) is a plain F.
        if (owner instanceof MaterialAnvilBlockEntity
                || owner instanceof SensorBlockEntity
                || owner instanceof TreeHoleBlockEntity
                || owner instanceof PortableContainerBlockEntity
                || owner instanceof CrucibleFaucetBlockEntity
                || owner instanceof CrucibleCrossingBlockEntity
                || owner instanceof MoldBlockEntity
                || owner instanceof MoldBasinBlockEntity
                // MultiTileEntityCrucible/Smeltery: every crucible refuses covers, large or small.
                || owner instanceof gregtech.engine.machine.ITileEntityCrucible
                || owner instanceof SapBagBlockEntity
                || owner instanceof DynamiteBlockEntity
                || owner instanceof BumbleHiveBlockEntity
                || owner instanceof BushBlockEntity
                || owner instanceof EnderGarbageBlockEntity
                || owner instanceof EnderGarbageDumpBlockEntity
                || owner instanceof BottleCrateBlockEntity
                || owner instanceof PlacedReactorRodBlockEntity
                || owner instanceof ManualToolBlockEntity
                || owner instanceof AdvancedButtonBlockEntity) return false;
        // MultiTileEntityHopper/DustFunnel: top face only.
        if (owner instanceof HopperBlockEntity
                || owner instanceof QueueHopperBlockEntity
                || owner instanceof DustFunnelBlockEntity) return side == Direction.UP;
        // MultiTileEntityBumbliary: bottom and horizontal faces.
        if (owner instanceof BumbliaryBlockEntity) return side != Direction.UP;
        // MultiTileEntityAdvancedCraftingTable: bottom and horizontal faces, never along the facing axis.
        if (owner instanceof AdvancedCraftingTableBlockEntity table) {
            Direction facing = facing(table, HorizontalDirectionalBlock.FACING);
            return facing == null || side != Direction.UP && side.getAxis() != facing.getAxis();
        }
        // MultiTileEntityBookShelf: every face not along the facing axis.
        if (owner instanceof BookShelfBlockEntity shelf) {
            Direction facing = facing(shelf, HorizontalDirectionalBlock.FACING);
            return facing == null || side.getAxis() != facing.getAxis();
        }
        // MultiTileEntitySafe and MultiTileEntityDrawerQuad: every face except the front.
        if (owner instanceof SafeBlockEntity safe) {
            Direction facing = facing(safe, DirectionalBlock.FACING);
            return facing == null || side != facing;
        }
        if (owner instanceof DrawerQuadBlockEntity drawer) {
            Direction facing = facing(drawer, DirectionalBlock.FACING);
            return facing == null || side != facing;
        }
        // MultiTileEntityLargeTurbine: every face except the front.
        if (owner instanceof LargeTurbineControllerBlockEntity
                || owner instanceof LargeGasTurbineControllerBlockEntity) {
            Direction facing = facing(owner, DirectionalBlock.FACING);
            return facing == null || side != facing;
        }
        // MultiTileEntityEngine{Steam,Electric,Flux}: recessed piston bodies only allow covers along the facing axis.
        // MultiTileEntityMotorLiquid (diesel) and MultiTileEntityEngineRotation (bipolar rotation) are full cubes
        // and inherit GT6 allowCovers = true on all six faces.
        if (owner instanceof KineticSteamEngineBlockEntity || owner instanceof PistonEngineBlockEntity) {
            Direction facing = facing(owner, DirectionalBlock.FACING);
            return facing == null || side.getAxis() == facing.getAxis();
        }
        return !(owner instanceof EnergyNodeBlockEntity node) || node.allowsCovers();
    }

    /** Existing covers on old piles and open vessels can be removed, but never installed. */
    static boolean recoveryOnly(BlockEntity owner) {
        return owner instanceof PileBlockEntity || owner instanceof ProcessingToolBlockEntity;
    }

    /** GT6 {@code allowCover(aSide, aCover)}: the host may additionally restrict the cover type. */
    public static boolean allowCover(BlockEntity owner, Direction side, ItemStack stack) {
        if (!allowCovers(owner, side)) return false;
        // MultiTileEntityBarrelWood/Plastic: decorative covers only.
        if (owner instanceof MassStorageBlockEntity) return isDecorative(stack);
        // CoverRetrieverItem: ticking item pipes only.
        if (CoverUtilityBehaviors.RETRIEVER_ITEM.equals(CoverItems.behavior(stack)))
            return owner instanceof PipeCoverHost pipe && pipe.supportsItemRetriever();
        return true;
    }

    /** GT6 {@code ICover.isDecorative}: texture, canvas and crafting covers. */
    public static boolean isDecorative(ItemStack stack) {
        String id = CoverItems.behavior(stack);
        return "material_plate_cover".equals(id)
                || "decorative_panel".equals(id)
                || "canvas_cover".equals(id)
                || CoverUtilityBehaviors.ASPHALT_PANEL.equals(id)
                || CoverUtilityBehaviors.CRAFTING_TABLE.equals(id);
    }

    /** True when at least one face accepts covers, e.g. for the targeting grid. */
    public static boolean allowAnyCover(BlockEntity owner) {
        if (owner == null) return false;
        for (Direction side : Direction.values()) if (allowCovers(owner, side)) return true;
        return false;
    }

    private static Direction facing(BlockEntity owner, DirectionProperty property) {
        BlockState state = owner.getBlockState();
        return state.hasProperty(property) ? state.getValue(property) : null;
    }
}
