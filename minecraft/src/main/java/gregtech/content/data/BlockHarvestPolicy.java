package gregtech.content.data;

import gregtech.content.block.energy.LaserFiberBlock;
import gregtech.content.block.energy.SignalWireBlock;
import gregtech.content.block.machine.LogisticsWireBlock;
import gregtech.content.transport.pipe.MaterialPipeBlock;
import gregtech.engine.energy.WireMaterialLike;
import gregtech.engine.machine.GTMachineBlock;
import gregtech.engine.material.ItemMaterialForms;
import net.minecraft.world.level.block.*;

/** GT6 Loader_MultiTileEntities material groups, adapted to Forge harvest tags.
 * Hardness/resistance remain supplied by each material/definition, not a global constant.
 */

/** GT6 Loader_MultiTileEntities material groups, adapted to native harvest tags; both platforms share BlockHarvestNames.
 * Hardness/resistance remain supplied by each material/definition, not a global constant.
 */
public final class BlockHarvestPolicy {
    private BlockHarvestPolicy() {}

    public enum Tool {
        PICKAXE,
        AXE,
        SHOVEL,
        SWORD,
        WRENCH,
        CROWBAR,
        CUTTER,
        SHEARS,
        HAND
    }

    public static java.util.Optional<SourceBlockProperties.Params> source(Block block) {
        var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        if (!id.getNamespace().equals(gregtech.engine.mod.GregTechIdentity.REGISTRY_NAMESPACE))
            return java.util.Optional.empty();
        var original = SourceBlockProperties.block(id.getPath());
        if (original.isEmpty() && block instanceof gregtech.content.block.machine.BasicMachineBlock machine)
            original = SourceBlockProperties.basic(
                    machine.basicSpec().machineName(), machine.basicSpec().tier());
        return original;
    }

    public static boolean handHarvestable(Block block) {
        if (block instanceof gregtech.content.block.machine.TankBlock
                || block instanceof gregtech.content.block.machine.CreativeFluidTankBlock
                || block instanceof gregtech.content.block.energy.CreativeEnergyBlock) return true;
        return source(block)
                .map(SourceBlockProperties.Params::handHarvestable)
                .orElse(!(block instanceof GTMachineBlock)
                        && !block.defaultBlockState().requiresCorrectToolForDrops());
    }

    public static Tool tool(Block block) {
        if (block instanceof gregtech.content.block.machine.TankBlock
                || block instanceof gregtech.content.block.machine.CreativeFluidTankBlock
                || block instanceof gregtech.content.block.energy.CreativeEnergyBlock) return Tool.WRENCH;
        var original = source(block);
        if (original.isPresent()) return Tool.valueOf(original.get().tool().toUpperCase(java.util.Locale.ROOT));
        if (block instanceof MaterialPipeBlock pipe)
            return switch (pipe.harvestTool()) {
                case AXE -> Tool.AXE;
                case SCISSORS -> Tool.SHEARS;
                default -> Tool.WRENCH;
            };
        if (block instanceof WireMaterialLike || block instanceof SignalWireBlock || isFixedLevelWire(block))
            return Tool.CUTTER;
        if (block instanceof gregtech.content.block.misc.LongDistPipeBlock line)
            return line.isWire() ? Tool.CUTTER : Tool.WRENCH;
        if (block instanceof gregtech.content.block.misc.LongDistEndpointBlock
                || block instanceof gregtech.content.block.misc.LongDistanceTransformerBlock) return Tool.WRENCH;
        if (block instanceof LiquidBlock
                || block instanceof BushBlock
                || block instanceof gregtech.content.block.RockBlock
                || block instanceof gregtech.content.block.TwigBlock) return Tool.HAND;
        if (block instanceof gregtech.content.block.plant.BaleBlock) return Tool.SWORD;
        if (block instanceof LeavesBlock) return Tool.SHEARS;
        if (block instanceof gregtech.content.block.BookShelfBlock shelf)
            return shelf.variant().metal() ? Tool.WRENCH : Tool.AXE;
        if (block instanceof gregtech.content.block.inventory.MassStorageBlock) return Tool.WRENCH;
        var m = ItemMaterialForms.nativeBlockForm(block);
        if (m != null) {
            if (m.blockPrefix().falling()) return Tool.SHOVEL;
            return Tool.PICKAXE;
        }
        var id = gregtech.bridge.platform.Mc.blockId(block);
        String path = id == null ? "" : id.getPath();
        // Wooden hulls take precedence over machinery implemented by the same base class.
        if (BlockHarvestNames.woodenHull(path)) return Tool.AXE;
        if (block instanceof GTMachineBlock
                || block instanceof gregtech.content.block.energy.EnergyNodeBlock
                || block instanceof gregtech.content.block.inventory.SafeBlock
                || block instanceof gregtech.content.block.inventory.UsbSwitchBlock
                || block instanceof gregtech.content.block.inventory.DrawerQuadBlock
                || block instanceof gregtech.content.block.misc.AdvancedCraftingTableBlock
                || path.startsWith("axle_")
                || path.startsWith("gearbox_")
                || block.getClass().getSimpleName().endsWith("ControllerBlock")
                || block instanceof gregtech.content.block.machine.MultiblockPortBlock) return Tool.WRENCH;
        var sound = block.defaultBlockState().getSoundType();
        if (sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD) return Tool.AXE;
        if (sound == SoundType.WOOL) return Tool.SHEARS;
        if (sound == SoundType.SAND || sound == SoundType.GRAVEL || sound == SoundType.SNOW) return Tool.SHOVEL;
        return Tool.PICKAXE;
    }

