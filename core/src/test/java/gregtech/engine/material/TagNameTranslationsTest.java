package gregtech.engine.material;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TagNameTranslationsTest {
    @Test
    void composesFormsAndCanonicalAliasesInBothTagDialects() {
        var names = new TagNameTranslations(Map.of(
                "material.gt6ce.iron", "铁",
                "material.gt6ce.aluminium", "铝",
                "item.gt6ce.dust", "%s粉",
                "item.gt6ce.gear_gt_small", "小型%s齿轮",
                "block.gt6ce.block_solid", "铸造%s块",
                "block.gt6ce.block_raw", "%s粗矿块",
                "gt6ce.tag.form.storage_blocks", "%s储存块",
                "gt6ce.tag.part.storage_blocks", "储存块"));
        assertEquals("铁粉", names.resolve("tag.item.gt6ce.dust.iron"));
        assertEquals("铝粉", names.resolve("tag.item.forge.dusts.aluminum"));
        assertEquals("铝粉", names.resolve("tag.item.c.dusts.aluminum"));
        assertEquals("小型齿轮", names.resolve("tag.c.small_gears"));
        assertEquals("小型铝齿轮", names.resolve("tag.item.forge.small_gears.aluminum"));
        assertEquals("储存块", names.resolve("tag.c.storage_blocks"));
        assertEquals("铁粗矿块", names.resolve("tag.c.storage_blocks.raw_iron"));
        assertEquals("铁储存块", names.resolve("tag.item.c.storage_blocks.iron"));
        assertEquals("铁储存块", names.resolve("tag.block.forge.storage_blocks.iron"));
        assertEquals("铝储存块", names.resolve("tag.c.storage_blocks.aluminum"));
        assertNull(names.resolve("tag.c.storage_blocks.unknown"));
        assertEquals("铸造铁块", names.resolve("tag.item.gt6ce.block_solid.iron"));
    }

    @Test
    void honorsExactNamesAndDoesNotHideUnknownTags() {
        var names = new TagNameTranslations(Map.of(
                "tag.gt6ce.dust.iron", "Pack override",
                "material.gt6ce.iron", "Iron",
                "item.gt6ce.dust", "%s Dust"));
        assertEquals("Pack override", names.resolve("tag.item.gt6ce.dust.iron"));
        assertNull(names.resolve("tag.item.othermod.dust.iron"));
        assertNull(names.resolve("tag.item.gt6ce.unknown.iron"));
        assertNull(names.resolve("item.gt6ce.dust"));
    }

    @Test
    void languageReloadDoesNotRetainOldNames() {
        var english = new TagNameTranslations(Map.of("gt6ce.tag.part.distilled_water", "Distilled Water"));
        var chinese = new TagNameTranslations(Map.of("gt6ce.tag.part.distilled_water", "蒸馏水"));
        assertEquals("Distilled Water", english.resolve("tag.fluid.gt6ce.distilled_water"));
        assertEquals("蒸馏水", chinese.resolve("tag.fluid.gt6ce.distilled_water"));
    }

    @Test
    void skipsSlotQualifiedMaterialsFromBaseIndexAndAppliesMatchingSlots() {
        var names = new TagNameTranslations(Map.ofEntries(
                Map.entry("material.gt6ce.talc", "Talc"),
                Map.entry("material.gt6ce.talc.ore", "Soapstone"),
                Map.entry("material.gt6ce.talc.rock", "Soapstone"),
                Map.entry("material.gt6ce.wheat", "Wheat"),
                Map.entry("material.gt6ce.wheat.dust", "Flour"),
                Map.entry("material.gt6ce.pyrite", "Pyrite"),
                Map.entry("material.gt6ce.pyrite.ore", "Gold"),
                Map.entry("material.gt6ce.onlyslot.ore", "FakeOre"),
                Map.entry("block.gt6ce.ore", "%s Ore"),
                Map.entry("block.gt6ce.ore.native", "Native %s Ore"),
                Map.entry("block.gt6ce.block_raw", "Block of %s Ore"),
                Map.entry("item.gt6ce.crushed", "Crushed %s Ore"),
                Map.entry("item.gt6ce.dust", "%s Dust"),
                Map.entry("item.gt6ce.dust.wood", "%s Pulp"),
                Map.entry("item.gt6ce.ingot", "%s Ingot"),
                Map.entry("item.gt6ce.rock_gt", "%s bearing Rock")));

        assertEquals("Soapstone Ore", names.resolve("tag.item.c.ores.talc"));
        assertEquals("Block of Soapstone Ore", names.resolve("tag.c.storage_blocks.raw_talc"));
        assertEquals("Crushed Soapstone Ore", names.resolve("tag.item.gt6ce.crushed.talc"));
        assertEquals("Soapstone bearing Rock", names.resolve("tag.item.gt6ce.rock_gt.talc"));
        assertEquals("Talc Ingot", names.resolve("tag.item.c.ingots.talc"));
        assertEquals("Flour Dust", names.resolve("tag.item.c.dusts.wheat"));
        assertEquals("Gold Ore", names.resolve("tag.item.c.ores.pyrite"));
        assertEquals("Crushed Pyrite Ore", names.resolve("tag.item.gt6ce.crushed.pyrite"));
        // Slot keys and domain keys must not pollute base material or form indices.
        assertEquals("FakeOre Ore", names.resolve("tag.item.c.ores.onlyslot"));
        assertNull(names.resolve("tag.item.c.ingots.onlyslot"));
        assertNull(names.resolve("tag.item.gt6ce.dust.wood"));
    }
}
