package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class LongFluidStorageTest {

    @Test
    void functionCapacityLookupScalesTaggedAndDirectKeys() {
        var storage = new LongFluidStorage(1_000);
        storage.adjustableCapacity(
                key -> switch (key) {
                    case "minecraft:water", "gt6ce:mineral_water", "gt6ce:distilled_water" -> 100_000L;
                    case "gt6ce:negative" -> -500L;
                    default -> 0L;
                },
                2L);

        assertEquals(200_000L, storage.capacity("minecraft:water"));
        assertEquals(200_000L, storage.capacity("gt6ce:mineral_water"));
        assertEquals(200_000L, storage.capacity("gt6ce:distilled_water"));
        assertEquals(1_000L, storage.capacity("gt6ce:steam"));
        assertEquals(1_000L, storage.capacity("gt6ce:negative"));
        assertEquals(1_000L, storage.capacity(null));

        assertEquals(100_000L, storage.add(100_000L, "gt6ce:mineral_water"));
        assertEquals(100_000L, storage.amount());

        storage.adjustableCapacity((java.util.function.ToLongFunction<String>) null, 2L);
        assertEquals(100_000L, storage.capacity("gt6ce:mineral_water"));
    }

    @Test
    void mapCapacityOverloadRemainsCompatibleAndToleratesNullValues() {
        var storage = new LongFluidStorage(1_000);
        var capacities = new HashMap<String, Long>();
        capacities.put("minecraft:water", 4_500L);
        capacities.put("gt6ce:null_entry", null);
        storage.adjustableCapacity(capacities, 2L);

        assertEquals(9_000L, storage.capacity("minecraft:water"));
        assertEquals(1_000L, storage.capacity("gt6ce:mineral_water"));
        assertEquals(1_000L, storage.capacity("gt6ce:null_entry"));
        storage.adjustableCapacity((Map<String, Long>) null, 2L);
        assertEquals(1_000L, storage.capacity("minecraft:water"));
    }

    @Test
    void adjustableCapacitySaturatesOnOverflowAndIgnoresNonPositiveMultiplier() {
        var storage = new LongFluidStorage(1_000);
        storage.adjustableCapacity(key -> Long.MAX_VALUE / 2 + 10L, 2L);
        assertEquals(Long.MAX_VALUE, storage.capacity("minecraft:water"));

        storage.adjustableCapacity(key -> 100_000L, 0L);
        assertEquals(1_000L, storage.capacity("minecraft:water"));

        storage.adjustableCapacity(key -> 100_000L, -2L);
        assertEquals(1_000L, storage.capacity("minecraft:water"));
    }
}
