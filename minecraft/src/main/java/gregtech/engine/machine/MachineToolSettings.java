package gregtech.engine.machine;

import gregtech.engine.energy.FaceConfig;
import net.minecraft.nbt.CompoundTag;

/** GT6's four processing modes and independent automatic-transfer switches. */
public final class MachineToolSettings {
    private static final String KEY = "gt.machine_tools";

    /** Screwdriver settings also apply to reactors that have no automatic transfers. */
    public static final class Mode {
        private int bits;

        public void cycle() {
            bits = (bits + 1) & 3;
        }

        public boolean emptyOutputsOnly() {
            return (bits & 1) != 0;
        }

        public boolean emptyInputsOnly() {
            return (bits & 2) != 0;
        }

        private CompoundTag encode() {
            var settings = new CompoundTag();
            settings.putByte("mode", (byte) bits);
            return settings;
        }

        public void save(CompoundTag tag) {
            if (bits == 0) tag.remove(KEY);
            else tag.put(KEY, encode());
        }

        public void load(CompoundTag tag) {
            bits = tag.getCompound(KEY).getByte("mode") & 3;
        }
    }

    public enum Transfer {
        ITEM_INPUT("item_input"),
        ITEM_OUTPUT("item_output"),
        FLUID_INPUT("fluid_input"),
        FLUID_OUTPUT("fluid_output");

        private final String key;

        Transfer(String key) {
            this.key = key;
        }

        public int side(FaceConfig faces) {
            return switch (this) {
                case ITEM_INPUT -> faces.itemAutoInput();
                case ITEM_OUTPUT -> faces.itemAutoOutput();
                case FLUID_INPUT -> faces.fluidAutoInput();
                case FLUID_OUTPUT -> faces.fluidAutoOutput();
            };
        }

        public String message(boolean enabled) {
            return "message.gt6ce.machine.auto_" + key + (enabled ? "_enabled" : "_disabled");
        }
    }

    private final Mode mode = new Mode();
    private int disabledTransfers;

    public Mode mode() {
        return mode;
    }

    public boolean enabled(Transfer transfer) {
        return (disabledTransfers & (1 << transfer.ordinal())) == 0;
    }

    public void toggle(Transfer transfer) {
        disabledTransfers ^= 1 << transfer.ordinal();
    }

    public void save(CompoundTag tag) {
        var settings = mode.encode();
        settings.putByte("disabled_transfers", (byte) disabledTransfers);
        tag.put(KEY, settings);
    }

    public void load(CompoundTag tag) {
        mode.load(tag);
        disabledTransfers = tag.getCompound(KEY).getByte("disabled_transfers") & 15;
    }
}
