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
            flow.pipe(0, 100, 80, OPEN);
            flow.pipe(1, 7, 0, OPEN);
            flow.pipe(2, 50, 0, OPEN);
            flow.pipe(3, 90, 0, OPEN);
            if (tick == 0) {
                flow.request(port(3, UP), 40);
                assertDelivery(flow, port(3, UP), 7);
                assertDrawn(flow, 7, 0, 0, 0);
                assertUsed(flow, 7, 7, 7, 7);
            } else {
                flow.dispatch((sender, target, offered, path, length) -> fail("No demand: leave fluid at its source"));
                assertDrawn(flow, 0, 0, 0, 0);
                assertUsed(flow, 0, 0, 0, 0);
            }
        }
    }

    @Test
    void repeatedPlanStillChecksReceiptsAndReplansOnlyUnspentSupply() {
        var flow = line(3);
        for (int tick = 0; tick < 4; tick++) {
            flow.reset();
            flow.pipe(0, 100, 100, OPEN);
            flow.pipe(1, 100, 0, OPEN);
            flow.pipe(2, 100, 0, OPEN);
            flow.request(port(1, UP), 100);
            flow.request(port(2, UP), 100);
            boolean partial = tick == 2;
            long[] received = new long[3];
            flow.dispatch((sender, target, offered, path, length) -> {
                int end = target / 6;
                long paid = partial && end == 1 ? 7 : offered;
                received[end] += paid;
                return paid;
            });
            assertArrayEquals(partial ? new long[] {0, 7, 93} : new long[] {0, 50, 50}, received);
            assertDrawn(flow, 100, 0, 0);
            assertUsed(flow, 100, 100, received[2]);
        }
    }

    @Test
    void replayAfterRegroupingStillExpandsEveryPipeAndReplansAShortReceipt() {
        var flow = line(8);
        for (int turn = 0; turn < 3; turn++) {
            flow.reset(turn);
            int source = turn == 1 ? 5 : 0;
            for (int i = 0; i < 8; i++) flow.pipe(i, 100, i == source ? 100 : 0, OPEN);
            if (turn == 1) {
                flow.request(port(0, UP), 100);
                assertDelivery(flow, port(0, UP), 100);
                continue;
            }
            flow.request(port(3, UP), 100);
            flow.request(port(7, UP), 100);
            boolean shortPay = turn == 2;
            long[] receipts = new long[8];
            flow.dispatch((from, port, offered, path, length) -> {
                int to = port / 6;
                assertEquals(0, from);
                assertEquals(to + 1, length);
                for (int i = 0; i < length; i++) assertEquals(i, path[i]);
                long paid = shortPay && to == 3 ? 9 : offered;
                receipts[to] += paid;
                return paid;
            });
            assertEquals(shortPay ? 9 : 50, receipts[3]);
            assertEquals(shortPay ? 91 : 50, receipts[7]);
            assertUsed(flow, 100, 100, 100, 100, receipts[7], receipts[7], receipts[7], receipts[7]);
        }
    }

    @Test
    void interleavedChannelsRespectCurrentBlockagesAndLossAcrossLongChains() {
        var flow = line(68);
        int[] blocked = {1, 65, -1, 1, 65, -1};
        for (int turn = 0; turn < blocked.length; turn++) {
            flow.reset(turn);
            int leak = turn < 3 ? 0 : 8;
            for (int node = 0; node < 68; node++) {
                if (node == blocked[turn]) flow.pipe(node, 0, 0, 0);
                else flow.pipe(node, 200, node == 0 || node == 33 ? 100 : 0, OPEN, node == 66 ? leak : 0);
            }
            flow.request(port(67, UP), 200);
            long gross = blocked[turn] == 65 ? 0 : blocked[turn] == 1 ? 100 : 200;
            assertDelivery(flow, port(67, UP), gross);
            assertEquals(gross, flow.used(66));
            assertEquals(Math.max(0, gross - leak), flow.used(67));
            assertEquals(gross == 200 ? 100 : 0, flow.drawn(0));
        }
    }

    @Test
    void repeatedFlowsPreserveLongArcAmountsAndAllBitsOfCapacity() {
        var flow = line(3);
        long large = (1L << 32) + 17;
        for (long rate : new long[] {large, 17, large, 17}) {
            flow.reset();
            flow.pipe(0, large, large, OPEN);
            flow.pipe(1, rate, 0, OPEN);
            flow.pipe(2, large, 0, OPEN);
            for (int side : new int[] {UP, SOUTH, EAST}) flow.request(port(2, side), Integer.MAX_VALUE);
            flow.dispatch((source, target, offered, path, length) -> offered);
            assertDrawn(flow, rate, 0, 0);
            assertUsed(flow, rate, rate, rate);
        }
    }

    @Test
    void aChangeToOneConstraintInvalidatesThePreviousPlan() {
        var flow = line(3);
        int[] expected = {80, 80, 60, 20, 60, 0, 60, 30, 30};
        for (int tick = 0; tick < expected.length; tick++) {
            flow.reset();
            flow.pipe(0, 100, tick < 2 ? 80 : 60, OPEN);
            flow.pipe(1, tick == 3 ? 20 : 100, 0, tick == 5 ? OPEN & ~(1 << EAST) : OPEN);
            flow.pipe(2, 100, 0, OPEN);
            int outlet = port(2, tick == 8 ? SOUTH : UP);
            flow.request(outlet, tick < 7 ? 100 : 30);
            assertDelivery(flow, outlet, expected[tick]);
            assertUsed(flow, expected[tick], expected[tick], expected[tick]);
        }
    }

    @Test
    void changingStockAndPermissionsSplitTheSameChainWithoutChangingItsLinks() {
        var flow = line(8);
        for (int tick = 0; tick < 4; tick++) {
            flow.reset();
            for (int i = 0; i < 8; i++) {
                int mask = tick == 1 && i == 4 ? OPEN & ~(1 << EAST) : OPEN;
                int stock = i == 0 ? 600 : tick == 1 && i == 5 ? 60 : 0;
                flow.pipe(i, i == 3 ? 100 : 600, stock, mask);
            }
            if (tick == 2) flow.request(port(2, UP), 200);
            flow.request(port(7, UP), 600);
            var received = receiveUp(flow, 8);
            assertEquals(tick == 1 ? 60 : 100, received[7]);
            assertEquals(tick == 2 ? 200 : 0, received[2]);
            if (tick == 1) assertUsed(flow, 0, 0, 0, 0, 0, 60, 60, 60);
            else if (tick == 2) assertUsed(flow, 300, 300, 300, 100, 100, 100, 100, 100);
            else assertUsed(flow, 100, 100, 100, 100, 100, 100, 100, 100);
        }
    }

    @Test
    void deliverySeesEveryBendInEitherDirectionAndPaysForOnlyTheActualDebit() {
        int[] links = links(7);
        link(links, 0, EAST, 1);
        link(links, 1, SOUTH, 2);
        link(links, 2, EAST, 3);
        link(links, 3, SOUTH, 4);
        link(links, 4, EAST, 5);
        link(links, 5, EAST, 6);
        var flow = new FluidNetworkFlow(links);
        for (int source : new int[] {0, 6}) {
            flow.reset();
            for (int i = 0; i < 7; i++) flow.pipe(i, i == 2 ? 80 : 600, i == source ? 100 : 0, OPEN);
            int destination = port(6 - source, UP);
            flow.request(destination, 600);
            flow.dispatch((sender, target, offered, path, length) -> {
                assertEquals(source, sender);
                assertEquals(destination, target);
                assertEquals(80, offered);
                assertEquals(7, length);
                for (int i = 0; i < length; i++) assertEquals(source == 0 ? i : 6 - i, path[i]);
                return 65;
            });
            assertEquals(65, flow.drawn(source));
            assertUsed(flow, 65, 65, 65, 65, 65, 65, 65);
        }
    }

    @Test
    void twoSourcesCanSupplyOneOutletWithoutExceedingTheSharedPipeBudget() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 20, 8, OPEN);
        flow.pipe(1, 12, 0, OPEN);
        flow.pipe(2, 20, 7, OPEN);
        flow.request(port(1, UP), 20);
        assertDelivery(flow, port(1, UP), 12);
        assertEquals(0, flow.drawn(1));
        assertEquals(12, flow.drawn(0) + flow.drawn(2));
        assertTrue(flow.drawn(0) <= 8 && flow.drawn(2) <= 7);
        assertUsed(flow, flow.drawn(0), 12, flow.drawn(2));
    }

    @Test
    void aTankWithTwoOutletsSharesOneBudgetEvenWhenThePipeGroupingIsUnchanged() {
        var flow = line(3);
        for (int tick = 0; tick < 3; tick++) {
            flow.reset();
            flow.pipe(0, 600, 600, 1 << UP);
            flow.pipe(1, 600, 0, OPEN);
            flow.pipe(2, 600, 600, 1 << UP);
            if (tick == 1) {
                flow.share(0, 2, 600);
                flow.share(2, 2, 600);
            }
            flow.request(port(0, UP), 600);
            flow.request(port(2, UP), 600);
            long share = tick == 1 ? 300 : 600;
            assertArrayEquals(new long[] {share, 0, share}, receiveUp(flow, 3));
            assertDrawn(flow, share, 0, share);
            assertUsed(flow, share, 0, share);
        }
    }

    @Test
    void sharedSupplyIsRoutedToTheOutletThatNoOtherSourceCanReach() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 600, 600, OPEN);
        flow.pipe(1, 600, 600, 1 << UP);
        flow.pipe(2, 600, 600, 1 << UP);
        flow.share(1, 1, 600);
        flow.share(2, 1, 600);
        flow.request(port(1, UP), 600);
        flow.request(port(2, UP), 600);
        assertArrayEquals(new long[] {0, 600, 600}, receiveUp(flow, 3));
        assertDrawn(flow, 600, 0, 600);
        assertUsed(flow, 600, 600, 600);
    }

    @Test
    void sharedInletsCountAsOneSupplierAndRetainTheirIndividualPortLimits() {
        var flow = line(4);
        flow.reset();
        flow.pipe(0, 600, 125, OPEN);
        flow.pipe(1, 600, 250, OPEN);
        flow.pipe(2, 600, 600, OPEN);
        flow.pipe(3, 600, 0, OPEN);
        flow.share(0, 0, 600);
        flow.share(1, 0, 600);
        flow.request(port(3, UP), 600);
        assertDelivery(flow, port(3, UP), 600);
        assertEquals(300, flow.drawn(0) + flow.drawn(1));
        assertTrue(flow.drawn(0) <= 125 && flow.drawn(1) <= 250);
        assertEquals(300, flow.drawn(2));
    }

    @Test
    void aWholeDeliveryReducesTheSharedAllowanceForOtherInletsAndOverflow() {
        var flow = line(2);
        flow.reset();
        flow.pipe(0, 600, 600, OPEN);
        flow.pipe(1, 600, 600, OPEN);
        flow.share(0, 0, 600);
        flow.share(1, 0, 600);
        flow.request(port(0, UP), 334, 334);
        flow.request(port(1, UP), 334, 334);
        flow.request(port(1, SOUTH), 100);
        long[] received = new long[12];
        flow.dispatch((sender, target, offered, path, length) -> {
            received[target] += offered;
            return offered;
        });
        assertEquals(334, received[port(0, UP)]);
        assertEquals(0, received[port(1, UP)]);
        assertEquals(100, received[port(1, SOUTH)]);
        flow.beginOverflow();
        flow.request(port(1, UP), 600);
        assertDelivery(flow, port(1, UP), 166);
        assertEquals(600, flow.drawn(0) + flow.drawn(1));
    }

    @Test
    void distributedSupplyReachesOneContinuousReceiverInSingleSourceSlices() {
        int count = 4096;
        var flow = line(count);
        flow.reset();
        for (int i = 0; i < count; i++) flow.pipe(i, count, 1, OPEN);
        flow.request(port(count - 1, UP), count);
        int[] calls = {0};
        flow.dispatch((sender, target, offered, path, length) -> {
            calls[0]++;
            assertEquals(port(count - 1, UP), target);
            assertEquals(1, offered);
            assertEquals(count - sender, length);
            assertEquals(sender, path[0]);
            assertEquals(count - 1, path[length - 1]);
            return offered;
        });
        assertEquals(count, calls[0]);
        for (int i = 0; i < count; i++) {
            assertEquals(1, flow.drawn(i));
            assertEquals(i + 1, flow.used(i));
        }
    }

    @Test
    void equivalentSourcesSplitTheBottleneckAndRotateWhenExecutionAcceptsLess() {
        var flow = line(3);
        long[] totals = new long[3];
        for (int capacity : new int[] {10, 4, 4}) {
            flow.reset();
            flow.pipe(0, 60, 60, OPEN);
            flow.pipe(1, 10, 0, OPEN);
            flow.pipe(2, 60, 60, OPEN);
            flow.request(port(1, UP), 60);
            long[] received = {0};
            flow.dispatch((sender, target, offered, path, length) -> {
                assertEquals(port(1, UP), target);
                assertEquals(5, offered);
                long accepted = Math.min(capacity - received[0], offered);
                received[0] += accepted;
                totals[sender] += accepted;
                return accepted;
            });
            assertEquals(capacity, received[0]);
            assertEquals(capacity, flow.drawn(0) + flow.drawn(2));
            assertUsed(flow, flow.drawn(0), capacity, flow.drawn(2));
            if (capacity == 10) assertDrawn(flow, 5, 0, 5);
        }
        assertArrayEquals(new long[] {9, 0, 9}, totals);
    }

    @Test
    void serialOutletsGetEqualSharesRegardlessOfDistanceFromTheSource() {
        var flow = line(3);
        flow.reset();
        for (int i = 0; i < 3; i++) {
            flow.pipe(i, 600, i == 0 ? 600 : 0, OPEN);
            flow.request(port(i, UP), 1000);
        }
        long[] received = new long[3];
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(UP, target % 6);
            received[target / 6] += offered;
            return offered;
        });
        assertArrayEquals(new long[] {200, 200, 200}, received);
        assertDrawn(flow, 600, 0, 0);
        assertUsed(flow, 600, 400, 200);
    }

    @Test
    void aConstrainedOutletReturnsItsExcessShareToAllOtherConsumers() {
        var flow = line(3);
        flow.reset();
        for (int i = 0; i < 3; i++) {
            flow.pipe(i, i == 2 ? 100 : 600, i == 0 ? 600 : 0, OPEN);
            flow.request(port(i, UP), 600);
        }
        assertArrayEquals(new long[] {250, 250, 100}, receiveUp(flow, 3));
        assertDrawn(flow, 600, 0, 0);
        assertUsed(flow, 600, 350, 100);
    }

    @Test
    void aSmallLocalSupplyDoesNotIsolateAnOutletFromItsNeighbors() {
        var flow = line(2);
        long[] totals = new long[2];
        for (int tick = 0; tick < 2; tick++) {
            flow.reset();
            flow.pipe(0, 600, 100, OPEN);
            flow.pipe(1, 600, 1, OPEN);
            for (int i = 0; i < 2; i++) flow.request(port(i, UP), 600);
            long[] received = receiveUp(flow, 2);
            assertEquals(101, received[0] + received[1]);
            assertEquals(1, Math.abs(received[0] - received[1]));
            assertDrawn(flow, 100, 1);
            for (int i = 0; i < 2; i++) totals[i] += received[i];
        }
        assertArrayEquals(new long[] {101, 101}, totals);
    }

    @Test
    void severalSourcesShareASingleTrunkBetweenNearAndFarOutlets() {
        var flow = line(6);
        long[] received = new long[2];
        for (int tick = 0; tick < 12; tick++) {
            flow.reset();
            for (int i = 0; i < 6; i++) flow.pipe(i, i == 3 ? 10 : 100, i < 3 ? 100 : 0, OPEN);
            flow.request(port(4, UP), 100);
            flow.request(port(5, UP), 100);
            flow.dispatch((sender, target, offered, path, length) -> {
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
                flow.pipe(i, 100, i == 0 ? 1 : 0, OPEN);
                flow.request(port(i, UP), 100);
            }
            flow.dispatch((sender, target, offered, path, length) -> {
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
        flow.pipe(0, 10, 10, OPEN);
        flow.pipe(1, 10, 4, OPEN);
        flow.request(port(0, UP), 10);
        flow.request(port(0, SOUTH), 10);
        long[] received = {0};
        flow.dispatch((sender, target, offered, path, length) -> {
            long accepted = target == port(0, UP) ? Math.min(3, offered) : offered;
            received[0] += accepted;
            return accepted;
        });
        assertEquals(10, received[0]);
        assertDrawn(flow, 6, 4);
        assertUsed(flow, 10, 4);
    }

    @Test
    void overflowOnlySpendsSupplyAndBandwidthLeftByConsumers() {
        var flow = line(6);
        flow.reset();
        for (int i = 0; i < 6; i++) flow.pipe(i, i == 2 ? 500 : 600, i == 0 ? 550 : 0, OPEN);
        flow.request(port(5, UP), 334, 334);
        assertDelivery(flow, port(5, UP), 334);
        flow.beginOverflow();
        flow.request(port(3, UP), 600);
        assertDelivery(flow, port(3, UP), 166);
        flow.beginOverflow();
        flow.request(port(1, UP), 600);
        assertDelivery(flow, port(1, UP), 50);
        assertDrawn(flow, 550, 0, 0, 0, 0, 0);
        assertUsed(flow, 550, 550, 500, 500, 334, 334);
    }

    @Test
    void indivisibleDemandDoesNotCompeteForAnUnaffordableRemainder() {
        var flow = line(2);
        flow.reset();
        flow.pipe(0, 600, 1, OPEN);
        flow.pipe(1, 600, 0, OPEN);
        flow.request(port(1, UP), 20);
        flow.request(port(1, SOUTH), 334, 334);
        assertDelivery(flow, port(1, UP), 1);
        assertDrawn(flow, 1, 0);
    }

    @Test
    void twoSmallSuppliesCannotPoolToPayOneIndivisibleRequest() {
        var flow = line(2);
        flow.reset();
        for (int i = 0; i < 2; i++) {
            flow.pipe(i, 600, 200, OPEN);
            flow.request(port(i, UP), 334, 334);
        }
        flow.dispatch((sender, target, offered, path, length) -> fail("Neither supplier can pay a whole level"));
        assertDrawn(flow, 0, 0);
        assertUsed(flow, 0, 0);
    }

    @Test
    void indivisibleRequestNeedsOneWideRouteEvenIfTwoRoutesSumToEnough() {
        var flow = square();
        flow.reset();
        flow.pipe(0, 600, 600, OPEN);
        flow.pipe(1, 300, 0, OPEN);
        flow.pipe(2, 300, 0, OPEN);
        flow.pipe(3, 600, 0, OPEN);
        flow.request(port(3, UP), 334, 334);
        flow.request(port(3, EAST), 600);
        assertDelivery(flow, port(3, EAST), 600);
        assertDrawn(flow, 600, 0, 0, 0);
        assertUsed(flow, 600, 300, 300, 600);
    }

    @Test
    void wholeOfferFollowsAnOpenRouteFromOneEligibleSupplier() {
        var flow = line(4);
        flow.reset();
        flow.pipe(0, 600, 600, OPEN & ~(1 << EAST));
        flow.pipe(1, 600, 200, OPEN);
        flow.pipe(2, 400, 0, OPEN);
        flow.pipe(3, 600, 500, OPEN);
        flow.request(port(1, UP), 600, 334);
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(3, sender);
            assertEquals(400, offered);
            assertArrayEquals(new int[] {3, 2, 1}, Arrays.copyOf(path, length));
            return 334;
        });
        assertDrawn(flow, 0, 0, 0, 334);
        assertUsed(flow, 0, 334, 334, 334);
    }

    @Test
    void wholeDeliveriesPayEachLeakOnlyOnceAndUseLessBandwidthDownstream() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 296, 600, OPEN, 4);
        flow.pipe(1, 292, 0, OPEN, 4);
        flow.pipe(2, 288, 0, OPEN);
        flow.request(port(2, UP), 144, 144);
        flow.request(port(2, SOUTH), 144, 144);
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(target == port(2, UP) ? 152 : 144, offered);
            assertEquals(144, flow.net((int) offered, path, length));
            return offered;
        });
        assertDrawn(flow, 296, 0, 0);
        assertUsed(flow, 296, 292, 288);
    }

    @Test
    void aContinuousSliceCanPayPartOfTheLeakBeforeTheCasting() {
        var flow = line(2);
        flow.reset();
        flow.pipe(0, 148, 148, OPEN, 4);
        flow.pipe(1, 144, 0, OPEN);
        flow.request(port(0, UP), 2);
        flow.request(port(1, UP), 144, 144);
        flow.dispatch((sender, target, offered, path, length) -> {
            boolean casting = target == port(1, UP);
            assertEquals(casting ? 146 : 2, offered);
            assertEquals(casting ? 144 : 0, flow.net((int) offered, path, length));
            return offered;
        });
        assertDrawn(flow, 148, 0);
        assertUsed(flow, 148, 144);
    }

    @Test
    void anInteriorPipeMustCarryTheWholeChargeIncludingItsOwnLeak() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 600, 600, OPEN);
        flow.pipe(1, 147, 0, OPEN, 4);
        flow.pipe(2, 144, 0, OPEN);
        flow.request(port(2, UP), 144, 144);
        flow.dispatch((sender, target, offered, path, length) -> fail("No feasible route; do not spend any fluid"));
        assertDrawn(flow, 0, 0, 0);
        assertUsed(flow, 0, 0, 0);
    }

    @Test
    void aLongerRouteCanAvoidAnUnaffordableLeakFromTheSameSource() {
        var flow = new FluidNetworkFlow(grid(2, 3));
        flow.reset();
        for (int i = 0; i < 6; i++) flow.pipe(i, 600, i == 0 ? 144 : 0, OPEN, i == 1 ? 4 : 0);
        flow.request(port(2, UP), 144, 144);
        assertDelivery(flow, port(2, UP), 144);
        assertUsed(flow, 144, 0, 144, 144, 144, 144);
    }

    @Test
    void aRejectedWholeSliceLeavesTheRequestOpenForTheNextSource() {
        var flow = line(3);
        flow.reset();
        flow.pipe(0, 600, 144, OPEN);
        flow.pipe(1, 144, 0, OPEN);
        flow.pipe(2, 600, 148, OPEN, 4);
        flow.request(port(1, UP), 144, 144);
        int[] calls = {0};
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(calls[0]++ == 0 ? 0 : 2, sender);
            assertEquals(144, flow.net((int) offered, path, length));
            return sender == 0 ? 0 : offered;
        });
        assertEquals(2, calls[0]);
        assertDrawn(flow, 0, 0, 148);
        assertUsed(flow, 0, 144, 148);
    }

    @Test
    void continuousDemandDoesNotStarveAnAffordableIncrementBehindAFork() {
        var flow = line(2);
        long[] totals = new long[12];
        for (int tick = 0; tick < 6; tick++) {
            flow.reset();
            flow.pipe(0, 600, 450, OPEN);
            flow.pipe(1, 600, 0, OPEN);
            flow.request(port(0, UP), 600);
            flow.request(port(1, UP), 600);
            flow.request(port(1, SOUTH), 334, 334);
            flow.dispatch((sender, target, offered, path, length) -> {
                if (target == port(1, SOUTH)) assertEquals(334, offered);
                totals[target] += offered;
                return offered;
            });
            assertDrawn(flow, 450, 0);
        }
        assertEquals(6 * 450, Arrays.stream(totals).sum());
        assertTrue(totals[port(1, SOUTH)] > 0);
        assertTrue(totals[port(0, UP)] > 0 && totals[port(1, UP)] > 0);
    }

    @Test
    void aRefilledDiscreteRequestCannotStarveAContinuousNeighbor() {
        var flow = line(1);
        long[] totals = new long[6];
        for (int tick = 0; tick < 4; tick++) {
            flow.reset();
            flow.pipe(0, 600, 334, OPEN);
            flow.request(UP, 334, 334);
            flow.request(SOUTH, 600);
            flow.dispatch((sender, port, offered, path, length) -> {
                totals[port] += offered;
                return offered;
            });
            assertEquals(334, flow.drawn(0));
        }
        assertEquals(668, totals[UP]);
        assertEquals(668, totals[SOUTH]);
    }

    @Test
    void indivisibleOutletsAlternateWhenTheBudgetOnlyCoversOneIncrement() {
        var flow = line(1);
        long[] totals = new long[6];
        for (int tick = 0; tick < 2; tick++) {
            flow.reset();
            flow.pipe(0, 600, 600, OPEN);
            flow.request(port(0, SOUTH), 334, 334);
            flow.request(port(0, EAST), 334, 334);
            flow.dispatch((sender, target, offered, path, length) -> {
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
            flow.pipe(0, 20, 0, OPEN);
            flow.pipe(1, 5, 20, OPEN);
            flow.pipe(2, 20, 0, OPEN);
            flow.request(port(0, UP), 20);
            flow.request(port(2, UP), 20);
            long[] received = new long[3];
            flow.dispatch((sender, target, offered, path, length) -> {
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
    void onlyUncappedOutletsTakeTurnsReceivingTheRemainder() {
        var flow = line(1);
        long[] totals = new long[3];
        for (int tick = 0; tick < 6; tick++) {
            flow.reset();
            flow.pipe(0, 10, 10, OPEN);
            flow.request(0, 1);
            flow.request(1, 10);
            flow.request(2, 10);
            flow.dispatch((sender, port, offered, path, length) -> {
                totals[port] += offered;
                return offered;
            });
        }
        assertArrayEquals(new long[] {6, 27, 27}, totals);
    }

    @Test
    void largeStocksConvergingOnASmallConsumerNeedNotFitInOneLong() {
        int[] links = links(4);
        link(links, 0, EAST, 1);
        link(links, 0, SOUTH, 2);
        link(links, 0, 0, 3);
        var flow = new FluidNetworkFlow(links);
        flow.reset();
        flow.pipe(0, 600, 0, OPEN);
        for (int i = 1; i < 4; i++) flow.pipe(i, Long.MAX_VALUE / 2, Long.MAX_VALUE, OPEN);
        flow.request(UP, 600);
        assertDelivery(flow, UP, 600);
        assertDrawn(flow, 0, 200, 200, 200);
    }

    @Test
    void smallRequestsAreSatisfiedBeforeDividingALongBudgetAcrossTheOtherOpenPorts() {
        var flow = line(1);
        long available = 2L * Integer.MAX_VALUE - 1;
        flow.reset();
        flow.pipe(0, available, available, OPEN & ~(1 << SOUTH));
        flow.request(port(0, 0), 7);
        flow.request(port(0, UP), Integer.MAX_VALUE);
        flow.request(port(0, 2), Integer.MAX_VALUE);
        flow.request(port(0, SOUTH), 100);
        long[] received = new long[4];
        flow.dispatch((sender, target, offered, path, length) -> {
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
        flow.pipe(0, 30, 30, OPEN);
        flow.pipe(1, 30, 0, OPEN);
        long[] capacity = {0, 5, 30};
        long[] received = new long[3];
        for (int side = 0; side < 3; side++) flow.request(port(1, side), 30);
        flow.dispatch((sender, target, offered, path, length) -> {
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
            flow.pipe(0, 20, source == 0 ? 10 : 0, OPEN & ~(1 << EAST));
            flow.pipe(1, 20, source == 1 ? 10 : 0, 1 << UP);
            flow.pipe(2, 20, 0, OPEN);
            flow.pipe(3, 20, 0, OPEN);
            flow.request(port(1 - source, UP), 8);
            if (source == 0) {
                assertDelivery(flow, port(1, UP), 8);
                assertDrawn(flow, 8, 0, 0, 0);
                assertUsed(flow, 8, 8, 8, 8);
            } else {
                flow.dispatch((sender, target, offered, path, length) -> fail("The outlet has no open return route"));
                assertDrawn(flow, 0, 0, 0, 0);
                assertUsed(flow, 0, 0, 0, 0);
            }
        }
    }

    @Test
    void saturatedBranchDoesNotStrandAReachableOutletOnAParallelPath() {
        var flow = square();
        flow.reset();
        flow.pipe(0, 20, 20, OPEN);
        flow.pipe(1, 3, 0, OPEN);
        flow.pipe(2, 7, 0, OPEN);
        flow.pipe(3, 20, 0, OPEN);
        flow.request(port(3, UP), 12);
        assertDelivery(flow, port(3, UP), 10);
        assertDrawn(flow, 10, 0, 0, 0);
        assertUsed(flow, 10, 3, 7, 10);
    }

    @Test
    void balancingCancelsTheSquareCirculationBeforeDeliveryAndReplay() {
        var flow = square();
        for (int turn = 0; turn < 2; turn++) {
            flow.reset(turn);
            flow.pipe(0, 10, 10, OPEN);
            flow.pipe(1, 10, 4, OPEN);
            flow.pipe(2, 10, 1, OPEN);
            flow.pipe(3, 10, 0, OPEN);
            flow.request(port(0, UP), 2);
            flow.request(port(2, UP), 2);
            flow.request(port(3, UP), 8);
            // Balancing leaves a loop through all four segments. Only net paths
            // may spend bandwidth, regardless of which supplier commits first.
            assertArrayEquals(new long[] {2, 0, 2, 8}, receiveUp(flow, 4));
            assertDrawn(flow, 7, 4, 1, 0);
            assertUsed(flow, 7, 4, 6, 8);
        }
    }

    @Test
    void aThinFirstRouteCannotHideAWiderRouteToADiscreteOutlet() {
        var flow = square();
        flow.reset();
        for (int i = 0; i < 4; i++) flow.pipe(i, i == 2 ? 100 : 600, i == 0 ? 600 : 0, OPEN);
        flow.request(port(3, UP), 334, 334);
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(port(3, UP), target);
            assertEquals(334, offered);
            return offered;
        });
        assertDrawn(flow, 334, 0, 0, 0);
        assertUsed(flow, 334, 334, 0, 334);
    }

    @Test
    void parallelThinRungsFeedTheSameOutletThroughSeparatePaths() {
        int width = 32;
        int[] links = links(3 * width);
        for (int i = 0; i < width; i++) {
            link(links, i, SOUTH, width + i);
            link(links, width + i, SOUTH, 2 * width + i);
            if (i == 0) continue;
            link(links, i - 1, EAST, i);
            link(links, 2 * width + i - 1, EAST, 2 * width + i);
        }
        var flow = new FluidNetworkFlow(links);
        flow.reset();
        for (int i = 0; i < 3 * width; i++) flow.pipe(i, i / width == 1 ? 1 : width, i == 0 ? width : 0, OPEN);
        int outlet = port(2 * width, UP);
        flow.request(outlet, width);
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(outlet, target);
            assertEquals(1, offered);
            return offered;
        });
        assertEquals(width, flow.drawn(0));
        for (int i = 0; i < width; i++) assertEquals(1, flow.used(width + i));
    }

    @Test
    void oneInletCanFeedBothTerminalPortsOverTwoParallelRoutes() {
        var flow = square();
        flow.reset();
        flow.pipe(0, 600, 600, OPEN);
        flow.pipe(1, 300, 0, OPEN);
        flow.pipe(2, 300, 0, OPEN);
        flow.pipe(3, 600, 0, OPEN);
        flow.request(port(3, UP), 600);
        flow.request(port(3, EAST), 600);
        long[] received = new long[6];
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(3, target / 6);
            received[target % 6] += offered;
            return offered;
        });
        assertEquals(300, received[UP]);
        assertEquals(300, received[EAST]);
        assertDrawn(flow, 600, 0, 0, 0);
        assertUsed(flow, 600, 300, 300, 600);
    }

    @Test
    void aSkippedOutletIsNotAReceiptWhenTheChosenOutletRefuses() {
        var flow = line(1);
        flow.reset();
        flow.pipe(0, 600, 1, OPEN);
        flow.request(UP, 600);
        flow.request(SOUTH, 600);
        int[] calls = {0};
        flow.dispatch((sender, port, offered, path, length) -> {
            calls[0]++;
            assertEquals(1, offered);
            return 0;
        });
        assertEquals(2, calls[0]);
        assertDrawn(flow, 0);
        assertUsed(flow, 0);
    }

    @Test
    void continuousDeliveryCannotCommitBothSourcesToTheSameDownstreamPath() {
        // Y <- A -> X <- B. Giving A half of X would strand half of B's supply.
        var flow = line(4);
        flow.reset();
        flow.pipe(0, 600, 0, 1 << UP);
        flow.pipe(1, 600, 600, OPEN);
        flow.pipe(2, 600, 0, 1 << UP);
        flow.pipe(3, 600, 600, OPEN);
        flow.request(port(0, UP), 600);
        flow.request(port(2, UP), 600);
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(port(sender - 1, UP), target);
            assertEquals(600, offered);
            assertEquals(2, length);
            assertEquals(sender, path[0]);
            assertEquals(sender - 1, path[1]);
            return offered;
        });
        assertDrawn(flow, 0, 600, 0, 600);
        assertUsed(flow, 600, 600, 600, 600);
    }

    @Test
    void connectedGridFeedsAllConsumersEvenWhenInputsAndOutputsOccupyDifferentRows() {
        var flow = new FluidNetworkFlow(grid(32, 32));
        checkGrid(flow, 0, 600, 600);
        checkGrid(flow, 0, 600, 600);
        checkGrid(flow, 0, 588, 588);
        checkGrid(flow, 0, 576, 600);
        checkGrid(flow, 0, 600, 576);
        checkGrid(flow, 16, 600, 600);
    }

    private static void checkGrid(FluidNetworkFlow flow, int firstOutput, int even, int odd) {
        flow.reset();
        int inputs = 32 - firstOutput;
        int perSink = (even + odd) / 3;
        long[] expected = new long[1024 * 6];
        for (int node = 0; node < 1024; node++) {
            int row = node / 32, column = node % 32;
            int supply = row % 2 == 0 ? even : odd;
            flow.pipe(node, 600, column == 0 && row < inputs ? supply : 0, OPEN);
            if (row < firstOutput) continue;
            // In the crossing case, row r can turn south at column 15-r to reach r+16.
            // Even rows can supply the mid-line tap on the next odd row.
            if (column == 31) expected[port(node, EAST)] = perSink;
            if (column == 15 && row % 2 == 1) expected[port(node, UP)] = perSink;
        }
        for (int p = 0; p < expected.length; p++) if (expected[p] > 0) flow.request(p, 600);
        long[] received = new long[expected.length];
        flow.dispatch((sender, target, offered, path, length) -> {
            received[target] += offered;
            return offered;
        });
        assertEquals(inputs / 2 * (even + odd), Arrays.stream(received).sum());
        assertArrayEquals(expected, received);
        for (int node = 0; node < 1024; node++) {
            int supply = node / 32 % 2 == 0 ? even : odd;
            assertEquals(node % 32 == 0 && node / 32 < inputs ? supply : 0, flow.drawn(node));
            assertTrue(flow.drawn(node) <= flow.used(node) && flow.used(node) <= 600);
        }
    }

    @Test
    void allDirectedSquaresMatchAnExhaustiveVertexCut() {
        int[] links = grid(2, 2);
        var flow = new FluidNetworkFlow(links);
        int[] supply = {4, 0, 0, 3}, demand = {0, 4, 3, 0}, budget = {4, 6, 5, 4};
        for (int directions = 0; directions < 256; directions++) {
            flow.reset();
            int[] adjacent = new int[4];
            int bit = 1;
            for (int node = 0; node < 4; node++) {
                int mask = 1 << UP;
                for (int side = 0; side < 6; side++) {
                    int next = links[port(node, side)];
                    if (next < 0) continue;
                    if ((directions & bit) != 0) {
                        mask |= 1 << side;
                        adjacent[node] |= 1 << next;
                    }
                    bit <<= 1;
                }
                flow.pipe(node, budget[node], supply[node], mask);
                if (demand[node] > 0) flow.request(port(node, UP), demand[node]);
            }
            long[] received = receiveUp(flow, 4);
            long drawn = 0;
            for (int i = 0; i < 4; i++) {
                assertTrue(received[i] <= demand[i] && flow.drawn(i) <= supply[i]);
                assertTrue(Math.max(received[i], flow.drawn(i)) <= flow.used(i) && flow.used(i) <= budget[i]);
                drawn += flow.drawn(i);
            }
            assertEquals(drawn, Arrays.stream(received).sum());
            assertEquals(minCut(adjacent, budget, supply, demand), drawn, "directions " + directions);
        }
    }

    // Enumerate both halves of each pipe on the source side. Cutting a pipe costs its bandwidth;
    // an open link from an output to an input cannot itself be cut.
    private static int minCut(int[] adjacent, int[] budget, int[] supply, int[] demand) {
        int best = Integer.MAX_VALUE;
        cuts:
        for (int partition = 0; partition < 256; partition++) {
            int inputs = partition & 15, outputs = partition >>> 4, cost = 0;
            for (int node = 0; node < 4; node++) {
                int bit = 1 << node;
                if ((inputs & bit) == 0) cost += supply[node];
                if ((inputs & ~outputs & bit) != 0) cost += budget[node];
                if ((outputs & bit) == 0) continue;
                if ((adjacent[node] & ~inputs) != 0) continue cuts;
                cost += demand[node];
            }
            best = Math.min(best, cost);
        }
        return best;
    }

    @Test
    void longLineDoesNotRequireAStackFramePerPipe() {
        int count = 16_384;
        var flow = line(count);
        flow.reset();
        for (int i = 0; i < count; i++) flow.pipe(i, 10, i == 0 ? 7 : 0, OPEN);
        flow.request(port(count - 1, UP), 9);
        assertDelivery(flow, port(count - 1, UP), 7);
        for (int i = 0; i < count; i++) {
            assertEquals(i == 0 ? 7 : 0, flow.drawn(i));
            assertEquals(7, flow.used(i));
        }
    }

    private static long[] receiveUp(FluidNetworkFlow flow, int count) {
        long[] received = new long[count];
        flow.dispatch((sender, target, offered, path, length) -> {
            assertEquals(UP, target % 6);
            assertTrue(offered > 0);
            received[target / 6] += offered;
            return offered;
        });
        return received;
    }

    private static void assertDelivery(FluidNetworkFlow flow, int target, long amount) {
        long[] total = {0};
        flow.dispatch((sender, to, offered, path, length) -> {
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
        return new FluidNetworkFlow(grid(1, count));
    }

    private static FluidNetworkFlow square() {
        return new FluidNetworkFlow(grid(2, 2));
    }

    private static int[] grid(int rows, int columns) {
        int[] links = links(rows * columns);
        for (int node = 0; node < rows * columns; node++) {
            if (node % columns != 0) link(links, node - 1, EAST, node);
            if (node >= columns) link(links, node - columns, SOUTH, node);
        }
        return links;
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
