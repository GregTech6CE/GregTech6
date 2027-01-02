package gregtech.content.item.behavior;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.energy.EnergyType;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.capability.BlockCapabilities;
import gregtech.bridge.platform.Mc;
import gregtech.content.data.BlockHarvestPolicy;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.tool.GTToolHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Nameable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * Portable/debug block diagnostics adapted from GT6 Behavior_Scanner and WD.scan.
 * GTMultiItems registers ScannerItem; ItemBehaviors gathers crop or block results,
 * then ScannerItem pays the returned section cost before sending chat lines.
 *
 * <p>Block properties replace old metadata. Class details start at scan level 10;
 * entity class output requires a level above 100. The portable scanner uses level 2.
 * Each reported native section currently costs 512 EU.</p>
 *
 * <p>Alignment remains incomplete. This scan omits physical weight, temperature,
 * compressed-volume and native progress-source diagnostics, even where the port
 * already has source interfaces/getters. Generic MachineControl also does not expose
 * original independent possible/success states, and the scanner currently treats any
 * control as an on/off and running-state source without checking optional support.</p>
 *
 * <p>The original isolated failures per section, requested block debug information,
 * and posted a mutable/cancellable BlockScanningEvent that could change the cost.
 * Those contracts are not implemented here. Legacy IC2/Galacticraft integrations
 * require a separate modern compatibility decision, not a same-name class port.</p>
 */
public final class BehaviorScanner {

    /** GT6 {@code CS.V[3]} ({@code CS}): the EU one scanned section costs ({@code WD}). */
    public static final long COST_PER_SECTION = gregtech.engine.tool.ScannerEnergyRules.SECTION_COST;

    /** GT6 {@code WD}: from this scan level on the Java classes are printed too. */
    public static final int CLASS_LEVEL = 10;

    /** GT6 {@code Behavior_Scanner}: from this scan level on a clicked entity reports its class. */
    public static final int ENTITY_LEVEL = 100;

    /** GT6 {@code MultiItemRandomTools}: the Portable Scanner scans at level 2. */
    public static final int PORTABLE_LEVEL = 2;

    /** GT6 {@code MultiItemRandomTools}: the Debug Scanner scans at {@code Integer.MAX_VALUE}. */
    public static final int DEBUG_LEVEL = Integer.MAX_VALUE;

    private BehaviorScanner() {}

