package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

final class LongFluidStorageTest {

    @Test
    void functionCapacityLookupScalesTaggedAndDirectKeys() {
        var storage = new LongFluidStorage(1_000);
        storage.adjustableCapacity(
                key -> switch (key) {
                    case "minecraft:water", "gt6ce:mineral_water", "gt6ce:distilled_water" -> 100_000L;
                    default -> 0L;
                },
                2L);

        assertEquals(200_000L, storage.capacity("minecraft:water"));
        assertEquals(200_000L, storage.capacity("gt6ce:mineral_water"));
        assertEquals(200_000L, storage.capacity("gt6ce:distilled_water"));
        assertEquals(1_000L, storage.capacity("gt6ce:steam"));
        assertEquals(1_000L, storage.capacity(null));
    }

    @Test
    void mapCapacityOverloadRemainsCompatible() {
        var storage = new LongFluidStorage(1_000);
        storage.adjustableCapacity(Map.of("minecraft:water", 4_500L), 2L);

        assertEquals(9_000L, storage.capacity("minecraft:water"));
        assertEquals(1_000L, storage.capacity("gt6ce:mineral_water"));
    }
}
