package gregtech.bridge.registry;

import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;
//? if >=1.21.1 {
/*import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
*///?} else {
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
//?}

/** Loader-neutral thin base class over {@code ForgeFlowingFluid} / {@code BaseFlowingFluid}. */
public final class GTFlowingFluid {
    private GTFlowingFluid() {}

    public static final class Properties {
//? if >=1.21.1 {
        /*private final BaseFlowingFluid.Properties delegate;

        private Properties(BaseFlowingFluid.Properties delegate) {
            this.delegate = delegate;
        }

        public static Properties of(
                Supplier<? extends FluidType> type,
                Supplier<? extends Fluid> still,
                Supplier<? extends Fluid> flowing) {
            return new Properties(new BaseFlowingFluid.Properties(type, still, flowing));
        }

        public Properties block(Supplier<? extends LiquidBlock> block) {
            delegate.block(block);
            return this;
        }

        private BaseFlowingFluid.Properties unwrap() {
            return delegate;
        }
*///?} else {
        private final ForgeFlowingFluid.Properties delegate;

        private Properties(ForgeFlowingFluid.Properties delegate) {
            this.delegate = delegate;
        }

        public static Properties of(
                Supplier<? extends FluidType> type,
                Supplier<? extends Fluid> still,
                Supplier<? extends Fluid> flowing) {
            return new Properties(new ForgeFlowingFluid.Properties(type, still, flowing));
        }

        public Properties block(Supplier<? extends LiquidBlock> block) {
            delegate.block(block);
            return this;
        }

        private ForgeFlowingFluid.Properties unwrap() {
            return delegate;
        }
//?}

        public static Properties of(
                FluidTypeBridge.RegisteredType type,
                Supplier<? extends Fluid> still,
                Supplier<? extends Fluid> flowing) {
            return of(type.entry(), still, flowing);
        }
    }

    public static FlowingFluid plainSource(Properties properties) {
//? if >=1.21.1 {
        /*return new BaseFlowingFluid.Source(properties.unwrap());
*///?} else {
        return new ForgeFlowingFluid.Source(properties.unwrap());
//?}
    }

    public static FlowingFluid plainFlowing(Properties properties) {
//? if >=1.21.1 {
        /*return new BaseFlowingFluid.Flowing(properties.unwrap());
*///?} else {
        return new ForgeFlowingFluid.Flowing(properties.unwrap());
//?}
    }

//? if >=1.21.1 {
    /*public abstract static class Source extends BaseFlowingFluid.Source {
*///?} else {
    public abstract static class Source extends ForgeFlowingFluid.Source {
//?}
        protected Source(GTFlowingFluid.Properties properties) {
            super(properties.unwrap());
        }

        public boolean canSpreadToBlock(
                BlockGetter level,
                BlockPos pos,
                BlockState state,
                Direction direction,
                BlockPos targetPos,
                BlockState targetState,
                FluidState targetFluid,
                Fluid fluid) {
            return canSpreadTo(level, pos, state, direction, targetPos, targetState, targetFluid, fluid);
        }
    }

//? if >=1.21.1 {
    /*public abstract static class Flowing extends BaseFlowingFluid.Flowing {
*///?} else {
    public abstract static class Flowing extends ForgeFlowingFluid.Flowing {
//?}
        protected Flowing(GTFlowingFluid.Properties properties) {
            super(properties.unwrap());
        }

        public boolean canSpreadToBlock(
                BlockGetter level,
                BlockPos pos,
                BlockState state,
                Direction direction,
                BlockPos targetPos,
                BlockState targetState,
                FluidState targetFluid,
                Fluid fluid) {
            return canSpreadTo(level, pos, state, direction, targetPos, targetState, targetFluid, fluid);
        }
    }
}
