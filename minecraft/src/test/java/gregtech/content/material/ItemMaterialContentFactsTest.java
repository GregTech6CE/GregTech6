package gregtech.content.material;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class ItemMaterialContentFactsTest {
    @Test
    void legacyOreBlockEntityTagAllowsOnlyHostStoneBookkeeping() {
        var stoneOnly = new CompoundTag();
        stoneOnly.putString("stone", "stone_basalt");
        assertTrue(ItemMaterialContentFacts.isLegacyOreHostTag(stoneOnly));

        var withOreId = new CompoundTag();
        withOreId.putString("id", "gt6ce:ore");
        withOreId.putString("stone", "deepslate");
        assertTrue(ItemMaterialContentFacts.isLegacyOreHostTag(withOreId));

        var wrongId = new CompoundTag();
        wrongId.putString("id", "gt6ce:chest");
        wrongId.putString("stone", "stone_basalt");
        assertFalse(ItemMaterialContentFacts.isLegacyOreHostTag(wrongId));

        var extraPayload = new CompoundTag();
        extraPayload.putString("stone", "stone_basalt");
        extraPayload.putInt("Extra", 1);
        assertFalse(ItemMaterialContentFacts.isLegacyOreHostTag(extraPayload));
    }
}
