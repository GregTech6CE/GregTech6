package gregtech.content.cover;

import gregtech.api.addon.platform.EnergyBlock;
import gregtech.api.platform.machine.MachineControl;
import gregtech.bridge.stack.StackData;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;

/** Server behavior for the original interactive panels, scales and cover gate. No client dependency. */
public final class PanelCoverRuntime {
    public static final String VALUE = "gt.panel.value",
            STYLE = "gt.panel.style",
            RESET = "gt.panel.reset",
            COUNTDOWN = "gt.panel.countdown";
    private final PanelCoverHost host;
    private final int[] signals = new int[6];
    private final boolean[] strong = new boolean[6];
    private boolean stopped, restore = true;
    private int disabledFaces;
    private long utilityTick = Long.MIN_VALUE;

    public PanelCoverRuntime(PanelCoverHost host) {
        this.host = host;
    }

    public boolean stopped() {
        return stopped;
    }

    public static int value(ItemStack stack) {
        return StackData.getInt(stack, VALUE, 0);
    }

    public static int style(ItemStack stack) {
        return StackData.getInt(stack, STYLE, 0);
    }

    public void loaded() {
        restore = true;
    }

    public void restoreStopped(boolean value) {
        stopped = value;
        restore = true;
    }

    private boolean server() {
        return host.coverOwner().getLevel() != null
                && !host.coverOwner().getLevel().isClientSide
                && !host.coverOwner().isRemoved();
    }

    public int incoming(Direction side) {
        var owner = host.coverOwner();
        var level = owner.getLevel();
        var pos = owner.getBlockPos().relative(side);
        return level != null && level.hasChunkAt(pos) ? level.getSignal(pos, side) : 0;
    }

    private MachineControl control(Direction side) {
        var c = host.coverControl(side);
        return c != null && c.available() ? c : null;
    }

    private gregtech.engine.sensor.ProgressSources.Access progress(Direction side) {
        if (host.coverOwner() instanceof gregtech.engine.sensor.ProgressSources.Provider) {
            var source = gregtech.engine.sensor.ProgressSources.find(host.coverOwner(), side);
            if (source != null) return source;
        }
        // Preserve existing direct/custom-host and generic contents fallback, only for progress panels.
        var c = control(side);
        if (c == null || !c.supportsProgress()) return null;
        return new gregtech.engine.sensor.ProgressSources.Access() {
            @Override
            public long value() {
                return c.progress();
            }

            @Override
            public long maximum() {
                return c.progressMax();
            }
        };
    }

    private long[] energy(Direction side) {
        if (host.coverOwner() instanceof EnergyBlock energy) {
            var types = energy.getEnergyCapacitorTypes(side);
            if (!types.isEmpty()) {
                var type = types.iterator().next();
                return new long[] {energy.getEnergyStored(type, side), energy.getEnergyCapacity(type, side)};
            }
        }
        return null;
    }

