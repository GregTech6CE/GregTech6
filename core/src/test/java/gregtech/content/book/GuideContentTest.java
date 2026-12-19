package gregtech.content.book;

import static org.junit.jupiter.api.Assertions.*;

import gregtech.content.data.generated.GT6MultiblockIds;
import gregtech.content.machine.BasicMachineCatalog;
import gregtech.content.material.MaterialTestFixture;
import gregtech.content.multiblock.OriginalMultiblockPartData;
import gregtech.engine.machine.BasicMachineParameters;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

final class GuideContentTest {
    private static final String ZH_PREFIX = "_zh_cn/";
    private static final Pattern FENCE = Pattern.compile("(?s)```.*?```");
    private static final Pattern SCENE_TAG = Pattern.compile("<gt6ce:MultiblockScene\\b[^>]*\\bid=\"([^\"]+)\"");
    private static final Pattern ITEM_LABEL = Pattern.compile("<gt6ce:ItemLabel\\b[^>]*\\bid=\"([^\"]+)\"");
    private static final Pattern ITEM_LINK = Pattern.compile("<ItemLink\\b[^>]*\\bid=\"([^\"]+)\"");
    private static final Pattern MD_LINK = Pattern.compile("(?<!!)\\[[^\\]]*]\\(([^)\\s]+)(?:\\s+[^)]*)?\\)");

    private record Page(String title, String parent, List<String> itemIds, String body) {}

    @BeforeAll
    static void initMaterials() {
        MaterialTestFixture.ensureInitialized();
    }

    @Test
    void indexManualsAndLocaleMirrorsMatchContract() throws IOException {
        Path root = guideRoot();
        assertTrue(Files.isDirectory(root), "Missing guide root: " + root);
        assertFalse(Files.exists(root.resolve("_en_us")), "English pages belong at guide root, not _en_us/");

        Map<String, Page> rootPages = new LinkedHashMap<>();
        Map<String, Page> zhPages = new LinkedHashMap<>();
        loadPages(root, rootPages, zhPages);

        Page index = rootPages.get("index.md");
        assertNotNull(index, "Missing index.md");
        assertTrue(index.itemIds().contains("gt6ce:guide_book"), "index.md must index gt6ce:guide_book");

        List<GuideBookCatalog.ManualEntry> manuals = GuideBookCatalog.all();
        assertEquals(16, manuals.size());
        assertEquals(
                1,
                manuals.stream().filter(GuideBookCatalog.ManualEntry::dynamic).count());
        for (GuideBookCatalog.ManualEntry entry : manuals) {
            String path = entry.pagePath();
            assertTrue(rootPages.containsKey(path), "Missing manual page: " + path);
            if (entry.dynamic()) {
                assertTrue(zhPages.containsKey(path), "Missing _zh_cn/ mirror for dynamic manual: " + path);
            } else {
                assertFalse(zhPages.containsKey(path), "Static manual must not have a _zh_cn/ stub: " + path);
            }
        }
        assertBothContain(rootPages, zhPages, "manuals/alloys.md", "<gt6ce:AlloyList");
        assertFalse(rootPages.containsKey("manuals/elements.md"), "manuals/elements.md must not exist");
        assertFalse(zhPages.containsKey("manuals/elements.md"), "_zh_cn/manuals/elements.md must not exist");

        for (var entry : zhPages.entrySet()) {
            Page base = rootPages.get(entry.getKey());
            assertNotNull(base, "_zh_cn/ page has no matching root page: " + entry.getKey());
            assertEquals(
                    Set.copyOf(base.itemIds()),
                    Set.copyOf(entry.getValue().itemIds()),
                    "_zh_cn/ item_ids mismatch for " + entry.getKey());
        }
    }

