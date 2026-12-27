package gregtech.content.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import gregtech.content.data.MaterialPrefix;
import gregtech.engine.tool.GTToolType;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Unit tests for value-based equality of {@link GTToolRecipes.Pattern}. */
class GTToolPatternValueEqualityTest {
    @Test
    void distinctEqualRowsArraysCompareEqualAndMatchListIndexOf() {
        String[] originalRows = {"PII", "f h"};
        String[] copiedRows = originalRows.clone();
        assertNotSame(originalRows, copiedRows);

        var forms = Map.of('P', MaterialPrefix.plate, 'I', MaterialPrefix.ingot);
        var tools = Map.of('f', GTToolType.FILE, 'h', GTToolType.HARD_HAMMER);
        var other = new GTToolRecipes.Pattern(
                new String[] {"CGG", "f  "},
                Map.of('C', MaterialPrefix.gemChipped, 'G', MaterialPrefix.gem),
                Map.of('f', GTToolType.FILE),
                true,
                true);
        var original = new GTToolRecipes.Pattern(originalRows, forms, tools, true, true);
        var copied = new GTToolRecipes.Pattern(copiedRows, Map.copyOf(forms), Map.copyOf(tools), true, true);

        assertEquals(original, copied);
        assertEquals(copied, original);
        assertEquals(original.hashCode(), copied.hashCode());
        assertEquals(1, List.of(other, original).indexOf(copied));
    }

    @Test
    void differingRowsOrFieldsAreNotEqual() {
        var forms = Map.of('P', MaterialPrefix.plate, 'I', MaterialPrefix.ingot);
        var tools = Map.of('f', GTToolType.FILE, 'h', GTToolType.HARD_HAMMER);
        var base = new GTToolRecipes.Pattern(new String[] {"PII", "f h"}, forms, tools, true, true);
        var differentRows = new GTToolRecipes.Pattern(new String[] {"PPI", "f h"}, forms, tools, true, true);
        var differentMirror = new GTToolRecipes.Pattern(new String[] {"PII", "f h"}, forms, tools, false, true);
        var differentGate = new GTToolRecipes.Pattern(
                new String[] {"PII", "f h"},
                forms,
                tools,
                true,
                true,
                new GTToolRecipes.Gate(Map.of(), "Steel", null, false, false));

        assertNotEquals(base, differentRows);
        assertNotEquals(base, differentMirror);
        assertNotEquals(base, differentGate);
        assertEquals(-1, List.of(base).indexOf(differentRows));
    }
}