    public boolean canAttach(Direction side, ItemStack stack) {
        if (!ComponentCoverRuntime.canAttach(host, side, stack)) return false;
        if (host.coverOwner() instanceof gregtech.content.logistics.LogisticsCoverHost logistics
                && !logistics.logisticsCovers().get(side).isEmpty()) return false;
        // GT6 logistics covers only attach to ITileEntityLogistics; ordinary machines and pipes
        // must not accept them merely because they are registered cover items.
        if (gregtech.content.logistics.LogisticsCoverType.of(stack) != null)
            return host.coverOwner() instanceof gregtech.content.logistics.LogisticsHost logistics
                    && logistics.canLogistics(null);
        var id = CoverItems.behavior(stack);
        if (PanelCover.of(stack) == PanelCover.PROGRESS) return progress(side) != null;
        var candidateControl = control(side);
        if (CoverItems.TAG_SELECTOR.equals(id)) return candidateControl != null && candidateControl.supportsMode();
        // Original bare redstone wire inherits the insulated host class too; both accept these attachments.
        if (CoverItems.REDSTONE_TORCH.equals(id) || CoverItems.REDSTONE_REPEATER.equals(id))
            return host.coverOwner() instanceof gregtech.content.blockentity.energy.SignalWireBlockEntity
                    && host.coverOwner().getBlockState().getBlock()
                            instanceof gregtech.content.block.energy.SignalWireBlock;
        if (CoverAttachmentBehaviors.DRAIN.equals(id) || CoverAttachmentBehaviors.AIR_VENT.equals(id))
            return host.componentTicks()
                    && host.componentFluids(side) != null
                    && host.componentFluids(side).getTanks() > 0;
        if (CoverUtilityBehaviors.FILTER_ITEM.equals(id))
            return host.componentItems(side) != null
                    && !(host instanceof PipeCoverHost pipe && pipe.blocksPipeConnection(side, id));
        if (CoverUtilityBehaviors.FILTER_FLUID.equals(id))
            return host.componentFluids(side) != null
                    && host.componentFluids(side).getTanks() > 0;
        if (CoverUtilityBehaviors.PRESSURE_VALVE.equals(id))
            return host instanceof PipeCoverHost pipe
                    && pipe.supportsPressureValve()
                    && !pipe.blocksPipeConnection(side, id);
        if (CoverUtilityBehaviors.RETRIEVER_ITEM.equals(id))
            return host instanceof PipeCoverHost pipe && pipe.supportsItemRetriever();
        if (MachineCoverSpec.of(stack) != null) return candidateControl != null && candidateControl.supportsSwitch();
        var panel = PanelCover.of(stack);
        if (panel == null) return CoverItems.isCover(stack);
        var c = control(side);
        if (panel.selector()) return c != null && c.supportsMode();
        if (panel == PanelCover.STATUS) return c != null && c.supportsSwitch();
        if (panel.energy()) return energy(side) != null;
        return true;
    }

    public void attached(Direction side) {
        ComponentCoverRuntime.attached(host, side);
        var stack = host.getCover(side);
        var panel = PanelCover.of(stack);
        var c = control(side);
        // The machine's live status is never a saved property of the loose display item.
        if (panel == PanelCover.STATUS) StackData.putInt(stack, VALUE, 0);
        if (panel != null && panel.selector() && c != null) StackData.putInt(stack, VALUE, c.mode() & 15);
        refreshStopped();
        CoverConnections.attached(host, side);
        changed();
        decorativeSound(stack);
    }

    public void changed() {
        var owner = host.coverOwner();
        owner.setChanged();
        if (server())
            owner.getLevel().sendBlockUpdated(owner.getBlockPos(), owner.getBlockState(), owner.getBlockState(), 2);
    }

    private boolean setValue(ItemStack stack, int value) {
        if (value(stack) == value) return false;
        StackData.putInt(stack, VALUE, value);
        return true;
    }
    /**
     * Original 15-step scale or 10-step display quantisation, evaluated without
     * overflowing the long product used by the original formula.
     */
    public static int scale(long amount, long capacity, int maximum) {
        if (amount <= 0 || capacity <= 0) return 0;
        if (amount >= capacity) return maximum;
        // floor((capacity-amount)*(maximum-1)/capacity), using exact integer arithmetic.
        long remaining = capacity - amount;
        int quotient = remaining <= Long.MAX_VALUE / (maximum - 1)
                ? (int) (remaining * (maximum - 1) / capacity)
                : java.math.BigInteger.valueOf(remaining)
                        .multiply(java.math.BigInteger.valueOf(maximum - 1))
                        .divide(java.math.BigInteger.valueOf(capacity))
                        .intValue();
        return maximum - 1 - Math.min(maximum - 2, quotient);
    }

