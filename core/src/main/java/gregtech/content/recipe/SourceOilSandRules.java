package gregtech.content.recipe;

import static gregtech.api.material.GTValues.U;
import static gregtech.content.recipe.SourceOreCrushingRules.Resolver;
import static gregtech.content.recipe.SourceOreCrushingRules.Slot;
import static gregtech.content.recipe.SourceOreCrushingRules.Stack;

import gregtech.content.block.stone.OreHostFacts;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** GT6 OilSand ore-registration Centrifuge rules. */
public final class SourceOilSandRules {
    private SourceOilSandRules() {}

    public static final String OIL_SAND = "OilSand";
    public static final String SAND = "Sand";
    public static final long WEIGHT_STANDARD = 2 * U,
            WEIGHT_RAW_ITEM = 2 * U,
            WEIGHT_DENSE = 4 * U,
            WEIGHT_RAW_BLOCK = 18 * U;
    public static final int OUTPUT_SLOTS = 6;

    public enum Status {
        ROW,
        NO_ROW
    }

    public record Byproduct(String material, long amount) {}

    public record Request(long prefixWeight, List<Byproduct> byproducts) {
        public Request {
            byproducts = List.copyOf(byproducts);
        }
    }

    public record Result(Status status, List<Slot> slots, long ticks, long oilMb, String reason) {
        public Result {
            slots = List.copyOf(slots);
        }

        public int power() {
            return 16;
        }

        public boolean optimize() {
            return true;
        }
    }

    public record HostProfile(String sourcePrefix, long prefixWeight, List<Byproduct> byproducts) {
        public HostProfile {
            byproducts = List.copyOf(byproducts);
        }
    }

    public static boolean isOilSand(String canonicalName) {
        return OIL_SAND.equals(canonicalName);
    }

    public static boolean eligible(boolean orePrefix, boolean container, String sourcePrefix) {
        if (!orePrefix || container || sourcePrefix == null) return false;
        return switch (sourcePrefix) {
            case "oreBedrock", "orePoor", "oreSmall", "oreRich", "oreNormal" -> false;
            default -> true;
        };
    }

    public static HostProfile hostProfile(String nativeHostId) {
        if (nativeHostId == null) return null;
        String sediment = switch (nativeHostId) {
            case "sand" -> "oreSand";
            case "red_sand" -> "oreRedSand";
            case "gravel" -> "oreGravel";
            case "mud" -> "oreMud";
            default -> null;
        };
        if (sediment != null) return new HostProfile(sediment, WEIGHT_STANDARD, List.of());
        var host = OreHostFacts.hostProfile(nativeHostId);
        return host == null
                ? null
                : new HostProfile(
                        host.sourcePrefix(),
                        WEIGHT_STANDARD,
                        host.hasGangue()
                                ? List.of(new Byproduct(host.gangueMaterial(), host.gangueAmount()))
                                : List.of());
    }

    public static Result plan(Request request, Resolver resolver) {
        if (request == null || resolver == null) return noRow("missing planning context");
        if (request.prefixWeight() <= 0) return noRow("non-positive prefix weight");
        try {
            long ticks = unitsUp(request.prefixWeight(), 64);
            long oilMb = unitsUp(request.prefixWeight(), 250);
            if (ticks > Integer.MAX_VALUE || oilMb > Integer.MAX_VALUE) return noRow("duration/fluid overflow");
            var slots = new ArrayList<>(Collections.nCopies(OUTPUT_SLOTS, new Slot(null, 10000)));
            Stack sand = SourceOreCrushingRules.dust(resolver, SAND, Math.multiplyExact(request.prefixWeight(), 2));
            slots.set(0, new Slot(sand, 10000));
            for (int i = 0; i < Math.min(5, request.byproducts().size()); i++) {
                Byproduct byproduct = request.byproducts().get(i);
                if (byproduct.material() == null || byproduct.amount() < 0 || byproduct.amount() > Long.MAX_VALUE / 72)
                    return noRow("invalid prefix byproduct");
                Stack output = SourceOreCrushingRules.dust(resolver, byproduct.material(), byproduct.amount());
                slots.set(i + 1, new Slot(output, 10000));
            }
            return new Result(Status.ROW, slots, ticks, oilMb, "OilSand event");
        } catch (ArithmeticException overflow) {
            return noRow("numeric overflow");
        }
    }

    private static long unitsUp(long amount, long target) {
        long divisor = U;
        if (divisor % target == 0) {
            divisor /= target;
            target = 1;
        } else if (target % divisor == 0) {
            target /= divisor;
            divisor = 1;
        }
        long product = Math.multiplyExact(amount, target);
        return Math.addExact(product / divisor, product % divisor == 0 ? 0 : 1);
    }

    private static Result noRow(String reason) {
        return new Result(Status.NO_ROW, List.of(), 0, 0, reason);
    }
}
