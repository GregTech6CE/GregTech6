package gregtech.bridge.platform;

import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.function.Function;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/**
 * Bridges 1.20.1 {@code Codec} vs 1.21.1 {@code MapCodec} return types for
 * {@link StructureType} and {@link StructurePlacementType} factories.
 */
public final class WorldgenCodecs {
    private WorldgenCodecs() {}

    public static <S extends Structure> StructureType<S> simpleStructureType(
            Function<Structure.StructureSettings, S> factory) {
//? if >=1.21.1 {
        /*MapCodec<S> codec = Structure.simpleCodec(factory);
        return () -> codec;
*///?} else {
        com.mojang.serialization.Codec<S> codec = Structure.simpleCodec(factory);
        return () -> codec;
//?}
    }

    public static <P extends StructurePlacement> StructurePlacementType<P> validatedPlacementType(
            MapCodec<P> baseCodec, Function<P, DataResult<P>> validator) {
//? if >=1.21.1 {
        /*MapCodec<P> codec = baseCodec.validate(validator);
        return () -> codec;
*///?} else {
        com.mojang.serialization.Codec<P> codec =
                net.minecraft.util.ExtraCodecs.validate(baseCodec, validator).codec();
        return () -> codec;
//?}
    }
}