    private void refreshStopped() {
        if (!host.hasAttachedCovers()) stopped = false;
        // Removing CoverControllerCovers leaves its stopped flag latched until all covers are gone.
        // GT6 evaluates cover controllers in side order; the final one owns the shared stopped flag.
        boolean controller = false;
        for (var side : Direction.values()) {
            var stack = host.getCover(side);
            if (PanelCover.of(stack) != PanelCover.CONTROLLER) continue;
            if (CoverAdmission.activeSide(host.coverOwner(), side)) {
                stopped = (incoming(side) > 0) == MachineCoverSpec.inverted(stack);
                controller = true;
            } else if (!controller) stopped = false;
        }
    }
    /**
     * Releases any machine control held by covers on {@code host} when the host is removed,
     * without running live control ticks, connection rewrites, sounds, or sync on the dying host.
     */
    public static void releaseControlsOnRemoval(PanelCoverHost host) {
        if (!host.hasAttachedCovers()) return;
        for (var side : Direction.values()) {
            var stack = CoverAdmission.activeCover(host, side);
            if (!stack.isEmpty()) releaseControl(host, side, stack);
        }
    }

    private static void releaseControl(PanelCoverHost host, Direction side, ItemStack stack) {
        var panel = PanelCover.of(stack);
        var spec = MachineCoverSpec.of(stack);
        boolean resetEnable = spec != null && !spec.detector() || panel == PanelCover.STATUS;
        boolean resetMode =
                panel != null && panel.selector() || CoverItems.TAG_SELECTOR.equals(CoverItems.behavior(stack));
        if (!resetEnable && !resetMode) return;
        var c = host.coverControl(side);
        if (c == null || !c.available()) return;
        if (resetEnable) c.setEnabled(true);
        if (resetMode) c.setMode(0);
    }

    /** Caller has already freed the face; detached items carry the default cover configuration. */
    public ItemStack removed(Direction side, ItemStack stack) {
        // Native stores can resample after clearing the slot, so its previous mask bit is not authoritative.
        if (CoverAdmission.activeSide(host.coverOwner(), side)) releaseControl(host, side, stack);
        disabledFaces &= ~(1 << side.ordinal());
        refreshStopped();
        if (host.coverOwner() instanceof gregtech.content.blockentity.CoveredBlockEntity covered)
            covered.refreshPortAccess();
        changed();
        afterTick();
        CoverWorldInteraction.removalSound(host.coverOwner(), stack);
        CoverWorldInteraction.removed(host.coverOwner());
        return CoverStackData.detached(stack);
    }
    /** Original CoverTextureSimple uses its wood/stone dig sound on placement. */
    private void decorativeSound(ItemStack stack) {
        if (server() && stack.getItem() instanceof gregtech.content.item.PanelItemView panel) {
            var owner = host.coverOwner();
            owner.getLevel()
                    .playSound(
                            null,
                            owner.getBlockPos(),
                            panel.panelSpec().kind().equals("wood")
                                    ? net.minecraft.sounds.SoundEvents.WOOD_BREAK
                                    : net.minecraft.sounds.SoundEvents.STONE_BREAK,
                            net.minecraft.sounds.SoundSource.BLOCKS,
                            1F,
                            1F);
        }
    }
    /**
     * Applies the port's pre-work controls and selector state. Button reset currently
     * runs here; the original button panel resets in its post-work cover callback.
     * The one-shot restore flag is also consumed here, even when stopped skips selectors.
     */
    public void beforeTick() {
        if (!server()) return;
        boolean wasStopped = stopped;
        // A switch or selector can have latched the controller before its face became internal.
        // Release it once, before sampling any remaining outward controls, not on every tick.
        if (host.coverOwner() instanceof gregtech.engine.multiblock.tracking.TrackedMultiblock
                || host.coverOwner() instanceof gregtech.content.blockentity.machine.MultiblockPortBlockEntity) {
            int disabled = 0;
            for (var side : Direction.values()) {
                var stack = host.getCover(side);
                if (stack.isEmpty() || CoverAdmission.activeSide(host.coverOwner(), side)) continue;
                int bit = 1 << side.ordinal();
                disabled |= bit;
                if ((disabledFaces & bit) == 0) releaseControl(host, side, stack);
            }
            if (disabledFaces != disabled) restore = true;
            disabledFaces = disabled;
        }
        refreshStopped();
        boolean changed = wasStopped != stopped;
        if (changed)
            for (var face : Direction.values())
                if (PanelCover.of(CoverAdmission.activeCover(host, face)) == PanelCover.SHUTTER)
                    CoverConnections.update(host, face, !shuttered(face));
        for (var side : Direction.values()) {
            var stack = CoverAdmission.activeCover(host, side);
            if (stack.isEmpty()) continue;
            if (!stopped && CoverItems.TAG_SELECTOR.equals(CoverItems.behavior(stack))) {
                var c = control(side);
                if (c != null && c.supportsMode()) c.setMode(CoverItems.selectorTag(stack));
            }
            if (host instanceof PanelCoverHost.Controlled) continue;
            var spec = MachineCoverSpec.of(stack);
            if (spec == null || spec.detector()) continue;
            var c = control(side);
            if (c != null)
                c.setEnabled(spec.allows(
                        new MachineCoverSpec.State(
                                host.coverPossible(side), c.running(), c.active(), host.coverSuccess(side)),
                        incoming(side),
                        MachineCoverSpec.inverted(stack),
                        host.coverOwner().getLevel().getGameTime()));
        }
        for (var side : Direction.values()) {
            var stack = CoverAdmission.activeCover(host, side);
            var panel = PanelCover.of(stack);
            if (stopped || panel == null || !panel.selector()) continue;
            var c = control(side);
            if (c == null || !c.supportsMode()) continue;
            if (panel == PanelCover.REDSTONE) c.setMode(incoming(side));
            else if (restore) c.setMode(value(stack) & 15);
            if (panel == PanelCover.BUTTONS && StackData.hasAnyData(stack)) {
                int ticks = StackData.getInt(stack, COUNTDOWN, 0);
                if (ticks > 1) {
                    StackData.putInt(stack, COUNTDOWN, --ticks);
                    host.coverOwner().setChanged();
                    if (ticks == 1) c.setMode(0);
                }
            }
            changed |= setValue(stack, c.mode() & 15);
        }
        restore = false;
        if (changed) changed();
    }

