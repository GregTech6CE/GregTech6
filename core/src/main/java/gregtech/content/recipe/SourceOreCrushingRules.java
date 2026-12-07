package gregtech.content.recipe;

import static gregtech.api.material.GTValues.U;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** GT6 RecipeMapHandlerCrushing / RecipeMapHammer ore crushing and gangue rules. */
public final class SourceOreCrushingRules {
    private SourceOreCrushingRules() {}

    public enum Machine {
        CRUSHER,
        HAMMER
    }

    public enum Kind {
        STANDARD,
        DENSE,
        RAW_ITEM,
        RAW_BLOCK,
        POOR,
        SMALL_RICH_NORMAL
    }

    public enum Form {
        CRUSHED,
        CRUSHED_TINY,
        DUST,
        DUST_SMALL,
        DUST_TINY,
        DUST_DIV72,
        GEM,
        BLOCK_DUST
    }

    public enum Status {
        ROW,
        NO_ROW
    }

    public enum HexoriumKind {
        NONE,
        BLACK_WHITE,
        RED_GREEN_BLUE
    }

    public static final String CINNABAR = "Cinnabar";
    public static final int SOURCE_CRUSHER_CAPACITY = 12, SOURCE_HAMMER_CAPACITY = 1;

    private static final Set<String> PULVERIZING_CINNABAR = Set.of("Mercury", "Redstone", "Cinnabar");
    private static final Set<String> HEXORIUM_BW = Set.of("HexoriumBlack", "HexoriumWhite");
    private static final Set<String> HEXORIUM_RGB = Set.of("HexoriumRed", "HexoriumGreen", "HexoriumBlue");

    public static boolean pulverizesCinnabar(String materialName) {
        return materialName != null && PULVERIZING_CINNABAR.contains(materialName);
    }

    public static HexoriumKind hexoriumKind(String materialName) {
        if (materialName == null) return HexoriumKind.NONE;
        if (HEXORIUM_BW.contains(materialName)) return HexoriumKind.BLACK_WHITE;
        if (HEXORIUM_RGB.contains(materialName)) return HexoriumKind.RED_GREEN_BLUE;
        return HexoriumKind.NONE;
    }

    public record Bonus(
            boolean pulverizingCinnabar,
            boolean mercuryByproduct,
            boolean cinnabarByproduct,
            boolean redstoneByproduct) {}

    public record Input(
            String material,
            String crushingTarget,
            long crushingUnitsPerU,
            int oreMultiplier,
            int processingMultiplier,
            int quality,
            Bonus bonus,
            HexoriumKind hexorium) {}

    /** Quality belongs to material, not crushingTarget. amount is the prefix's gangue amount. */
    public record Gangue(String material, long amount, int quality, String crushingTarget, long crushingUnitsPerU) {}

    public record Request(
            Machine machine,
            Kind kind,
            Input input,
            boolean hexoriumAdjustedHost,
            List<Gangue> gangue,
            int outputCapacity) {
        public Request {
            gangue = List.copyOf(gangue);
        }
    }

    public record Stack(Form form, String material, int count) {
        public Stack {
            Objects.requireNonNull(form);
            Objects.requireNonNull(material);
            if (count < 1) throw new IllegalArgumentException("Native output count must be positive");
        }
    }

    /** Null stack is an explicit empty slot, notably an unavailable Cinnabar bonus gem. */
    public record Slot(Stack stack, long chance) {}

    public record Result(Status status, List<Slot> slots, long ticks, String reason) {
        public Result {
            slots = List.copyOf(slots);
        }

        public int power() {
            return 16;
        }

        public boolean optimize() {
            return false;
        }
    }

    @FunctionalInterface
    public interface Resolver {
        /** Direct form existence for the given material and count. */
        boolean hasDirect(Form form, String material, int count);
    }

