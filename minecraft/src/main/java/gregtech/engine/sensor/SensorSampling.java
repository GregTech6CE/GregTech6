package gregtech.engine.sensor;

import gregtech.content.blockentity.sensor.SensorBlockEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;

/** Only sensors that actually ticked are sampled; never wakes unloaded chunks. */
public final class SensorSampling {
    private static final java.util.Map<Level, java.util.Set<SensorBlockEntity>> PENDING =
            new java.util.IdentityHashMap<>();

    private SensorSampling() {}

    public static void enqueue(SensorBlockEntity sensor) {
        var level = sensor.getLevel();
        if (level != null && !level.isClientSide)
            PENDING.computeIfAbsent(level, key -> new java.util.LinkedHashSet<>())
                    .add(sensor);
    }

    public static void finish(Level level) {
        if (level.isClientSide) return;
        var sensors = PENDING.remove(level);
        if (sensors == null) return;
        for (var sensor : sensors) {
            var pos = sensor.getBlockPos();
            if (!sensor.isRemoved() && level.hasChunkAt(pos) && level.getBlockEntity(pos) == sensor)
                SensorBlockEntity.measure(level, pos, sensor.getBlockState(), sensor);
        }
    }

    public static void unload(LevelAccessor level) {
        if (!level.isClientSide()) PENDING.remove(level);
    }
}
