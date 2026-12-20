package gregtech.content.transport;

import static org.junit.jupiter.api.Assertions.assertEquals;

import gregtech.engine.machine.ItemPipeSpec.ItemPipeSize;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;

class ItemPipeCatalogTest {
    @Test
    @ResourceLock(Resources.LOCALE)
    void registrationPathsAndOrderAreIndependentOfTheDefaultLocale() {
        var expected = List.of(
                "item_pipe_medium_brass",
                "item_pipe_large_brass",
                "item_pipe_huge_brass",
                "item_pipe_restrictive_medium_brass",
                "item_pipe_restrictive_large_brass",
                "item_pipe_restrictive_huge_brass");
        var previous = Locale.getDefault();
        try {
            for (var locale : List.of(Locale.US, Locale.forLanguageTag("tr-TR"))) {
                Locale.setDefault(locale);
                assertEquals(
                        expected,
                        Arrays.stream(ItemPipeSize.values())
                                .map(size -> size.id("brass"))
                                .toList());
            }
        } finally {
            Locale.setDefault(previous);
        }
    }
}