    /** PFAA sand rejection is Crusher-only; Hammer does not check it. */
    public static boolean eligible(
            Machine machine,
            boolean validData,
            boolean antimatter,
            boolean orePrefix,
            boolean bedrock,
            boolean dustOre,
            boolean container,
            boolean pfaaSand) {
        return machine != null
                && validData
                && !antimatter
                && orePrefix
                && !bedrock
                && !dustOre
                && !container
                && !(machine == Machine.CRUSHER && pfaaSand);
    }

    public static Result plan(Request request, Resolver resolver) {
        if (request == null || resolver == null) return noRow("missing planning context");
        try {
            return checkedPlan(request, resolver);
        } catch (ArithmeticException overflow) {
            return noRow("numeric range overflow");
        }
    }

    private static Result checkedPlan(Request r, Resolver resolver) {
        if (r.machine() == null || r.kind() == null || r.input() == null) return noRow("missing machine/input");
        if (r.kind() == Kind.SMALL_RICH_NORMAL) return noRow("small/rich/normal unsupported");
        Input in = r.input();
        if (in.material() == null || in.crushingTarget() == null || in.bonus() == null || in.hexorium() == null)
            return noRow("missing material context");
        if (in.crushingUnitsPerU() < 0 || in.oreMultiplier() < 0 || in.processingMultiplier() < 0)
            return noRow("negative amount or multiplier");
        boolean crusher = r.machine() == Machine.CRUSHER;
        long oreMultiplier = in.oreMultiplier();
        if (crusher && r.hexoriumAdjustedHost())
            oreMultiplier += in.hexorium() == HexoriumKind.BLACK_WHITE
                    ? 1
                    : in.hexorium() == HexoriumKind.RED_GREEN_BLUE ? -1 : 0;
        if (oreMultiplier < 0) return noRow("negative adjusted multiplier");
        long multiplier = Math.multiplyExact(oreMultiplier, in.processingMultiplier());
        multiplier = Math.multiplyExact(
                multiplier,
                r.kind() == Kind.RAW_BLOCK ? (crusher ? 2 : 9) : !crusher && r.kind() == Kind.DENSE ? 2 : 1);
        boolean poor = r.kind() == Kind.POOR;
        if (poor) multiplier = Math.multiplyExact(multiplier, crusher ? 3 : 2);
        long requested = units(in.crushingUnitsPerU(), multiplier, false);
        int count = crusher ? bindStack(requested) : Math.toIntExact(requested);
        if (!crusher && count == 0) return noRow("zero hammer output");
        Stack main = choose(
                resolver,
                in.crushingTarget(),
                count,
                poor
                        ? List.of(Form.CRUSHED_TINY, Form.DUST_TINY)
                        : crusher ? List.of(Form.CRUSHED, Form.DUST, Form.GEM) : List.of(Form.CRUSHED, Form.DUST));
        if (main == null) return noRow("primary output absent");
        long quality = Math.max(1, (long) in.quality() + 1);
        long ticks = Math.multiplyExact(Math.multiplyExact(poor ? 16L : crusher ? 128L : 32L, count), quality);
        if (ticks > Integer.MAX_VALUE) return noRow("duration overflow");
        if (poor) {
            return new Result(Status.ROW, List.of(new Slot(main, 10000)), Math.max(1, ticks), "poor early return");
        }
        int primarySlots = crusher ? r.kind() == Kind.RAW_BLOCK ? 9 : r.kind() == Kind.DENSE ? 4 : 2 : 1;
        int capacity = crusher ? r.outputCapacity() : Math.max(1, r.outputCapacity());
        if (capacity < primarySlots + (crusher ? 1 : 0)) return noRow("insufficient output capacity");
        var slots = new ArrayList<>(Collections.nCopies(capacity, new Slot(null, 10000)));
        for (int i = 0; i < primarySlots; i++) slots.set(i, new Slot(main, 10000));
        int next = primarySlots;
        if (crusher) {
            if (r.kind() == Kind.RAW_BLOCK) {
                ticks = Math.multiplyExact(ticks, 9);
                if (ticks > Integer.MAX_VALUE) return noRow("raw-block duration overflow");
                ticks /= 2;
            }
            if (r.kind() == Kind.DENSE) ticks = Math.multiplyExact(ticks, 2);
            if (ticks > Integer.MAX_VALUE) return noRow("dense duration overflow");
            long chance = bonusChance(in.bonus());
            if (chance > 0) {
                int bonusCount = r.kind() == Kind.RAW_BLOCK ? 9 : r.kind() == Kind.DENSE ? 2 : 1;
                Stack bonus = choose(resolver, CINNABAR, bonusCount, List.of(Form.GEM));
                slots.set(next++, new Slot(bonus, chance));
            }
        }
        for (Gangue gangue : r.gangue()) {
            if (gangue.material() == null || gangue.amount() < 0) return noRow("invalid gangue");
            ticks = Math.addExact(
                    ticks,
                    units(gangue.amount(), Math.multiplyExact(64L, Math.max(1, (long) gangue.quality() + 1)), true));
            if (next < capacity) {
                if (gangue.crushingTarget() == null || gangue.crushingUnitsPerU() < 0)
                    return noRow("invalid gangue target");
                Stack output = dust(
                        resolver, gangue.crushingTarget(), units(gangue.amount(), gangue.crushingUnitsPerU(), false));
                if (output != null) slots.set(next++, new Slot(output, 10000));
            }
        }
        if (ticks > Integer.MAX_VALUE) return noRow("duration overflow");
        return new Result(Status.ROW, slots, Math.max(1, ticks), "crushing row");
    }

