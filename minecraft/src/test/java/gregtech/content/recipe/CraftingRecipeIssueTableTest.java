package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Static TSV structure and coverage checks for {@code crafting-issue-cases.tsv}. */
final class CraftingRecipeIssueTableTest {
    // Runtime rows only. Static source checks for the remaining fixed issues live in the core
    // crafting-issue-static-cases table; this table is the runtime authority for match/assemble.
    static final Set<String> RUNTIME_ISSUES =
            Set.of("2", "148", "151", "155", "157", "176", "209", "312", "326", "345", "346", "352", "398", "435");

    @Test
    void tableCoversEveryRuntimeIssue() {
        var rows = loadRows();
        var issues = new HashSet<String>();
        for (var row : rows) {
            issues.add(row.issue());
            assertFalse(row.issue().isEmpty(), "empty issue in " + row);
            assertEquals("R", row.level(), "bad level in " + row);
            assertFalse(row.recipe().isEmpty(), "empty recipe in " + row);
            assertTrue(row.resultCount() >= 0, "negative result count in " + row);
            assertTrue(
                    row.setup().equals("fill")
                            || row.setup().startsWith("fill@")
                            || row.setup().startsWith("one@")
                            || row.setup().startsWith("reject@"),
                    "unknown setup in " + row);
        }
        assertEquals(RUNTIME_ISSUES, issues, "issue coverage " + issues);
    }

    private static List<Row> loadRows() {
        var stream =
                CraftingRecipeIssueTableTest.class.getResourceAsStream("/gregtech/gametest/crafting-issue-cases.tsv");
        assertNotNull(stream, "missing GameTest case table");
        var rows = new ArrayList<Row>();
        try (var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isBlank() || line.startsWith("#")) continue;
                var columns = line.split("\t", -1);
                assertEquals(9, columns.length, "bad case row: " + line);
                rows.add(new Row(
                        columns[0],
                        columns[1],
                        columns[2],
                        value(columns[3]),
                        value(columns[4]),
                        value(columns[5]),
                        number(columns[6]),
                        value(columns[7]),
                        value(columns[8])));
            }
        } catch (IOException failure) {
            throw new IllegalStateException("cannot read GameTest case table", failure);
        }
        return List.copyOf(rows);
    }

    private static String value(String text) {
        return text == null || text.equals("-") ? "" : text;
    }

    private static int number(String text) {
        var parsed = value(text);
        return parsed.isEmpty() ? 0 : Integer.parseInt(parsed);
    }

    private record Row(
            String issue,
            String recipe,
            String level,
            String type,
            String pattern,
            String resultItem,
            int resultCount,
            String setup,
            String notes) {}
}