    public void afterTick() {
        if (!server()) return;
        long now = host.coverOwner().getLevel().getGameTime();
        if (utilityTick != now) {
            utilityTick = now;
            tickAttachments(now);
        }
        boolean visualChanged = false, signalChanged = false;
        MachineCoverSpec.State activity = null;
        int conducted = 0;
        for (var side : Direction.values())
            if (PanelCover.of(CoverAdmission.activeCover(host, side)) == PanelCover.CONDUCTOR_IN)
                conducted = Math.max(conducted, incoming(side));
        for (var side : Direction.values()) {
            var stack = CoverAdmission.activeCover(host, side);
            var panel = PanelCover.of(stack);
            int signal = 0;
            boolean power = false;
            if (panel != null) {
                int value = value(stack);
                switch (panel) {
                    case PROGRESS -> {
                        var source = progress(side);
                        value = source == null ? 0 : scale(source.value(), source.maximum(), 15);
                    }
                    case ENERGY, ENERGY_DISPLAY -> {
                        var energy = energy(side);
                        value = energy == null ? 0 : scale(energy[0], energy[1], panel == PanelCover.ENERGY ? 15 : 10);
                    }
                    case STATUS -> {
                        var c = control(side);
                        value = 0;
                        if (host.coverSupportsPossible()) value |= 32 | (host.coverPossible(side) ? 1 : 0);
                        if (c != null)
                            value |= 64
                                    | 128
                                    | 256
                                    | (c.running() ? 2 : 0)
                                    | (c.active() ? 4 : 0)
                                    | (c.enabled() ? 8 : 0);
                    }
                    case CONDUCTOR_OUT -> value = conducted;
                    default -> {}
                }
                visualChanged |= setValue(stack, value);
                if (panel.output()) signal = Math.max(0, Math.min(15, value));
                if (panel == PanelCover.PROGRESS || panel == PanelCover.ENERGY)
                    if (MachineCoverSpec.inverted(stack)) signal = 15 - signal;
                power = panel.strongConfig() && MachineCoverSpec.strong(stack);
            }
            var spec = MachineCoverSpec.of(stack);
            // Hosts without explicit completion tracking inherit coverSuccess(side) == false.
            if (host instanceof PanelCoverHost.Controlled machine) {
                String id = CoverItems.behavior(stack);
                boolean torch = CoverItems.REDSTONE_TORCH.equals(id);
                boolean repeater = CoverItems.REDSTONE_REPEATER.equals(id);
                if (torch || repeater || spec != null && spec.detector()) {
                    if (activity == null) activity = machine.coverState();
                    if (torch || repeater) {
                        signal = CoverUtilityBehaviors.torchSignal(
                                torch
                                        ? CoverUtilityBehaviors.torchVisual(activity.running())
                                        : CoverUtilityBehaviors.repeaterVisual(activity.running()));
                    } else {
                        signal = spec.signal(activity, MachineCoverSpec.inverted(stack));
                        power = MachineCoverSpec.strong(stack);
                    }
                }
            } else if (spec != null && spec.detector()) {
                var c = control(side);
                signal = c == null
                        ? 0
                        : spec.signal(
                                new MachineCoverSpec.State(
                                        host.coverPossible(side), c.running(), c.active(), host.coverSuccess(side)),
                                MachineCoverSpec.inverted(stack));
                power = MachineCoverSpec.strong(stack);
            }
            if (host.coverOwner() instanceof gregtech.content.blockentity.energy.SignalWireBlockEntity wire) {
                var id = CoverItems.behavior(stack);
                if (CoverItems.REDSTONE_TORCH.equals(id)) signal = wire.signal() > 0 ? 0 : 15;
                else if (CoverItems.REDSTONE_REPEATER.equals(id)) signal = wire.signal() > 0 ? 15 : 0;
                if (CoverItems.REDSTONE_TORCH.equals(id) || CoverItems.REDSTONE_REPEATER.equals(id)) power = true;
            }
            int i = side.ordinal();
            if (signals[i] != signal || strong[i] != power) {
                boolean old = strong[i];
                signals[i] = signal;
                strong[i] = power;
                signalChanged = true;
                var owner = host.coverOwner();
                var neighbor = owner.getBlockPos().relative(side);
                if ((old || power) && owner.getLevel().hasChunkAt(neighbor))
                    owner.getLevel()
                            .updateNeighborsAt(neighbor, owner.getBlockState().getBlock());
            }
        }
        if (visualChanged) changed();
        if (signalChanged) {
            var owner = host.coverOwner();
            owner.getLevel()
                    .updateNeighborsAt(
                            owner.getBlockPos(), owner.getBlockState().getBlock());
        }
    }

