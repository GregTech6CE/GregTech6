package gregtech.bridge.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LoaderHooksDataScanTest {
    @Test
    void listModDataResourcesIsSafeWithoutModList() {
        assertTrue(LoaderHooks.listModDataResources(List.of("gt6ce"), "loot_tables/blocks", ".json")
                .isEmpty());
        assertTrue(LoaderHooks.listModDataResources(null, null, null).isEmpty());
    }

    @Test
    void splitPathSegmentsNormalizesSlashes() {
        assertArrayEquals(new String[] {"loot_tables", "blocks"}, LoaderHooks.splitPathSegments("loot_tables/blocks"));
        assertArrayEquals(new String[] {"loot_table", "blocks"}, LoaderHooks.splitPathSegments("/loot_table//blocks/"));
        assertArrayEquals(new String[0], LoaderHooks.splitPathSegments("///"));
    }

    @Test
    void collectRelativeDataResourcesScansNestedJsonAndSkipsInvalidNames(@TempDir Path tempDir) throws IOException {
        Files.writeString(tempDir.resolve("loot_crate.json"), "{}");
        Path nested = tempDir.resolve("machine/storage");
        Files.createDirectories(nested);
        Files.writeString(nested.resolve("drum_steel.json"), "{}");
        Files.writeString(tempDir.resolve("notes.txt"), "ignored");
        Files.writeString(tempDir.resolve("Invalid Upper.json"), "{}");

        var found = new HashSet<ResourceLocation>();
        LoaderHooks.collectRelativeDataResources(tempDir, "gt6ce", "loot_tables/blocks/", ".json", found);

        assertEquals(
                Set.of(
                        Mc.id("gt6ce", "loot_tables/blocks/loot_crate.json"),
                        Mc.id("gt6ce", "loot_tables/blocks/machine/storage/drum_steel.json")),
                found);
    }

    @Test
    void collectRelativeDataResourcesIgnoresMissingAndNonDirectoryRoots(@TempDir Path tempDir) throws IOException {
        var found = new HashSet<ResourceLocation>();
        Path missing = tempDir.resolve("does_not_exist");
        Path regularFile = tempDir.resolve("plain.json");
        Files.writeString(regularFile, "{}");

        LoaderHooks.collectRelativeDataResources(null, "gt6ce", "loot_tables/blocks/", ".json", found);
        LoaderHooks.collectRelativeDataResources(missing, "gt6ce", "loot_tables/blocks/", ".json", found);
        LoaderHooks.collectRelativeDataResources(regularFile, "gt6ce", "loot_tables/blocks/", ".json", found);

        assertTrue(found.isEmpty());
    }
}
