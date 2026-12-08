package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.block.stone.OreHostFacts;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class SourceOreCrushingHostTest {
    @Test
    void legacyBlockStateTagsAndBrokenKeysDecodeToHostProfiles() {
        var legacy120 = new CompoundTag();
        var state = new CompoundTag();
        state.putString("stone", "stone_basalt");
        state.putString("broken", "true");
        legacy120.put("BlockStateTag", state);

        String basaltHost = SharedOreCrushingRows.hostId(null, legacy120);
        assertEquals("basalt", basaltHost);
        var basaltProfile = OreHostFacts.hostProfile(basaltHost);
        assertNotNull(basaltProfile);
        assertEquals("Basalt", basaltProfile.gangueMaterial());
        assertEquals("basalt", SharedOreCrushingRows.hostId(Map.of("stone", "basalt"), null));

        var legacyStoneBroken = new CompoundTag();
        var stoneOnlyBroken = new CompoundTag();
        stoneOnlyBroken.putString("broken", "true");
        legacyStoneBroken.put("BlockStateTag", stoneOnlyBroken);
        assertEquals("stone", SharedOreCrushingRows.hostId(null, legacyStoneBroken));

        String sandHost = SharedOreCrushingRows.hostId(Map.of("stone", "sand", "broken", "true"), null);
        assertEquals("sand", sandHost);
        assertNull(OreHostFacts.hostProfile(sandHost));
        assertNotNull(SourceOilSandRules.hostProfile(sandHost));
    }

    @Test
    void legacyBlockEntityTagAndMalformedTagsHandleInvalidHostsCleanly() {
        var legacyEntity = new CompoundTag();
        var be = new CompoundTag();
        be.putString("stone", "deepslate");
        legacyEntity.put("BlockEntityTag", be);
        assertEquals("deepslate", SharedOreCrushingRows.hostId(null, legacyEntity));
        var deepslate = OreHostFacts.hostProfile("deepslate");
        assertNotNull(deepslate);
        assertTrue(deepslate.hexoriumAdjusted());

        var malformed = new CompoundTag();
        malformed.putString("BlockStateTag", "not_a_compound");
        String bad = SharedOreCrushingRows.hostId(null, malformed);
        assertEquals("", bad);
        assertNull(OreHostFacts.hostProfile(bad));
        assertNull(SourceOilSandRules.hostProfile(bad));

        var tuff = OreHostFacts.hostProfile("tuff");
        assertNotNull(tuff);
        assertEquals("oreTuff", tuff.sourcePrefix());
        assertFalse(tuff.hasGangue());
        assertNotNull(SourceOilSandRules.hostProfile("tuff"));
        assertNull(OreHostFacts.hostProfile("bedrock"));
        assertNull(SourceOilSandRules.hostProfile("bedrock"));
    }
}
