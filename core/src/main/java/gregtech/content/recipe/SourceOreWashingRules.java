package gregtech.content.recipe;

import gregtech.content.data.MaterialPrefix;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;

/** GT6 Sluice, Bath, Mercury/Persulfate/Firestone and Petrotheum ore washing rules. */
public final class SourceOreWashingRules {
    private SourceOreWashingRules() {}

    public static final int SLUICE_POWER = 16, BATH_POWER = 0, STEAM_PER_WATER = 160;
    public static final boolean WATER_OPTIMIZE = true,
            BATH_OPTIMIZE = true,
            REAGENT_BATH_OPTIMIZE = true,
            PETROTHEUM_OPTIMIZE = false;
    public static final List<Long> SLUICE_CHANCES = List.of(10000L, 300L, 300L, 300L, 300L, 300L, 300L, 300L, 300L);
    public static final List<Long> PETROTHEUM_CHANCES = List.of(10000L, 5000L, 10000L);
    public static final List<Integer> WHOLE_BATH_BYPRODUCT_COUNTS = List.of(2, 2, 2, 2, 1);
    public static final List<Integer> TINY_BATH_BYPRODUCT_COUNTS = List.of(1);

    public enum Size {
        WHOLE(MaterialPrefix.crushed, MaterialPrefix.crushedPurified, MaterialPrefix.dust, 9, 900, 144, 45, 144),
        TINY(
                MaterialPrefix.crushedTiny,
                MaterialPrefix.crushedPurifiedTiny,
                MaterialPrefix.dustTiny,
                1,
                100,
                16,
                5,
                16);
        private final MaterialPrefix input, purified, sand;
        private final int byproductCount, waterMb, mercuryMb, petrotheumMb, ticks;

        Size(
                MaterialPrefix input,
                MaterialPrefix purified,
                MaterialPrefix sand,
                int byproductCount,
                int waterMb,
                int mercuryMb,
                int petrotheumMb,
                int ticks) {
            this.input = input;
            this.purified = purified;
            this.sand = sand;
            this.byproductCount = byproductCount;
            this.waterMb = waterMb;
            this.mercuryMb = mercuryMb;
            this.petrotheumMb = petrotheumMb;
            this.ticks = ticks;
        }

        public MaterialPrefix input() {
            return input;
        }

        public MaterialPrefix purified() {
            return purified;
        }

        public MaterialPrefix sand() {
            return sand;
        }

        public int byproductCount() {
            return byproductCount;
        }

        public int waterMb() {
            return waterMb;
        }

        public int mercuryMb() {
            return mercuryMb;
        }

        public int petrotheumMb() {
            return petrotheumMb;
        }

        public int ticks() {
            return ticks;
        }

        public int steamMb() {
            return waterMb * STEAM_PER_WATER;
        }
    }

    public record BathShape(
            MaterialPrefix input, int inputCount, MaterialPrefix reagent, int reagentCount, Size outputSize) {}

    private static final List<BathShape> BATH_SHAPES = List.of(
            new BathShape(MaterialPrefix.crushed, 1, MaterialPrefix.dust, 1, Size.WHOLE),
            new BathShape(MaterialPrefix.crushedTiny, 9, MaterialPrefix.dust, 1, Size.WHOLE),
            new BathShape(MaterialPrefix.crushed, 1, MaterialPrefix.dustTiny, 9, Size.WHOLE),
            new BathShape(MaterialPrefix.crushedTiny, 1, MaterialPrefix.dustTiny, 1, Size.TINY));

    public static List<BathShape> bathShapes() {
        return BATH_SHAPES;
    }

    public record DustForm(MaterialPrefix prefix, int count) {}

    private static final List<DustForm> WHOLE_SAND_FORMS = List.of(
            new DustForm(MaterialPrefix.dust, 1), new DustForm(MaterialPrefix.dustSmall, 4),
            new DustForm(MaterialPrefix.dustTiny, 9), new DustForm(MaterialPrefix.dustDiv72, 64));
    private static final List<DustForm> TINY_SAND_FORMS =
            List.of(new DustForm(MaterialPrefix.dustTiny, 1), new DustForm(MaterialPrefix.dustDiv72, 8));

    public static List<DustForm> sandForms(Size size) {
        Objects.requireNonNull(size);
        return size == Size.WHOLE ? WHOLE_SAND_FORMS : TINY_SAND_FORMS;
    }

    public static boolean oresEligible(
            boolean valid, boolean antimatter, boolean bedrock, boolean hasDust, boolean hasWhole, boolean hasTiny) {
        return valid && !antimatter && !bedrock && hasDust && hasWhole && hasTiny;
    }

    public static boolean petroEligible(boolean valid, boolean antimatter, boolean hasInput) {
        return valid && !antimatter && hasInput;
    }

    /** Direct same-count fallback: crushedPurified -> crushedCentrifuged -> dust (or tiny equivalents). */
    public static MaterialPrefix purifiedPrefix(Size size, Predicate<MaterialPrefix> hasForm) {
        Objects.requireNonNull(size);
        Objects.requireNonNull(hasForm);
        List<MaterialPrefix> order = size == Size.WHOLE
                ? List.of(MaterialPrefix.crushedPurified, MaterialPrefix.crushedCentrifuged, MaterialPrefix.dust)
                : List.of(
                        MaterialPrefix.crushedPurifiedTiny,
                        MaterialPrefix.crushedCentrifugedTiny,
                        MaterialPrefix.dustTiny);
        for (MaterialPrefix prefix : order) {
            if (hasForm.test(prefix)) return prefix;
        }
        return null;
    }

    /** Walk ordered byproducts then self; return first candidate carrying the wash flag and tiny form. */
    public static <M> M selectByproduct(M self, List<M> ordered, Predicate<M> hasTag, Predicate<M> hasTiny) {
        Objects.requireNonNull(self);
        Objects.requireNonNull(ordered);
        Objects.requireNonNull(hasTag);
        Objects.requireNonNull(hasTiny);
        var candidates = new ArrayList<M>(ordered.size() + 1);
        candidates.addAll(ordered);
        candidates.add(self);
        for (M candidate : candidates) {
            if (hasTag.test(candidate) && hasTiny.test(candidate)) return candidate;
        }
        return null;
    }

    /** Water alone uses the first eight positions, padding with self and retaining duplicates. */
    public static <M> List<M> waterByproducts(M self, List<M> ordered) {
        Objects.requireNonNull(self);
        Objects.requireNonNull(ordered);
        var result = new ArrayList<M>(8);
        for (int index = 0; index < 8; index++) result.add(index < ordered.size() ? ordered.get(index) : self);
        return List.copyOf(result);
    }
}