    @Test
    void allControllersAreIndexedAndReferencesResolve() throws IOException {
        Map<String, Page> rootPages = new LinkedHashMap<>();
        Map<String, Page> zhPages = new LinkedHashMap<>();
        loadPages(guideRoot(), rootPages, zhPages);

        Set<String> controllers = expectedControllers();
        Set<String> indexed = new HashSet<>();
        for (var entry : rootPages.entrySet()) {
            for (String rawId : entry.getValue().itemIds()) {
                String id = normalizeId(rawId);
                assertTrue(indexed.add(id), "Duplicate item_ids entry " + id + " in " + entry.getKey());
            }
        }
        for (String controller : controllers) {
            assertTrue(indexed.contains("gt6ce:" + controller), "Unindexed multiblock controller: " + controller);
        }

        Set<String> validLabelIds = new HashSet<>(indexed);
        for (OriginalMultiblockPartData.Part part : OriginalMultiblockPartData.ALL) {
            validLabelIds.add("gt6ce:" + part.path());
        }

        checkReferences(rootPages, rootPages, controllers, indexed, validLabelIds, "");
        checkReferences(zhPages, rootPages, controllers, indexed, validLabelIds, ZH_PREFIX);
    }

    private static void checkReferences(
            Map<String, Page> pages,
            Map<String, Page> rootPages,
            Set<String> controllers,
            Set<String> indexed,
            Set<String> validLabelIds,
            String labelPrefix) {
        for (var entry : pages.entrySet()) {
            String logicalPath = entry.getKey();
            String label = labelPrefix + logicalPath;
            Page page = entry.getValue();

            Set<String> seen = new HashSet<>();
            seen.add(logicalPath);
            String parent = page.parent();
            while (parent != null && !parent.isEmpty()) {
                String resolvedParent = parent.startsWith("gt6ce:") ? parent.substring("gt6ce:".length()) : parent;
                assertTrue(
                        rootPages.containsKey(resolvedParent), "Broken navigation.parent in " + label + ": " + parent);
                assertTrue(seen.add(resolvedParent), "Cyclic navigation.parent involving " + label);
                parent = rootPages.get(resolvedParent).parent();
            }

            String stripped = FENCE.matcher(page.body()).replaceAll("");
            assertFalse(stripped.contains("<gt6ce:ElementList"), "Removed ElementList tag found in " + label);
            assertFalse(stripped.contains("<ItemLabel"), "Missing gt6ce: prefix on ItemLabel in " + label);
            Matcher scenes = SCENE_TAG.matcher(stripped);
            while (scenes.find()) {
                String id = normalizeId(scenes.group(1));
                assertTrue(
                        id.startsWith("gt6ce:") && controllers.contains(id.substring("gt6ce:".length())),
                        "Unknown MultiblockScene id in " + label + ": " + scenes.group(1));
            }
            Matcher itemLabels = ITEM_LABEL.matcher(stripped);
            while (itemLabels.find()) {
                String id = normalizeId(itemLabels.group(1));
                assertTrue(validLabelIds.contains(id), "Unknown ItemLabel id in " + label + ": " + itemLabels.group(1));
            }
            Matcher itemLinks = ITEM_LINK.matcher(stripped);
            while (itemLinks.find()) {
                String id = normalizeId(itemLinks.group(1));
                if (id.startsWith("gt6ce:")) {
                    assertTrue(indexed.contains(id), "ItemLink targets unindexed item in " + label + ": " + id);
                }
            }
            Matcher links = MD_LINK.matcher(stripped);
            while (links.find()) {
                String href = links.group(1);
                if (href.startsWith("http://") || href.startsWith("https://") || href.startsWith("mailto:")) continue;
                int hash = href.indexOf('#');
                String target = hash < 0 ? href : href.substring(0, hash);
                if (target.isEmpty()) continue;
                int slash = logicalPath.lastIndexOf('/');
                String dir = slash < 0 ? "" : logicalPath.substring(0, slash);
                String resolved = target.startsWith("/")
                        ? target.substring(1)
                        : Path.of(dir).resolve(target).normalize().toString().replace('\\', '/');
                assertTrue(rootPages.containsKey(resolved), "Broken link in " + label + ": " + href);
            }
        }
    }

