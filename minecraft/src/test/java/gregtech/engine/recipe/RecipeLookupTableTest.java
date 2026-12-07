package gregtech.engine.recipe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Unit tests for {@link RecipeLookupTable} cursor merging and empty-table index lifecycle. */
class RecipeLookupTableTest {
    @Test
    void cursorMergesSortedBucketsInAscendingOrderWithoutDuplicates() {
        var cursor = new RecipeLookupTable.Cursor(new int[][] {{1, 3, 5}, {}, {0, 3, 4}, {1, 5, 8}});
        var merged = new ArrayList<Integer>();
        int index;
        while ((index = cursor.next()) >= 0) {
            merged.add(index);
        }
        assertEquals(List.of(0, 1, 3, 4, 5, 8), merged);
        assertEquals(-1, cursor.next());
    }

    @Test
    void cursorHandlesEmptyInputs() {
        var none = new RecipeLookupTable.Cursor(new int[0][]);
        assertEquals(-1, none.next());

        var emptyBuckets = new RecipeLookupTable.Cursor(new int[][] {{}, {}});
        assertEquals(-1, emptyBuckets.next());
    }

    @Test
    void emptyTableLifecycleTracksRevisionFlagsAndNullQueries() {
        var table = new RecipeLookupTable(new HashSet<>(), "gt.test.lookup.empty");
        long initialRevision = table.revision();

        assertTrue(table.hasLiveItemPredicates(), "unbuilt table reports conservative live-predicate flag");
        assertTrue(table.hasEmptyOutputRows(), "unbuilt table reports conservative empty-output flag");

        table.rebuildNow();
        assertFalse(table.hasLiveItemPredicates(), "built empty table has no live predicates");
        assertFalse(table.hasEmptyOutputRows(), "built empty table has no empty-output rows");
        assertTrue(table.revision() > initialRevision, "rebuildNow invalidates and advances revision");

        long afterRebuild = table.revision();
        table.invalidate();
        assertTrue(table.revision() > afterRebuild, "invalidate advances revision");
        assertTrue(table.hasLiveItemPredicates(), "invalidated table reverts to conservative live-predicate flag");
        assertTrue(table.hasEmptyOutputRows(), "invalidated table reverts to conservative empty-output flag");

        var itemCandidates = table.admissionCandidates(null);
        assertNotNull(itemCandidates);
        assertTrue(itemCandidates.isEmpty());

        var fluidCandidates = table.fluidInputCandidates(null);
        assertNotNull(fluidCandidates);
        assertTrue(fluidCandidates.isEmpty());
    }
}