    public static int level(Block block) {
        if (block instanceof gregtech.content.block.machine.TankBlock
                || block instanceof gregtech.content.block.machine.CreativeFluidTankBlock
                || block instanceof gregtech.content.block.energy.CreativeEnergyBlock) return 0;
        var original = source(block);
        if (original.isPresent()) return original.get().level();
        if (block instanceof MaterialPipeBlock pipe) return pipe.harvestLevel();
        if (block instanceof WireMaterialLike wire)
            return Math.max(0, wire.spec().material().getToolQuality());
        if (block instanceof SignalWireBlock wire)
            return Math.max(0, wire.material().getToolQuality());
        if (block instanceof gregtech.content.block.misc.LongDistPipeBlock || isFixedLevelWire(block)) return 3;
        if (block instanceof gregtech.content.block.misc.LongDistEndpointBlock endpoint)
            return endpoint.material().getToolQuality();
        if (block instanceof gregtech.content.block.misc.LongDistanceTransformerBlock endpoint)
            return endpoint.material().getToolQuality();
        if (block instanceof gregtech.content.block.BookShelfBlock shelf
                && shelf.variant().metal())
            return Math.max(0, shelf.variant().material().getToolQuality());
        if (block instanceof gregtech.content.block.misc.BarsBlock bars) return bars.harvestLevel();
        if (block instanceof gregtech.content.block.RockOreBlock ore)
            return ore.oreSpec().harvestLevel();
        if (block instanceof gregtech.content.block.misc.ConcreteBlock concrete) return concrete.reinforced() ? 3 : 1;
        if (block instanceof gregtech.content.block.stone.GTStoneBlock stone)
            return stone.stoneType().harvestLevel();
        if (block instanceof gregtech.content.block.stone.GTStoneSlabBlock slab)
            return slab.stoneType().harvestLevel();
        if (block instanceof gregtech.content.block.inventory.LogisticsMassStorageBlock logistics)
            return Math.max(0, logistics.constructionMaterial().getToolQuality());
        if (block instanceof gregtech.content.block.inventory.MassStorageBlock storage && storage.material() != null)
            return Math.max(0, storage.material().getToolQuality());
        var m = ItemMaterialForms.nativeBlockForm(block);
        if (m != null && tool(block) == Tool.PICKAXE) return m.blockPrefix().harvestLevel(m.material());
        return 0;
    }

    private static boolean isFixedLevelWire(Block block) {
        return block instanceof LaserFiberBlock || block instanceof LogisticsWireBlock;
    }
    /** State-sensitive source ore policy; unrelated blocks retain their existing contract. */
    public static int level(net.minecraft.world.level.block.state.BlockState state) {
        return OreHostPhysics.params(state)
                .map(SourceOreHostPhysics.Params::harvest)
                .orElseGet(() -> level(state.getBlock()));
    }

    public static Tool tool(net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof gregtech.content.block.OreBlock
                && gregtech.content.block.OreBlock.stoneOf(state).isSediment()) return Tool.SHOVEL;
        return OreHostPhysics.params(state).map(p -> Tool.valueOf(p.tool())).orElseGet(() -> tool(state.getBlock()));
    }

    public static String tag(Tool tool) {
        return BlockHarvestNames.tag(tool.name());
    }
}
