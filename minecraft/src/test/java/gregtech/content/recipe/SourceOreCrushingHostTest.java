package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import gregtech.content.block.OreHostStone;
import gregtech.content.block.stone.OreHostFacts;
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

        String basaltHost = OreHostStone.stackHost(null, legacy120, null).id();
        assertEquals("basalt", basaltHost);
        var basaltProfile = OreHostFacts.hostProfile(basaltHost);
        assertNotNull(basaltProfile);
        assertEquals("Basalt", basaltProfile.gangueMaterial());
        assertEquals("basalt", OreHostStone.stackHost("basalt", null, null).id());

        var legacyStoneBroken = new CompoundTag();
        var stoneOnlyBroken = new CompoundTag();
        stoneOnlyBroken.putString("broken", "true");
        legacyStoneBroken.put("BlockStateTag", stoneOnlyBroken);
        assertEquals(
                "stone", OreHostStone.stackHost(null, legacyStoneBroken, null).id());

        String sandHost = OreHostStone.stackHost("sand", null, null).id();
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
        assertEquals(
                "deepslate", OreHostStone.stackHost(null, legacyEntity, null).id());
        assertEquals(OreHostStone.DEEPSLATE, OreHostStone.stackHost(null, null, be));
        var deepslate = OreHostFacts.hostProfile("deepslate");
        assertNotNull(deepslate);
        assertTrue(deepslate.hexoriumAdjusted());

        var malformed = new CompoundTag();
        malformed.putString("BlockStateTag", "not_a_compound");
        assertNull(OreHostStone.stackHost(null, malformed, null));
        assertNull(OreHostStone.stackHost("unknown", legacyEntity, null));
        assertNull(OreHostStone.stackHost("", legacyEntity, null));
        be.putInt("stone", 12);
        assertNull(OreHostStone.stackHost(null, legacyEntity, null));
        assertNull(OreHostStone.stackHost(null, null, be));
        assertEquals(OreHostStone.BASALT, OreHostStone.stackHost("stone_basalt", legacyEntity, null));

        var tuff = OreHostFacts.hostProfile("tuff");
        assertNotNull(tuff);
        assertEquals("oreTuff", tuff.sourcePrefix());
        assertFalse(tuff.hasGangue());
        assertNotNull(SourceOilSandRules.hostProfile("tuff"));
        assertNull(OreHostFacts.hostProfile("bedrock"));
        assertNull(SourceOilSandRules.hostProfile("bedrock"));
    }
}
