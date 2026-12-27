package gregtech.engine.fluid;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class FluidNetworkFlowTest {
    private static final int UP = 1, SOUTH = 3, EAST = 5;
    private static final int OPEN = 63;

    @Test
    void narrowestPipeLimitsTheWholeRouteAndResetClearsRequests() {
        var flow = line(4);
        for (int tick = 0; tick < 2; tick++) {
            flow.reset();
            flow.pipe(0, 100, 80, OPEN, false);
            flow.pipe(1, 7, 0, OPEN, false);
            flow.pipe(2, 50, 0, OPEN, false);
            flow.pipe(3, 90, 0, OPEN, false);
            if (tick == 0) {
                flow.request(port(3, UP), 40);
                assertDelivery(flow, port(3, UP), 7);
                assertDrawn(flow, 7, 0, 0, 0);
                assertUsed(flow, 7, 7, 7, 7);
            } else {
                flow.dispatch((target, offered) -> fail("No demand: leave fluid in its source pipe"));
                assertDrawn(flow, 0, 0, 0, 0);
                assertUsed(flow, 0, 0, 0, 0);
            }
        }
    }

    @Test
    void twoSourcesCanSupplyOneOutletWithoutExceedingTheSharedPipeBudget() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 20, 8, OPEN, false);
        flow.pipe(1, 12, 0, OPEN, false);
        flow.pipe(2, 20, 7, OPEN, false);
        flow.request(port(1, UP), 20);
        assertDelivery(flow, port(1, UP), 12);
        assertEquals(0, flow.drawn(1));
        assertEquals(12, flow.drawn(0) + flow.drawn(2));
        assertTrue(flow.drawn(0) <= 8 && flow.drawn(2) <= 7);
        assertUsed(flow, flow.drawn(0), 12, flow.drawn(2));
    }

    @Test
    void distributedSupplyIsGatheredIntoOneDeliveryWithCumulativePipeUsage() {
        int count = 4096;
        var flow = line(count);
        flow.reset();
        for (int i = 0; i < count; i++) flow.pipe(i, count, 1, OPEN, false);
        flow.request(port(count - 1, UP), count);
        int[] calls = {0};
        flow.dispatch((target, offered) -> {
            calls[0]++;
            assertEquals(port(count - 1, UP), target);
            assertEquals(count, offered);
            return offered;
        });
        assertEquals(1, calls[0]);
        for (int i = 0; i < count; i++) {
            assertEquals(1, flow.drawn(i));
            assertEquals(i + 1, flow.used(i));
        }
    }

    @Test
    void equivalentSourcesSplitOnlyTheActualDebitAtTheBottleneck() {
        var flow = line(3);
        for (int capacity : new int[] {10, 4}) {
            flow.reset();
            flow.pipe(0, 60, 60, OPEN, false);
            flow.pipe(1, 10, 0, OPEN, false);
            flow.pipe(2, 60, 60, OPEN, false);
            flow.request(port(1, UP), 60);
            long[] received = {0};
            flow.dispatch((target, offered) -> {
                assertEquals(port(1, UP), target);
                assertTrue(offered > 0 && offered <= 10);
                long accepted = Math.min(capacity - received[0], offered);
                received[0] += accepted;
                return accepted;
            });
            assertEquals(capacity, received[0]);
            assertDrawn(flow, capacity / 2, 0, capacity / 2);
            assertUsed(flow, capacity / 2, capacity, capacity / 2);
        }
    }

    @Test
    void serialOutletsGetEqualSharesRegardlessOfDistanceFromTheSource() {
        var flow = line(3);
        flow.reset();
        for (int i = 0; i < 3; i++) {
            flow.pipe(i, 600, i == 0 ? 600 : 0, OPEN, false);
            flow.request(port(i, UP), 1000);
        }
        long[] received = new long[3];
        flow.dispatch((target, offered) -> {
            assertEquals(UP, target % 6);
            received[target / 6] += offered;
            return offered;
        });
        assertArrayEquals(new long[] {200, 200, 200}, received);
        assertDrawn(flow, 600, 0, 0);
        assertUsed(flow, 600, 400, 200);
    }

    @Test
    void severalSourcesShareASingleTrunkBetweenNearAndFarOutlets() {
        var flow = line(6);
        long[] received = new long[2];
        for (int tick = 0; tick < 12; tick++) {
            flow.reset();
            for (int i = 0; i < 6; i++) flow.pipe(i, i == 3 ? 10 : 100, i < 3 ? 100 : 0, OPEN, false);
            flow.request(port(4, UP), 100);
            flow.request(port(5, UP), 100);
            flow.dispatch((target, offered) -> {
                received[target / 6 - 4] += offered;
                return offered;
            });
            assertEquals(10, flow.drawn(0) + flow.drawn(1) + flow.drawn(2));
            assertEquals(10, flow.used(3));
            assertEquals(5, flow.used(5));
        }
        assertArrayEquals(new long[] {60, 60}, received);
    }

    @Test
    void oneUnitPerTickRotatesOverAllConsumersNotJustAdjacentFaces() {
        var flow = line(6);
        long[] received = new long[6];
        for (int tick = 0; tick < 60; tick++) {
            flow.reset();
            for (int i = 0; i < 6; i++) {
                flow.pipe(i, 100, i == 0 ? 1 : 0, OPEN, false);
                flow.request(port(i, UP), 100);
            }
            flow.dispatch((target, offered) -> {
                received[target / 6] += offered;
                return offered;
            });
            assertEquals(1, flow.drawn(0));
        }
        assertArrayEquals(new long[] {10, 10, 10, 10, 10, 10}, received);
    }

    @Test
    void residualSupplyCannotReuseBandwidthSpentOnAnotherSource() {
        var flow = line(2);
        flow.reset();
        flow.pipe(0, 10, 10, OPEN, false);
        flow.pipe(1, 10, 4, OPEN, false);
        flow.request(port(0, UP), 10);
        flow.request(port(0, SOUTH), 10);
        long[] received = {0};
        flow.dispatch((target, offered) -> {
            long accepted = target == port(0, UP) ? 3 : offered;
            received[0] += accepted;
            return accepted;
        });
        assertEquals(10, received[0]);
        assertDrawn(flow, 6, 4);
        assertUsed(flow, 10, 4);
    }

    @Test
    void indivisibleDemandDoesNotCompeteForAnUnaffordableRemainder() {
        var flow = line(2);
        flow.reset();
        flow.pipe(0, 600, 1, OPEN, false);
        flow.pipe(1, 600, 0, OPEN, false);
        flow.request(port(1, UP), 20);
        flow.request(port(1, SOUTH), 334, 334);
        assertDelivery(flow, port(1, UP), 1);
        assertDrawn(flow, 1, 0);
    }

    @Test
    void indivisibleOutletsAlternateWhenTheBudgetOnlyCoversOneIncrement() {
        var flow = line(1);
        long[] totals = new long[6];
        for (int tick = 0; tick < 2; tick++) {
            flow.reset();
            flow.pipe(0, 600, 600, OPEN, false);
            flow.request(port(0, SOUTH), 334, 334);
            flow.request(port(0, EAST), 334, 334);
            flow.dispatch((target, offered) -> {
                assertTrue(target == port(0, SOUTH) || target == port(0, EAST));
                assertEquals(334, offered);
                totals[target] += offered;
                return offered;
            });
            assertDrawn(flow, 334);
            assertUsed(flow, 334);
        }
        assertEquals(334, totals[SOUTH]);
        assertEquals(334, totals[EAST]);
    }

    @Test
    void branchesShareTheSourceAndTakeTurnsReceivingTheOddUnit() {
        var flow = line(3);
        long[] totals = new long[3];
        for (int tick = 0; tick < 2; tick++) {
            flow.reset();
            flow.pipe(0, 20, 0, OPEN, false);
            flow.pipe(1, 5, 20, OPEN, false);
            flow.pipe(2, 20, 0, OPEN, false);
            flow.request(port(0, UP), 20);
            flow.request(port(2, UP), 20);
            long[] received = new long[3];
            flow.dispatch((target, offered) -> {
                assertTrue(target == port(0, UP) || target == port(2, UP));
                received[target / 6] += offered;
                totals[target / 6] += offered;
                return offered;
            });
            assertEquals(5, received[0] + received[2]);
            assertEquals(1, Math.abs(received[0] - received[2]));
            assertDrawn(flow, 0, 5, 0);
            assertUsed(flow, received[0], 5, received[2]);
        }
        assertArrayEquals(new long[] {5, 0, 5}, totals);
    }

    @Test
    void smallRequestsAreSatisfiedBeforeDividingALongBudgetAcrossTheOtherOpenPorts() {
        var flow = line(1);
        long available = 2L * Integer.MAX_VALUE - 1;
        flow.reset();
        flow.pipe(0, available, available, OPEN & ~(1 << SOUTH), false);
        flow.request(port(0, 0), 7);
        flow.request(port(0, UP), Integer.MAX_VALUE);
        flow.request(port(0, 2), Integer.MAX_VALUE);
        flow.request(port(0, SOUTH), 100);
        long[] received = new long[4];
        flow.dispatch((target, offered) -> {
            received[target] += offered;
            return offered;
        });
        long share = (available - 7) / 2;
        assertArrayEquals(new long[] {7, share, share, 0}, received);
        assertDrawn(flow, available);
        assertUsed(flow, available);
    }

    @Test
    void rejectedAndPartiallyAcceptedSharesCanBeUsedByAnotherOutlet() {
        var flow = line(2);
        flow.reset();
        flow.pipe(0, 30, 30, OPEN, false);
        flow.pipe(1, 30, 0, OPEN, false);
        long[] capacity = {0, 5, 30};
        long[] received = new long[3];
        for (int side = 0; side < 3; side++) flow.request(port(1, side), 30);
        flow.dispatch((target, offered) -> {
            int side = target - port(1, 0);
            long accepted = Math.min(offered, capacity[side] - received[side]);
            received[side] += accepted;
            return accepted;
        });
        assertArrayEquals(new long[] {0, 5, 25}, received);
        assertDrawn(flow, 30, 0);
        assertUsed(flow, 30, 30);
    }

    @Test
    void closedDirectionForcesDetourAroundTheLoopWithoutAllowingBackflow() {
        var flow = square();
        for (int source = 0; source < 2; source++) {
            flow.reset();
            flow.pipe(0, 20, source == 0 ? 10 : 0, OPEN & ~(1 << EAST), false);
            flow.pipe(1, 20, source == 1 ? 10 : 0, 1 << UP, false);
            flow.pipe(2, 20, 0, OPEN, false);
            flow.pipe(3, 20, 0, OPEN, false);
            flow.request(port(1 - source, UP), 8);
            if (source == 0) {
                assertDelivery(flow, port(1, UP), 8);
                assertDrawn(flow, 8, 0, 0, 0);
                assertUsed(flow, 8, 8, 8, 8);
            } else {
                flow.dispatch((target, offered) -> fail("The outlet has no open return route"));
                assertDrawn(flow, 0, 0, 0, 0);
                assertUsed(flow, 0, 0, 0, 0);
            }
        }
    }

    @Test
    void saturatedBranchDoesNotStrandAReachableOutletOnAParallelPath() {
        var flow = square();
        flow.reset();
        flow.pipe(0, 20, 20, OPEN, false);
        flow.pipe(1, 3, 0, OPEN, false);
        flow.pipe(2, 7, 0, OPEN, false);
        flow.pipe(3, 20, 0, OPEN, false);
        flow.request(port(3, UP), 12);
        assertDelivery(flow, port(3, UP), 10);
        assertDrawn(flow, 10, 0, 0, 0);
        assertUsed(flow, 10, 3, 7, 10);
    }

    @Test
    void incomingFluidStopsAtAHazardBeforeItCanLeaveAsLocalSupply() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 20, 12, OPEN, false);
        flow.pipe(1, 20, 0, OPEN, true);
        flow.pipe(2, 20, 0, OPEN, false);
        flow.request(port(2, UP), 20);
        assertDelivery(flow, ~1, 12);
        assertDrawn(flow, 12, 0, 0);
        assertUsed(flow, 12, 12, 0);

        flow.reset();
        flow.pipe(0, 20, 0, OPEN, false);
        flow.pipe(1, 20, 12, OPEN, true);
        flow.pipe(2, 20, 0, OPEN, false);
        flow.request(port(2, UP), 20);
        assertDelivery(flow, port(2, UP), 12);
        assertDrawn(flow, 0, 12, 0);
        assertUsed(flow, 0, 12, 12);
    }

    @Test
    void parallelHazardsDoNotBufferTheSameDownstreamDemandTwice() {
        var flow = square();
        flow.reset();
        flow.pipe(0, 20, 20, OPEN, false);
        flow.pipe(1, 20, 0, OPEN, true);
        flow.pipe(2, 20, 0, OPEN, true);
        flow.pipe(3, 20, 0, OPEN, false);
        flow.request(port(3, UP), 5);
        long[] stored = new long[4];
        flow.dispatch((target, offered) -> {
            assertTrue(target == ~1 || target == ~2);
            stored[~target] += offered;
            return offered;
        });
        assertEquals(5, stored[1] + stored[2]);
        assertDrawn(flow, 5, 0, 0, 0);
        assertUsed(flow, 5, stored[1], stored[2], 0);
    }

    @Test
    void longLineDoesNotRequireAStackFramePerPipe() {
        int count = 16_384;
        var flow = line(count);
        flow.reset();
        for (int i = 0; i < count; i++) flow.pipe(i, 10, i == 0 ? 7 : 0, OPEN, false);
        flow.request(port(count - 1, UP), 9);
        assertDelivery(flow, port(count - 1, UP), 7);
        for (int i = 0; i < count; i++) {
            assertEquals(i == 0 ? 7 : 0, flow.drawn(i));
            assertEquals(7, flow.used(i));
        }
    }

    private static void assertDelivery(FluidNetworkFlow flow, int target, long amount) {
        long[] total = {0};
        flow.dispatch((to, offered) -> {
            assertEquals(target, to);
            assertTrue(offered > 0);
            total[0] += offered;
            return offered;
        });
        assertEquals(amount, total[0]);
    }

    private static void assertDrawn(FluidNetworkFlow flow, long... expected) {
        for (int i = 0; i < expected.length; i++) assertEquals(expected[i], flow.drawn(i), "source " + i);
    }

    private static void assertUsed(FluidNetworkFlow flow, long... expected) {
        for (int i = 0; i < expected.length; i++) assertEquals(expected[i], flow.used(i), "pipe " + i);
    }

    private static FluidNetworkFlow line(int count) {
        int[] links = links(count);
        for (int i = 1; i < count; i++) link(links, i - 1, EAST, i);
        return new FluidNetworkFlow(links);
    }

    private static FluidNetworkFlow square() {
        int[] links = links(4);
        link(links, 0, EAST, 1);
        link(links, 0, SOUTH, 2);
        link(links, 2, EAST, 3);
        link(links, 1, SOUTH, 3);
        return new FluidNetworkFlow(links);
    }

    private static int[] links(int count) {
        int[] links = new int[6 * count];
        Arrays.fill(links, -1);
        return links;
    }

    private static int port(int node, int side) {
        return node * 6 + side;
    }

    private static void link(int[] links, int node, int side, int neighbor) {
        links[port(node, side)] = neighbor;
        links[port(neighbor, side ^ 1)] = node;
    }
}