    public static long bonusChance(Bonus b) {
        return (b.pulverizingCinnabar() ? 2500 : 0)
                + (b.mercuryByproduct() ? 1000 : 0)
                + (b.cinnabarByproduct() ? 500 : 0)
                + (b.redstoneByproduct() ? 500 : 0);
    }

    private static Stack choose(Resolver resolver, String material, int count, List<Form> forms) {
        for (Form form : forms) {
            if (resolver.hasDirect(form, material, count)) return new Stack(form, material, count);
        }
        return null;
    }

    static Stack dust(Resolver resolver, String material, long amount) {
        if (amount < U / 72) return null;
        var candidates = new ArrayList<Stack>();
        if (amount >= U * 72) candidates.add(new Stack(Form.BLOCK_DUST, material, bindStack(amount / (U * 9))));
        if (amount >= U && (amount >= U * 16 || amount % U == 0))
            candidates.add(new Stack(Form.DUST, material, bindStack(amount / U)));
        if (amount >= U / 4 && (amount >= U * 8 || amount % (U / 4) <= amount % (U / 9)))
            candidates.add(new Stack(Form.DUST_SMALL, material, bindStack(amount / (U / 4))));
        if (amount >= U / 9 && (amount >= U || amount % (U / 9) <= amount % (U / 72)))
            candidates.add(new Stack(Form.DUST_TINY, material, bindStack(amount / (U / 9))));
        candidates.add(new Stack(Form.DUST_DIV72, material, bindStack(amount / (U / 72))));
        for (Stack stack : candidates) {
            if (resolver.hasDirect(stack.form(), stack.material(), stack.count())) return stack;
        }
        return null;
    }

    private static int bindStack(long count) {
        return (int) Math.max(1, Math.min(64, count));
    }

    private static long units(long amount, long targetUnits, boolean roundUp) {
        if (targetUnits == 0) return 0;
        if (targetUnits == U) return amount;
        long original = U;
        if (original % targetUnits == 0) {
            original /= targetUnits;
            targetUnits = 1;
        } else if (targetUnits % original == 0) {
            targetUnits /= original;
            original = 1;
        }
        long product = Math.multiplyExact(amount, targetUnits);
        return Math.addExact(product / original, roundUp && product % original > 0 ? 1 : 0);
    }

    private static Result noRow(String reason) {
        return new Result(Status.NO_ROW, List.of(), 0, reason);
    }
}
