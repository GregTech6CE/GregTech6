package gregtech.content.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;

import javax.annotation.Nullable;

/**
 * Cross-version adapter for {@code canSustainPlant} and plant-block predicates across
 * 1.20.1 Forge ({@code IPlantable} / {@code PlantType}) and 1.21.1 NeoForge ({@code BlockState} / {@code TriState}).
 */
public final class PlantSustain {

    public enum Result {
        ALLOW,
        DENY,
        DEFAULT
    }

    public enum LegacyType {
        PLAINS,
        BEACH,
        WATER,
        DESERT,
        OTHER
    }

    public record Query(BlockState plantState, Block plantBlock, @Nullable LegacyType legacyType) {
        public boolean hasLegacyType() {
            return legacyType != null;
        }

        public boolean isLegacyType(LegacyType type) {
            return legacyType == type;
        }
    }

    private PlantSustain() {}

    /** True for vanilla {@link BushBlock}, plus Forge {@code IPlantable} on 1.20.1. */
    public static boolean isVanillaOrLoaderPlant(Block block) {
//? if >=1.21.1 {
        /*return block instanceof BushBlock;
*///?} else {
        return block instanceof BushBlock || block instanceof net.minecraftforge.common.IPlantable;
//?}
    }

//? if >=1.21.1 {
    /*static Query query(BlockState plantState) {
        return new Query(plantState, plantState.getBlock(), null);
    }

    static net.neoforged.neoforge.common.util.TriState toTriState(Result result) {
        return switch (result) {
            case ALLOW -> net.neoforged.neoforge.common.util.TriState.TRUE;
            case DENY -> net.neoforged.neoforge.common.util.TriState.FALSE;
            case DEFAULT -> net.neoforged.neoforge.common.util.TriState.DEFAULT;
        };
    }
*///?} else {
    static Query query(BlockGetter level, BlockPos soilPos, Direction facing,
            net.minecraftforge.common.IPlantable plant) {
        BlockPos plantPos = soilPos.relative(facing);
        BlockState plantState = plant.getPlant(level, plantPos);
        Block plantBlock = plant instanceof Block block ? block : plantState.getBlock();
        net.minecraftforge.common.PlantType type = plant.getPlantType(level, plantPos);
        LegacyType legacy;
        if (type == net.minecraftforge.common.PlantType.PLAINS) {
            legacy = LegacyType.PLAINS;
        } else if (type == net.minecraftforge.common.PlantType.BEACH) {
            legacy = LegacyType.BEACH;
        } else if (type == net.minecraftforge.common.PlantType.WATER) {
            legacy = LegacyType.WATER;
        } else if (type == net.minecraftforge.common.PlantType.DESERT) {
            legacy = LegacyType.DESERT;
        } else {
            legacy = LegacyType.OTHER;
        }
        return new Query(plantState, plantBlock, legacy);
    }
//?}
}
