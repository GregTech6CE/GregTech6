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
        entity.seal();
        return entity;
    }

    public <T extends BlockEntity> BlockEntityTicker<T> serverTicker() {
        return ticker::tick;
    }
}
