package gregtech.content.recipe;

import gregtech.api.material.GTValues;
import gregtech.content.data.MaterialPrefix;
import java.math.BigInteger;
import java.util.List;
import java.util.Objects;

/** GT6 Shredder handlers for the six crushed ore prefixes. */
public final class SourceOreShreddingRules {
    private SourceOreShreddingRules() {}

    public static final int POWER = 16;
    public static final boolean OPTIMIZE = false;

    public record Shape(MaterialPrefix input, List<MaterialPrefix> outputs) {
        public Shape {
            Objects.requireNonNull(input);
            outputs = List.copyOf(outputs);
            if (outputs.isEmpty()) throw new IllegalArgumentException("Shredding requires output slots");
        }

        public int inputCount() {
            return 1;
        }

        public int outputCount() {
            return 1;
        }
    }

    private static final List<Shape> SHAPES = List.of(
            new Shape(
                    MaterialPrefix.crushed,
                    List.of(MaterialPrefix.dust, MaterialPrefix.dustTiny, MaterialPrefix.dustDiv72)),
            new Shape(MaterialPrefix.crushedPurified, List.of(MaterialPrefix.dust, MaterialPrefix.dustSmall)),
            new Shape(
                    MaterialPrefix.crushedCentrifuged,
                    List.of(
                            MaterialPrefix.dust,
                            MaterialPrefix.dustSmall,
                            MaterialPrefix.dustTiny,
                            MaterialPrefix.dustDiv72)),
            new Shape(MaterialPrefix.crushedTiny, List.of(MaterialPrefix.dustTiny, MaterialPrefix.dustDiv72)),
            new Shape(
                    MaterialPrefix.crushedPurifiedTiny,
                    List.of(MaterialPrefix.dustTiny, MaterialPrefix.dustDiv72, MaterialPrefix.dustDiv72)),
            new Shape(
                    MaterialPrefix.crushedCentrifugedTiny,
                    List.of(
                            MaterialPrefix.dustTiny,
                            MaterialPrefix.dustDiv72,
                            MaterialPrefix.dustDiv72,
                            MaterialPrefix.dustDiv72)));

    public static List<Shape> shapes() {
        return SHAPES;
    }

    public static Shape shape(MaterialPrefix input) {
        for (Shape shape : SHAPES) if (shape.input() == input) return shape;
        return null;
    }

    /** MORTAR and quality both belong to the original input material, never the output target. */
    public static long duration(Shape shape, boolean mortar, int inputQuality) {
        Objects.requireNonNull(shape);
        long outputUnits = 0;
        for (MaterialPrefix output : shape.outputs())
            outputUnits = Math.addExact(outputUnits, output.getMaterialWeight());
        return duration(shape.input().getMaterialWeight(), outputUnits, mortar ? 16 : 256, inputQuality);
    }

    public static long duration(long inputUnits, long outputUnits, long multiplier, int inputQuality) {
        if (inputUnits < 0 || outputUnits < 0 || multiplier < 0)
            throw new IllegalArgumentException("Negative handler units or multiplier");
        BigInteger numerator = BigInteger.valueOf(Math.max(inputUnits, outputUnits))
                .multiply(BigInteger.valueOf(multiplier))
                .multiply(BigInteger.valueOf((long) inputQuality + 1));
        if (numerator.signum() <= 0) return 1;
        BigInteger unit = BigInteger.valueOf(GTValues.U);
        return numerator
                .add(unit)
                .subtract(BigInteger.ONE)
                .divide(unit)
                .max(BigInteger.ONE)
                .longValueExact();
    }
}
