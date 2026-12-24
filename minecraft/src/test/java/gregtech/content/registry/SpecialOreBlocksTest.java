package gregtech.content.registry;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** Bootstrap-safe unit tests for {@link SpecialOreBlocks} provider binding. */
final class SpecialOreBlocksTest {
    @AfterEach
    void resetProvider() {
        SpecialOreBlocks.bind(List::of);
    }

    @Test
    void defaultProviderIsEmpty() {
        assertEquals(List.of(), SpecialOreBlocks.all());
        assertFalse(SpecialOreBlocks.contains(null));
    }

    @Test
    void bindRejectsNullAndPreservesPreviousProvider() {
        RegisteredBlock<Block> entry =
                new RegisteredBlock<>(ResourceLocation.fromNamespaceAndPath("gt6ce", "ore_sample"), () -> null);
        SpecialOreBlocks.bind(() -> List.of(entry));

        assertThrows(NullPointerException.class, () -> SpecialOreBlocks.bind(null));
        assertEquals(List.of(entry), SpecialOreBlocks.all());
    }

    @Test
    void bindDelegatesLazilyAndSupportsRebinding() {
        List<RegisteredBlock<Block>> backing = new ArrayList<>();
        SpecialOreBlocks.bind(() -> List.copyOf(backing));
        assertEquals(List.of(), SpecialOreBlocks.all());

        RegisteredBlock<Block> firstEntry =
                new RegisteredBlock<>(ResourceLocation.fromNamespaceAndPath("gt6ce", "crystal_ore_red"), () -> null);
        RegisteredBlock<Block> secondEntry =
                new RegisteredBlock<>(ResourceLocation.fromNamespaceAndPath("gt6ce", "crystal_ore_blue"), () -> null);

        backing.add(firstEntry);
        assertEquals(List.of(firstEntry), SpecialOreBlocks.all());

        backing.add(secondEntry);
        assertEquals(List.of(firstEntry, secondEntry), SpecialOreBlocks.all());

        SpecialOreBlocks.bind(() -> List.of(secondEntry));
        assertEquals(List.of(secondEntry), SpecialOreBlocks.all());
    }
}