    private static Set<String> expectedControllers() {
        Map<String, String> largeByMachine = new HashMap<>();
        for (BasicMachineParameters spec : BasicMachineCatalog.specifications()) {
            if (spec.machineName().startsWith("large")) {
                assertNull(
                        largeByMachine.put(spec.machineName(), spec.id()),
                        "Duplicate large machine spec: " + spec.machineName());
            }
        }
        Set<String> ids = new HashSet<>();
        for (GT6MultiblockIds.Row row : GT6MultiblockIds.ROWS) {
            if (row.kind() == GT6MultiblockIds.Kind.CONTROLLER) {
                ids.add(largeByMachine.getOrDefault(row.portId(), row.portId()));
            }
        }
        ids.add("logistics_core");
        assertEquals(73, ids.size());
        return ids;
    }

    private static void loadPages(Path root, Map<String, Page> rootPages, Map<String, Page> zhPages)
            throws IOException {
        try (Stream<Path> walk = Files.walk(root)) {
            List<Path> files = walk.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".md"))
                    .sorted()
                    .toList();
            for (Path file : files) {
                String rel = root.relativize(file).toString().replace('\\', '/');
                Page page = parsePage(rel, Files.readString(file));
                if (rel.startsWith(ZH_PREFIX)) {
                    zhPages.put(rel.substring(ZH_PREFIX.length()), page);
                } else {
                    rootPages.put(rel, page);
                }
            }
        }
    }

    private static Page parsePage(String label, String raw) {
        String text = raw.replace("\r\n", "\n");
        assertTrue(text.startsWith("---\n"), "Missing frontmatter start in " + label);
        int end = text.indexOf("\n---\n", 4);
        assertTrue(end >= 0, "Missing frontmatter end in " + label);
        String header = text.substring(4, end);
        String body = text.substring(end + 5);

        String title = null;
        String parent = null;
        List<String> itemIds = new ArrayList<>();
        String section = "";
        for (String line : header.split("\n")) {
            if (line.isBlank()) continue;
            if (!Character.isWhitespace(line.charAt(0))) {
                int colon = line.indexOf(':');
                section = colon < 0 ? "" : line.substring(0, colon).trim();
                continue;
            }
            String trimmed = line.trim();
            if (section.equals("navigation")) {
                if (trimmed.startsWith("title:")) {
                    title = unquote(trimmed.substring("title:".length()));
                } else if (trimmed.startsWith("parent:")) {
                    parent = unquote(trimmed.substring("parent:".length()));
                }
            } else if (section.equals("item_ids") && trimmed.startsWith("- ")) {
                itemIds.add(unquote(trimmed.substring(2)));
            }
        }
        assertTrue(title != null && !title.isBlank(), "Missing navigation.title in " + label);
        return new Page(title, parent, List.copyOf(itemIds), body);
    }

    private static void assertBothContain(
            Map<String, Page> rootPages, Map<String, Page> zhPages, String path, String token) {
        assertTrue(rootPages.get(path).body().contains(token), path + " missing " + token);
        assertTrue(zhPages.get(path).body().contains(token), ZH_PREFIX + path + " missing " + token);
    }

    private static String unquote(String raw) {
        String value = raw.trim();
        if (value.length() >= 2
                && ((value.startsWith("\"") && value.endsWith("\""))
                        || (value.startsWith("'") && value.endsWith("'")))) {
            return value.substring(1, value.length() - 1).replace("\\\"", "\"");
        }
        return value;
    }

    private static String normalizeId(String id) {
        return id.contains(":") ? id : "gt6ce:" + id;
    }

    private static Path guideRoot() {
        return Path.of(System.getProperty("gt6ce.coreAssets", "src/main/resources/assets/gt6ce"))
                .resolve("guides/gt6ce/guide");
    }
}
