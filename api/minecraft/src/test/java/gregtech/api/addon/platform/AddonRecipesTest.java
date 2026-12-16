package gregtech.api.addon.platform;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AddonRecipesTest {
    @Test
    void inputChoicesKeepAnOrderedSnapshot() {
        var values = new LinkedHashSet<>(List.of("birch", "acacia", "oak"));
        var choices = new AddonRecipes.InputChoices<>(values, Set.of());
        values.clear();

        assertEquals(List.of("birch", "acacia", "oak"), List.copyOf(choices.values()));
        assertThrows(UnsupportedOperationException.class, () -> choices.values().clear());
    }

    @Test
    void inputChoicesRejectNullMembersAtAnySize() {
        var values = new LinkedHashSet<String>();
        values.add(null);
        assertThrows(NullPointerException.class, () -> new AddonRecipes.InputChoices<>(values, Set.of()));
        values.add("oak");
        assertThrows(NullPointerException.class, () -> new AddonRecipes.InputChoices<>(values, Set.of()));
        assertThrows(NullPointerException.class,
                () -> new AddonRecipes.InputChoices<>(Set.of("oak"), Collections.singleton(null)));
    }
}
