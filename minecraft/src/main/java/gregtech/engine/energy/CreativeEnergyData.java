package gregtech.engine.energy;

import gregtech.bridge.stack.BlockEntityData;
import gregtech.content.block.energy.CreativeEnergyBlockItem;
import gregtech.content.registry.GTBlockEntities;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** Canonical serialization for creative infinite energy producer item and block entity payloads. */
public final class CreativeEnergyData {
    public static final String TAG_RATE = "gt.creative_rate";
    public static final String TAG_PACKETS = "gt.creative_packets";
    public static final String TAG_ENABLED = "gt.creative_enabled";

    private CreativeEnergyData() {}

    public record Config(long rate, int packets, boolean enabled) {
        public static Config defaults(CreativeEnergySpec spec) {
            return new Config(spec.defaultRate(), spec.defaultPackets(), true);
        }

        public Config clamp(CreativeEnergySpec spec) {
            return new Config(
                    CreativeEnergyMath.clampRate(spec, rate), CreativeEnergyMath.clampPackets(spec, packets), enabled);
        }

        public boolean isDefault(CreativeEnergySpec spec) {
            return rate == spec.defaultRate() && packets == spec.defaultPackets() && enabled;
        }

        /** Configured nominal per-tick output rating (independent of live enabled/stopped state). */
        public long configuredTotalOutput(CreativeEnergySpec spec) {
            return spec.dualParam() ? CreativeEnergyMath.safeTotal(rate, packets) : rate;
        }
    }

    public static Config read(@Nullable ItemStack stack, CreativeEnergySpec spec) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof CreativeEnergyBlockItem)) {
            return Config.defaults(spec);
        }
        return readFromTag(BlockEntityData.read(stack), spec);
    }

    public static Config readFromTag(@Nullable CompoundTag tag, CreativeEnergySpec spec) {
        if (tag == null) return Config.defaults(spec);
        long rate = tag.contains(TAG_RATE, Tag.TAG_ANY_NUMERIC) ? tag.getLong(TAG_RATE) : spec.defaultRate();
        int packets = tag.contains(TAG_PACKETS, Tag.TAG_ANY_NUMERIC) ? tag.getInt(TAG_PACKETS) : spec.defaultPackets();
        boolean enabled = !tag.contains(TAG_ENABLED) || tag.getBoolean(TAG_ENABLED);
        return new Config(rate, packets, enabled).clamp(spec);
    }

    public static void writeToTag(CompoundTag tag, CreativeEnergySpec spec, Config config) {
        Config clamped = config.clamp(spec);
        tag.putLong(TAG_RATE, clamped.rate());
        if (spec.dualParam()) {
            tag.putInt(TAG_PACKETS, clamped.packets());
        } else {
            tag.remove(TAG_PACKETS);
        }
        tag.putBoolean(TAG_ENABLED, clamped.enabled());
    }

    /** Creates an ItemStack preserving non-default creative configuration (default stacks remain tag-free). */
    public static ItemStack createStack(Block block, CreativeEnergySpec spec, Config config) {
        ItemStack stack = new ItemStack(block);
        Config clamped = config.clamp(spec);
        if (clamped.isDefault(spec)) return stack;
        CompoundTag data = new CompoundTag();
        writeToTag(data, spec, clamped);
        BlockEntityData.write(stack, data, GTBlockEntities.CREATIVE_ENERGY.get());
        return stack;
    }
}