    private void tickAttachments(long now) {
        if (stopped
                || !host.componentTicks()
                || host instanceof PanelCoverHost.Controlled
                || host instanceof PipeCoverHost) return;
        for (var side : Direction.values()) {
            var id = CoverItems.behavior(CoverAdmission.activeCover(host, side));
            if (!CoverAttachmentBehaviors.DRAIN.equals(id) && !CoverAttachmentBehaviors.AIR_VENT.equals(id)) continue;
            var sink = host.componentFluids(side);
            if (sink == null || sink.getTanks() == 0) continue;
            var owner = host.coverOwner();
            if (CoverAttachmentBehaviors.DRAIN.equals(id)) CoverAttachmentBehaviors.tickDrain(host, side, sink, now);
            else CoverAttachmentBehaviors.tickVent(owner.getLevel(), owner.getBlockPos(), side, sink, now);
        }
    }

    public int signal(Direction side) {
        int signal = signals[side.ordinal()];
        return signal == 0 || CoverAdmission.activeSide(host.coverOwner(), side) ? signal : 0;
    }

    public int strongSignal(Direction side) {
        return strong[side.ordinal()] ? signal(side) : 0;
    }

    public boolean shuttered(Direction side) {
        var stack = CoverAdmission.activeCover(host, side);
        return PanelCover.of(stack) == PanelCover.SHUTTER && (!MachineCoverSpec.inverted(stack) == stopped);
    }

