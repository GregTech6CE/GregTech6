package gregtech.content.multiblock;

import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.engine.multiblock.ControllerBinding;
import gregtech.engine.multiblock.ControllerDeclaration;
import gregtech.engine.multiblock.tracking.TrackedMultiblock;
import java.util.Objects;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** One immutable factory shared by placement, saved entity loading and detached structure previews. */
public final class MachineDefinition<S, E extends MachineBlockEntity> {
    @FunctionalInterface
    public interface Factory<S, E> {
        E create(BlockEntityType<?> type, BlockPos pos, BlockState state, S spec);
    }

    private final S spec;
    private final ResourceLocation entityId;
    private final Class<E> entityClass;
    private final Factory<S, E> factory;
    private final BlockEntityTicker<BlockEntity> ticker;

    @Nullable
    private final ControllerBinding<?> binding;

    private MachineDefinition(
            S spec,
            ResourceLocation entityId,
            Class<E> entityClass,
            Factory<S, E> factory,
            @Nullable ControllerBinding<?> binding) {
        this.spec = Objects.requireNonNull(spec);
        this.entityId = Objects.requireNonNull(entityId);
        this.entityClass = Objects.requireNonNull(entityClass);
        this.factory = Objects.requireNonNull(factory);
        this.binding = binding;
        ticker = (level, pos, state, entity) ->
                MachineBlockEntity.serverTick(level, pos, state, entityClass.cast(entity));
    }

    public static <S, E extends MachineBlockEntity> MachineDefinition<S, E> single(
            S spec, ResourceLocation entityId, Class<E> entityClass, Factory<S, E> factory) {
        return new MachineDefinition<>(spec, entityId, entityClass, factory, null);
    }

    public static <S, E extends MachineBlockEntity & TrackedMultiblock> MachineDefinition<S, E> multiblock(
            S spec, ControllerBinding<E> binding, Factory<S, E> factory) {
        return new MachineDefinition<>(spec, binding.entityType(), binding.controllerClass(), factory, binding);
    }

    public S spec() {
        return spec;
    }

    public ResourceLocation entityId() {
        return entityId;
    }

    public <B extends Block> ControllerDeclaration<B> declare(String namespace, String path, Supplier<B> block) {
        return binding == null
                ? ControllerDeclaration.single(namespace, path, block)
                : ControllerDeclaration.multiblock(namespace, path, block, binding);
    }

    public E create(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        if (type == null || !entityId.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type)) || !type.isValid(state))
            throw new IllegalStateException("Invalid machine type for " + state + "; expected " + entityId);
        E entity = entityClass.cast(factory.create(type, pos, state, spec));
        if (entity.getType() != type || (entity instanceof TrackedMultiblock) != (binding != null))
            throw new IllegalStateException("Factory differs from machine declaration: " + entityId);
        return finish(entity);
    }

    /** Block-defined variants read their immutable spec from state; placement uses this same registered factory. */
    public static <E extends MachineBlockEntity> BlockEntityType.BlockEntitySupplier<E> fixed(
            BlockEntityType.BlockEntitySupplier<E> factory) {
        return (pos, state) -> finish(factory.create(pos, state));
    }

    /** Controller loading already routes through the block factory via MultiblockRegistration. */
    public static <E extends MachineBlockEntity> E finish(E entity) {
        if (!entity.getType().isValid(entity.getBlockState()))
            throw new IllegalStateException("Invalid machine block: " + entity.getBlockState());
        entity.seal();
        return entity;
    }

    /** Passive variants omit this binding entirely. */
    public static <T extends BlockEntity> @Nullable BlockEntityTicker<T> serverTicker(
            Level level, BlockEntityType<T> actual, BlockEntityType<? extends MachineBlockEntity> expected) {
        if (level.isClientSide || actual != expected) return null;
        return (world, pos, state, entity) ->
                MachineBlockEntity.serverTick(world, pos, state, (MachineBlockEntity) entity);
    }

    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> serverTicker(Level level, BlockEntityType<T> actual) {
        if (level.isClientSide || !entityId.equals(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(actual))) return null;
        return ticker::tick;
    }
}
