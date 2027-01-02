package gregtech.api.mod;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;

@Isolated
class ModDataTest {
    @BeforeAll
    static void bindModPresence() {
        try {
            ModData.bindPresence(id -> true);
        } catch (IllegalStateException alreadyBound) {
            // Another test in this JVM already bound it.
        }
    }

    @Test
    void caseInsensitiveRegistrationIsLocaleIndependentAndRejectsDuplicates() {
        Locale previous = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            ModData mod = new ModData("IronMod", "Iron Mod");
            assertSame(mod, ModData.MODS.get("ironmod"));
            assertSame(mod, ModData.MODS.get("IronMod"));
            assertEquals(1L, ModData.MODS.values().stream().filter(value -> value == mod).count());
            assertEquals(ModData.MODS.size(), ModData.MODS.values().stream().distinct().count());

            IllegalArgumentException duplicate = assertThrows(
                    IllegalArgumentException.class, () -> new ModData("ironmod", "Iron Mod Duplicate"));
            assertTrue(duplicate.getMessage().contains("already registered"));

            assertSame(mod, ModData.of("ironmod", "Ignored Name"));
            assertSame(mod, ModData.of("IronMod", "Ignored Name"));
        } finally {
            Locale.setDefault(previous);
        }
    }

    @Test
    void ofCreatesOneEntryPreservingFirstNameAndBlocksLaterDeclaration() {
        ModData referenced = ModData.of("ReferencedMod", "Referenced Mod");
        assertSame(referenced, ModData.of("referencedmod", "Other Name"));
        assertEquals("Referenced Mod", referenced.name);

        IllegalArgumentException duplicate = assertThrows(
                IllegalArgumentException.class, () -> new ModData("referencedmod", "Referenced Mod Duplicate"));
        assertTrue(duplicate.getMessage().contains("already registered"));
    }

    @Test
    void concurrentOfAndConstructionRemainConsistent() throws InterruptedException {
        int threadCount = 4;
        ModData[] shared = new ModData[threadCount];
        CountDownLatch start = new CountDownLatch(1);
        Thread[] ofWorkers = new Thread[threadCount];
        for (int t = 0; t < threadCount; t++) {
            int slot = t;
            ofWorkers[t] = new Thread(() -> {
                try {
                    start.await();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                }
                shared[slot] = ModData.of("SharedMod", "Shared Mod");
            });
        }
        for (Thread worker : ofWorkers) worker.start();
        start.countDown();
        for (Thread worker : ofWorkers) worker.join();
        assertNotNull(shared[0]);
        for (ModData value : shared) {
            assertSame(shared[0], value);
        }

        int before = ModData.MODS.size();
        int perThread = 250;
        Thread[] workers = new Thread[threadCount];
        for (int t = 0; t < threadCount; t++) {
            int base = t * perThread;
            workers[t] = new Thread(() -> {
                for (int i = 0; i < perThread; i++) {
                    new ModData("concurrent_mod_" + (base + i), "Mod " + (base + i));
                }
            });
        }
        for (Thread worker : workers) worker.start();
        for (Thread worker : workers) worker.join();
        assertEquals(before + threadCount * perThread, ModData.MODS.size());
    }

    @Test
    void registryIsReadOnlyAndRebindingPresenceNamesTheFirstBinder() {
        assertThrows(UnsupportedOperationException.class, () -> ModData.MODS.clear());

        IllegalStateException error =
                assertThrows(IllegalStateException.class, () -> ModData.bindPresence(id -> true));
        assertTrue(error.getMessage().contains("already bound"));
        assertTrue(error.getMessage().contains("first bound by"));
        assertNotNull(error.getCause());
    }
}