    /**
     * GT6 {@code WD.scan} ({@code WD}).
     *
     * @param level     the level the scanned block stands in
     * @param pos       the scanned block
     * @param side      the face that was clicked; every block-entity getter is asked about it
     * @param scanLevel GT6's scan level ({@link #PORTABLE_LEVEL} or {@link #DEBUG_LEVEL})
     * @param player    the scanning player, or {@code null} for GT6's auto-tool case
     * @param out the current diagnostic lines; supported sections and costs still differ from GT6
     * @return the EU the scan costs, i.e. {@code COST_PER_SECTION} per reported section
     */
    public static long scan(
            Level level, BlockPos pos, Direction side, int scanLevel, @Nullable Player player, List<Component> out) {
        if (out == null) return 0L;
        List<Component> lines = new ArrayList<>();
        long cost = 0L;

        BlockState state = level.getBlockState(pos);
        var block = state.getBlock();
        var be = level.getBlockEntity(pos);

        // WD — the block-level header, which the original never charges for.
        lines.add(Component.translatable("message.gt6ce.scanner.coords", pos.getX(), pos.getY(), pos.getZ()));
        lines.add(Component.translatable(
                "message.gt6ce.scanner.name_state", blockName(level, pos, be), stateProperties(state)));
        var id = Mc.blockId(block);
        lines.add(Component.translatable(
                "message.gt6ce.scanner.registry",
                id == null
                        ? Component.translatable("message.gt6ce.scanner.unknown")
                        : Component.literal(id.toString())));
        if (scanLevel >= CLASS_LEVEL) {
            lines.add(Component.translatable(
                    "message.gt6ce.scanner.block_class", block.getClass().getName()));
            if (be != null)
                lines.add(Component.translatable(
                        "message.gt6ce.scanner.tile_class", be.getClass().getName()));
        }
        double resistance = block.getExplosionResistance();
        lines.add(Component.translatable(
                "message.gt6ce.scanner.hardness_blast",
                state.getDestroySpeed(level, pos),
                blastResistance(resistance)));
        lines.add(harvestLine(state));
        if (state.is(BlockTags.BEACON_BASE_BLOCKS))
            lines.add(Component.translatable("message.gt6ce.scanner.beacon_base"));

        if (be != null) {
            // WD.scan charges each supported state interface separately. This adapter
            // currently treats every MachineControl as both on/off and running-capable.
            MachineControl control = MachineControl.find(be, side);
            if (control != null) {
                if (control.supportsProgress() && control.progressMax() > 0) {
                    cost += COST_PER_SECTION;
                    lines.add(Component.translatable(
                            "message.gt6ce.scanner.progress", control.progress(), control.progressMax()));
                }
                cost += COST_PER_SECTION;
                Component stateText = Component.translatable(
                        control.enabled() ? "message.gt6ce.scanner.state.on" : "message.gt6ce.scanner.state.off");
                cost += COST_PER_SECTION;
                Component runningText = Component.translatable(
                        control.active()
                                ? "message.gt6ce.scanner.running.actively"
                                : control.running()
                                        ? "message.gt6ce.scanner.running.passively"
                                        : "message.gt6ce.scanner.running.not_possible");
                if (control.supportsMode()) {
                    cost += COST_PER_SECTION;
                    lines.add(Component.translatable(
                            "message.gt6ce.scanner.control_with_mode", stateText, control.mode(), runningText));
                } else {
                    lines.add(Component.translatable("message.gt6ce.scanner.control", stateText, runningText));
                }
            }

            // WD — ITileEntityEnergy.
            if (be instanceof EnergyBlock energy) {
                cost += COST_PER_SECTION;
                for (EnergyType type : energy.getEnergyTypes(side)) {
                    lines.add(Component.translatable(
                            "message.gt6ce.scanner.energy_input",
                            energy.getEnergySizeInputMin(type, side),
                            energy.getEnergySizeInputMax(type, side),
                            type.name()));
                    lines.add(Component.translatable(
                            "message.gt6ce.scanner.energy_output",
                            energy.getEnergySizeOutputMin(type, side),
                            energy.getEnergySizeOutputMax(type, side),
                            type.name()));
                }
            }
            // WD — ITileEntityEnergyDataCapacitor.
            if (be instanceof EnergyBlock capacitor) {
                var capacitorTypes = capacitor.getEnergyCapacitorTypes(side);
                if (!capacitorTypes.isEmpty()) {
                    cost += COST_PER_SECTION;
                    for (EnergyType type : capacitorTypes) {
                        lines.add(Component.translatable(
                                "message.gt6ce.scanner.energy_stored",
                                capacitor.getEnergyStored(type, side),
                                capacitor.getEnergyCapacity(type, side),
                                type.name()));
                    }
                }
            }
            // WD — modern fluid capabilities expose tanks on the clicked face.
            GTFluidHandler handler = BlockCapabilities.fluidHandler(be, side);
            if (handler == null && be instanceof GTFluidHandler direct) {
                handler = direct;
            }
            if (handler != null) {
                cost += COST_PER_SECTION;
                for (int i = 0; i < handler.getTanks(); i++) {
                    FluidAmount fluid = handler.getFluidInTank(i);
                    Component fluidName = fluid.isEmpty()
                            ? Component.translatable("message.gt6ce.scanner.tank_empty")
                            : fluid.displayName();
                    lines.add(Component.translatable(
                            "message.gt6ce.scanner.tank", i, fluid.amount(), handler.getTankCapacity(i), fluidName));
                }
            }
        }

        // Original debug providers and the cancellable scan event run before this return.
        out.addAll(lines);
        return cost;
    }

    /**
     * GT6 {@code Behavior_Scanner} and: an entity clicked with a scanner whose
     * level is above {@link #ENTITY_LEVEL} reports its class name.
     *
     * @return the line to chat, or empty when this scanner's level is too low
     */
    public static Optional<String> scanEntity(Entity entity, int scanLevel) {
        if (entity == null || scanLevel <= ENTITY_LEVEL) return Optional.empty();
        return Optional.of(entity.getClass().getName());
    }

