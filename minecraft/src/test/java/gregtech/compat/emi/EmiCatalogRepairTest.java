package gregtech.compat.emi;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.withSettings;

import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiStack;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;

/** Requires the optional EMI runtime (-PemiRuntime=true), not just its compile-only API. */
@EnabledIf("emiAvailable")
final class EmiCatalogRepairTest {
    static boolean emiAvailable() {
        return EmiCatalogRepairTest.class.getResource("/dev/emi/emi/api/stack/EmiStack.class") != null;
    }

    @BeforeAll
    static void bootstrap() {
        UnifiedCraftingEmiAdapterTest.initBootstrap();
    }

    @Test
    void wrapOwnedFluidsAppendsInO1AndPreservesNonOwnedFluids() {
        WithEmi.checkWrapOwnedFluids();
    }

    // JUnit verifies the outer class before evaluating @EnabledIf, even without EMI installed.
    private static final class WithEmi {
        private static Fluid syntheticFluid() {
            return mock(Fluid.class, withSettings().stubOnly());
        }

        private static final class RecordingEmiRegistry {
            final LinkedList<EmiStack> stacks;
            final List<Predicate<EmiStack>> invalidators = new ArrayList<>();
            int addCalls;
            int addAfterCalls;
            final EmiRegistry proxy;

            RecordingEmiRegistry(LinkedList<EmiStack> stacks) {
                this.stacks = stacks;
                this.proxy = (EmiRegistry) Proxy.newProxyInstance(
                        EmiRegistry.class.getClassLoader(),
                        new Class<?>[] {EmiRegistry.class},
                        (p, method, args) -> switch (method.getName()) {
                            case "addEmiStack" -> {
                                addCalls++;
                                stacks.add((EmiStack) args[0]);
                                yield null;
                            }
                            case "addEmiStackAfter" -> {
                                addAfterCalls++;
                                EmiStack toAdd = (EmiStack) args[0];
                                @SuppressWarnings("unchecked")
                                Predicate<EmiStack> pred = (Predicate<EmiStack>) args[1];
                                var it = stacks.listIterator();
                                while (it.hasNext()) {
                                    if (pred.test(it.next())) {
                                        it.add(toAdd);
                                        yield null;
                                    }
                                }
                                yield null;
                            }
                            case "removeEmiStacks" -> {
                                @SuppressWarnings("unchecked")
                                Predicate<EmiStack> pred = (Predicate<EmiStack>) args[0];
                                invalidators.add(pred);
                                yield null;
                            }
                            default -> throw new UnsupportedOperationException(method.getName());
                        });
            }

            void bake() {
                for (var pred : invalidators) {
                    stacks.removeIf(pred);
                }
            }
        }

        static void checkWrapOwnedFluids() {
            var gtA = syntheticFluid();
            var gtB = syntheticFluid();
            var gtHiddenFromSidebar = syntheticFluid();
            var thirdParty = syntheticFluid();

            var sidebar = new LinkedList<EmiStack>();
            sidebar.add(EmiStack.of(Items.STONE));
            sidebar.add(EmiStack.of(Fluids.WATER));
            sidebar.add(EmiStack.of(thirdParty));
            sidebar.add(EmiStack.of(gtA));
            sidebar.add(EmiStack.of(gtB));

            var reg = new RecordingEmiRegistry(sidebar);
            EmiCatalogRepair.wrapOwnedFluids(reg.proxy, List.of(gtA, gtB, gtA, Fluids.EMPTY, gtHiddenFromSidebar));
            reg.bake();

            assertEquals(3, reg.addCalls, "Each unique non-empty owned fluid is appended once");
            assertEquals(0, reg.addAfterCalls, "Fluid wrapping must not call O(N) addEmiStackAfter");

            var wrappedKeys = new HashSet<Object>();
            var plainFluidKeys = new HashSet<Object>();
            for (var stack : sidebar) {
                if (stack instanceof CreativeFluidEmiStack) {
                    assertTrue(wrappedKeys.add(stack.getKey()), "No duplicate CreativeFluidEmiStack");
                } else if (stack.getKey() instanceof Fluid f
                        && stack.getItemStack().isEmpty()) {
                    plainFluidKeys.add(f);
                }
            }
            assertEquals(Set.of(gtA, gtB, gtHiddenFromSidebar), wrappedKeys);
            assertEquals(Set.of(Fluids.WATER, thirdParty), plainFluidKeys);
            assertFalse(plainFluidKeys.contains(gtA));
            assertFalse(plainFluidKeys.contains(gtB));
        }
    }
}
