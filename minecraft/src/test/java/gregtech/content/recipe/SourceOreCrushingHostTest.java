package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.content.recipe.SourceOreCrushingAdapter.Domain;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class SourceOreCrushingHostTest {
    @Test
    void legacyBrokenTagsDegradeCleanlyToNormalHost() {
        var legacy120 = new CompoundTag();
        var state = new CompoundTag();
        state.putString("stone", "stone_basalt");
        state.putString("broken", "true");
        legacy120.put("BlockStateTag", state);

        String basaltHost = SourceOreCrushingAdapter.hostId(null, legacy120);
        assertEquals("stone_basalt", basaltHost);
        assertEquals(
                Domain.SOURCE_PROFILE,
                SourceOreCrushingAdapter.classifyHostId(basaltHost).domain());

        var legacyStoneBroken = new CompoundTag();
        var stoneOnlyBroken = new CompoundTag();
        stoneOnlyBroken.putString("broken", "true");
        legacyStoneBroken.put("BlockStateTag", stoneOnlyBroken);
        assertEquals("stone", SourceOreCrushingAdapter.hostId(null, legacyStoneBroken));

        String sandHost = SourceOreCrushingAdapter.hostId(Map.of("stone", "sand", "broken", "true"), null);
        assertEquals("sand", sandHost);
        assertEquals(
                Domain.SOURCE_NO,
                SourceOreCrushingAdapter.classifyHostId(sandHost).domain());
        assertEquals(
                Domain.SOURCE_PROFILE,
                SharedOilSandRows.classifyHostId(sandHost).domain());
    }

    @Test
    void legacyBlockEntityTagAndMalformedTagsKeepStrictClassification() {
        var legacyEntity = new CompoundTag();
        var be = new CompoundTag();
        be.putString("stone", "deepslate");
        legacyEntity.put("BlockEntityTag", be);
        assertEquals("deepslate", SourceOreCrushingAdapter.hostId(null, legacyEntity));
        assertEquals(
                Domain.SOURCE_PROFILE,
                SourceOreCrushingAdapter.classifyHostId("deepslate").domain());

        var malformed = new CompoundTag();
        malformed.putString("BlockStateTag", "not_a_compound");
        String bad = SourceOreCrushingAdapter.hostId(null, malformed);
        assertEquals("", bad);
        assertEquals(
                Domain.UNKNOWN_HOST,
                SourceOreCrushingAdapter.classifyHostId(bad).domain());
        assertEquals(Domain.UNKNOWN_HOST, SharedOilSandRows.classifyHostId(bad).domain());

        assertEquals(
                Domain.UNKNOWN_HOST,
                SourceOreCrushingAdapter.classifyHostId("tuff").domain());
        assertEquals(
                Domain.SOURCE_NO, SharedOilSandRows.classifyHostId("bedrock").domain());
    }
}