    /**
     * GT6 {@code WD}: the block entity's inventory name when it has one, else the block's
     * name.
     *
     * <p>{@code IInventory.getInventoryName()} became {@link Nameable#getCustomName()} in 1.20.1;
     * the original's "name is set" test is {@link Nameable#hasCustomName()}.</p>
     */
    private static Component blockName(
            Level level, BlockPos pos, @Nullable net.minecraft.world.level.block.entity.BlockEntity be) {
        if (be instanceof Nameable nameable && nameable.hasCustomName()) {
            Component name = nameable.getCustomName();
            if (name != null && !name.getString().isEmpty()) return name;
        }
        return level.getBlockState(pos).getBlock().getName();
    }

    /**
     * The port's replacement for GT6's {@code "  MetaData: " + aMeta} ({@code WD}); see the
     * class javadoc.
     */
    private static String stateProperties(BlockState state) {
        Map<Property<?>, Comparable<?>> values = state.getValues();
        if (values.isEmpty()) return "{}";
        List<String> parts = new ArrayList<>(values.size());
        for (var entry : values.entrySet()) {
            parts.add(entry.getKey().getName() + "=" + entry.getValue());
        }
        parts.sort(null);
        return "{" + String.join(", ", parts) + "}";
    }

    /**
     * GT6 {@code LH.getToolTipBlastResistance} ({@code LH}) without the colour codes: the
     * resistance as {@code int.frac} plus the same verdict words ({@code LH}).
     *
     * <p>The last bracket, {@code "(IC2 Nukes can still go through!)"}, is dropped: it needs
     * {@code COMPAT_IC2.isExplosionWhitelisted(block)}, and the port has no IC2.</p>
     */
    public static Component blastResistance(double resistance) {
        var info = gregtech.content.tool.ConsumableRules.blastResistanceInfo(resistance);
        return Component.translatable(
                "message.gt6ce.scanner.blast_resistance",
                info.formattedValue(),
                Component.translatable(info.ratingKey()));
    }

    /**
     * GT6 {@code WD}: {@code "Hand-Harvestable, but X is faster"} when neither a tool
     * nor a level is required, else {@code "Tool to Harvest: X (level)"}.
     *
     * <p>1.20.1's {@code requiresCorrectToolForDrops()} is the port's closest answer to GT6's
     * {@code getHarvestLevel(meta) == 0 && material.isAdventureModeExempt()}, and the tool name and
     * level come from the port's own two tables: {@link BlockHarvestPolicy#tool} and
     * {@link GTToolHelper#requiredHarvestLevel}.</p>
     */
    public static Component harvestLine(BlockState state) {
        BlockHarvestPolicy.Tool tool = BlockHarvestPolicy.tool(state);
        int level = GTToolHelper.requiredHarvestLevel(state);
        if (!state.requiresCorrectToolForDrops()) {
            String toolKey = gregtech.engine.block.OriginalBlockTooltipRules.harvestToolKey(tool.name());
            return toolKey == null
                    ? Component.translatable("tooltip.gt6ce.ui.hand_harvest")
                    : Component.translatable("message.gt6ce.scanner.harvest_hand", toolName(tool));
        }
        return Component.translatable("message.gt6ce.scanner.harvest_tool", toolName(tool), level);
    }

    /** GT6 {@code Code.capitalise(tHarvestTool)} ({@code WD}); {@code HAND} prints as None. */
    public static Component toolName(BlockHarvestPolicy.Tool tool) {
        return Component.translatable(
                switch (tool) {
                    case PICKAXE -> "message.gt6ce.scanner.tool.pickaxe";
                    case AXE -> "message.gt6ce.scanner.tool.axe";
                    case SHOVEL -> "message.gt6ce.scanner.tool.shovel";
                    case SWORD -> "message.gt6ce.scanner.tool.sword";
                    case WRENCH -> "message.gt6ce.scanner.tool.wrench";
                    case CROWBAR -> "message.gt6ce.scanner.tool.crowbar";
                    case CUTTER -> "message.gt6ce.scanner.tool.cutter";
                    case SHEARS -> "message.gt6ce.scanner.tool.shears";
                    case HAND -> "message.gt6ce.scanner.tool.none";
                });
    }
}