    static boolean canConfigure(ItemStack stack, boolean cutter, boolean chisel) {
        var panel = PanelCover.of(stack);
        if (panel == null) {
            var spec = MachineCoverSpec.of(stack);
            return spec != null && !chisel && (cutter ? spec.detector() : spec.invertible());
        }
        if (chisel) return panel == PanelCover.BUTTONS || panel == PanelCover.STATUS;
        return cutter ? panel.strongConfig() : panel.invertible() || panel == PanelCover.BUTTONS;
    }

    public boolean configure(Direction side, boolean cutter, boolean chisel) {
        var stack = CoverAdmission.activeCover(host, side);
        if (!canConfigure(stack, cutter, chisel)) return false;
        if (!server()) return true;
        var panel = PanelCover.of(stack);
        if (panel == null) {
            StackData.putBoolean(
                    stack,
                    cutter ? "gt.cover.strong" : "gt.cover.inverted",
                    !(cutter ? MachineCoverSpec.strong(stack) : MachineCoverSpec.inverted(stack)));
            changed();
            afterTick();
            return true;
        }
        var tag = StackData.readOrEmpty(stack);
        if (chisel) tag.putInt(STYLE, Math.floorMod(style(stack) + 1, panel == PanelCover.BUTTONS ? 8 : 2));
        else if (cutter) tag.putBoolean("gt.cover.strong", !MachineCoverSpec.strong(stack));
        else if (panel == PanelCover.BUTTONS) {
            tag.putBoolean(RESET, !tag.getBoolean(RESET));
            tag.putInt(COUNTDOWN, 0);
        } else tag.putBoolean("gt.cover.inverted", !MachineCoverSpec.inverted(stack));
        StackData.write(stack, tag);
        refreshStopped();
        if (panel == PanelCover.SHUTTER) CoverConnections.update(host, side, !shuttered(side));
        changed();
        afterTick();
        return true;
    }

    public boolean click(Direction side, double u, double v) {
        return click(side, u, v, true);
    }

    boolean click(Direction side, double u, double v, boolean apply) {
        var stack = CoverAdmission.activeCover(host, side);
        var panel = PanelCover.of(stack);
        if (panel == null) return false;
        if (stopped && panel.selector()) return false;
        var c = control(side);
        if (panel == PanelCover.STATUS) {
            if (c == null || u < 10 / 16.0 || (Math.floorMod(style(stack), 2) == 0 ? v < 12 / 16.0 : v > 4 / 16.0))
                return false;
            if (apply && server()) {
                c.setEnabled(!c.enabled());
                afterTick();
            }
            return true;
        }
        if (panel != PanelCover.MANUAL && panel != PanelCover.BUTTONS && panel != PanelCover.EMITTER) return false;
        if (panel.selector() && (c == null || !c.supportsMode())) return false;
        int next = panel == PanelCover.BUTTONS
                ? Math.min(3, (int) (u * 4)) + 4 * Math.min(3, (int) (v * 4))
                : CoverFaceCoordinates.select(value(stack) & 15, u, v);
        if (next < 0) return false;
        if (apply && server()) {
            if (panel.selector()) next = c.setMode(next) & 15;
            setValue(stack, next);
            if (panel == PanelCover.BUTTONS && StackData.getBoolean(stack, RESET, false))
                StackData.putInt(stack, COUNTDOWN, 10);
            changed();
            afterTick();
        }
        return true;
    }
}
