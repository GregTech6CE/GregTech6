package gregtech.compat.jade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import gregtech.api.energy.EnergyType;
import gregtech.api.material.GTMaterial;
import gregtech.content.blockentity.machine.BasicMachineBlockEntity;
import gregtech.content.blockentity.machine.FusionReactorControllerBlockEntity;
import gregtech.content.blockentity.machine.MachineBlockEntity;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.multiblock.MachineDefinition;
import gregtech.content.recipe.RecipeMapSpec;
import gregtech.engine.energy.FaceConfig;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.machine.BasicMachineParameters;
import gregtech.engine.machine.BasicMachineSpec;
import gregtech.engine.machine.MachineControllerKind;
import gregtech.engine.machine.MachineInspection;
import gregtech.engine.machine.RecipeProcessor;
import gregtech.engine.recipe.RecipeMap;
import gregtech.testjunit.VanillaTestBootstrap;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IWailaCommonRegistration;

class BasicMachineJadeProviderTest {
    private static BlockEntityType<?> hostType;
    private static BlockState hostState;
    private static RecipeMap testMap;
    private static BasicMachineSpec testSpec;

    @BeforeAll
    static void bootstrapRegistries() {
        VanillaTestBootstrap.ensureBootstrapped();
        hostType = BlockEntityType.FURNACE;
        hostState = Blocks.FURNACE.defaultBlockState();
        testMap = new RecipeMap(
                RecipeMapSpec.builder("gt.test.basic_machine_jade_provider", "Basic Machine Jade Test", "test")
                        .build());
        testSpec = new BasicMachineSpec(
                "test_machine",
                "gt6ce",
                "test_machine",
                new BasicMachineSpec.Casing(new GTMaterial(1, "Steel", "Steel", 0x808080), 2.0F, 6.0F),
                testMap,
                new BasicMachineSpec.Energy(
                        EnergyType.EU, 1, 32L, 0L, new BasicMachineSpec.InputRange(16L, 64L, false)),
                new BasicMachineSpec.Processing(1, 10_000, false, false, false, false, 0, false, false),
                new BasicMachineSpec.Layout(
                        MachineControllerKind.BASIC,
                        FaceConfig.NO_ENERGY,
                        List.of(),
                        BasicMachineParameters.IoPorts.NONE,
                        List.of(),
                        false,
                        false),
                null);
    }

    @AfterAll
    static void cleanupRecipeMap() {
        RecipeMap.unregister(testMap);
    }

    @Test
    void serverRegistrationCoversRecipeHostsAndPortsButNotUnrelatedEntities() {
        var registeredTargets = new ArrayList<Class<?>>();
        var registration = (IWailaCommonRegistration) Proxy.newProxyInstance(
                IWailaCommonRegistration.class.getClassLoader(),
                new Class<?>[] {IWailaCommonRegistration.class},
                (proxy, method, args) -> {
                    if ("registerBlockDataProvider".equals(method.getName())
                            && args[0] == BasicMachineJadeProvider.INSTANCE) {
                        registeredTargets.add((Class<?>) args[1]);
                    }
                    return null;
                });

        new GTJadePlugin().register(registration);

        assertEquals(List.of(MachineBlockEntity.class), registeredTargets);
        Class<?> base = registeredTargets.get(0);
        assertTrue(base.isAssignableFrom(BasicMachineBlockEntity.class));
        assertTrue(base.isAssignableFrom(FusionReactorControllerBlockEntity.class));
        assertTrue(base.isAssignableFrom(MultiblockPortBlockEntity.class));
        assertFalse(base.isAssignableFrom(ChestBlockEntity.class));
        assertFalse(base.isAssignableFrom(FurnaceBlockEntity.class));
        assertFalse(base.isInstance(new ForeignInspectionBlockEntity(testSpec)));
    }

    @Test
    void inspectionIsOptInAndADirectProviderNeedsNeitherMenuNorControls() {
        var ordinary = new OrdinaryBlockEntity();
        var tag = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, blockAccessor(ordinary));
        assertTrue(tag.isEmpty());

        var entity = new DirectInspectionMachine(
                testSpec,
                new MachineInspection.Status(true, false, 21, 98),
                new MachineInspection.Items(2, List.of(), List.of(), List.of()));
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, blockAccessor(entity));

        var data = tag.getCompound(BasicMachineJadeProvider.DATA_KEY);
        assertEquals("EU", data.getString("unit"));
        assertEquals(21, data.getLong("progress"));
        assertEquals(98, data.getLong("work"));
        assertEquals(2, data.getInt("slots"));
        assertEquals(0, data.getInt("occupied"));
        assertTrue(data.getList("inputFluids", 10).isEmpty());
        assertTrue(data.getList("outputFluids", 10).isEmpty());
    }

    @Test
    void fusionAndItsBoundPartPublishTheSameSnapshotThroughTheInspectionSlot() {
        var controller = MachineDefinition.finish(
                new FusionReactorControllerBlockEntity(hostType, BlockPos.ZERO, hostState, testSpec));
        assertFalse(MachineInspection.class.isInstance(controller));

        var level = mock(ServerLevel.class);
        var server = mock(MinecraftServer.class);
        when(level.getServer()).thenReturn(server);
        when(server.isSameThread()).thenReturn(true);
        when(level.hasChunkAt(BlockPos.ZERO)).thenReturn(true);
        when(level.getBlockEntity(BlockPos.ZERO)).thenReturn(controller);
        controller.setLevel(level);

        var tag = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(tag, blockAccessor(controller));
        var data = tag.getCompound(BasicMachineJadeProvider.DATA_KEY);
        assertEquals("EU", data.getString("unit"));
        assertTrue(data.getBoolean("timed"));
        assertTrue(data.getBoolean("enabled"));

        var part = new BoundPort(controller);
        var viaPart = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(viaPart, blockAccessor(part));
        assertEquals(tag, viaPart);
        assertEquals(1, part.sensorTargetQueries);

        var unbound = new BoundPort(null);
        var unboundTag = new CompoundTag();
        BasicMachineJadeProvider.INSTANCE.appendServerData(unboundTag, blockAccessor(unbound));
        assertTrue(unboundTag.isEmpty());
        assertEquals(1, unbound.sensorTargetQueries);
    }

    private static BlockAccessor blockAccessor(BlockEntity entity) {
        return (BlockAccessor) Proxy.newProxyInstance(
                BlockAccessor.class.getClassLoader(),
                new Class<?>[] {BlockAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlockEntity" -> entity;
                    default -> throw new UnsupportedOperationException("Unexpected BlockAccessor call: " + method);
                });
    }

    private static final class OrdinaryBlockEntity extends BlockEntity {
        OrdinaryBlockEntity() {
            super(hostType, BlockPos.ZERO, hostState);
        }
    }

    private static final class BoundPort extends MultiblockPortBlockEntity {
        private final @Nullable BlockEntity target;
        int sensorTargetQueries;

        BoundPort(@Nullable BlockEntity target) {
            super(hostType, BlockPos.ZERO, hostState);
            this.target = target;
        }

        @Override
        public @Nullable BlockEntity sensorTarget() {
            sensorTargetQueries++;
            return target;
        }
    }

    private static final class ForeignInspectionBlockEntity extends BlockEntity implements MachineInspection {
        private final BasicMachineSpec spec;

        ForeignInspectionBlockEntity(BasicMachineSpec spec) {
            super(hostType, BlockPos.ZERO, hostState);
            this.spec = spec;
        }

        @Override
        public BasicMachineSpec spec() {
            return spec;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return FluidAmount.EMPTY;
        }

        @Override
        public long fluidDisplayCapacity(int tank) {
            return 0L;
        }

        @Override
        public Status inspectionStatus() {
            return new Status(false, false, 0L, 0L);
        }

        @Override
        public Items inspectionItems() {
            return new Items(0, List.of(), List.of(), List.of());
        }

        @Override
        public double averageEnergyInput() {
            return 0.0D;
        }

        @Override
        public boolean isEnergyOverloaded() {
            return false;
        }

        @Override
        public boolean isEnergyInsufficient() {
            return false;
        }

        @Override
        public long minimumEnergy() {
            return 0L;
        }

        @Override
        public int parallelCount() {
            return 0;
        }

        @Override
        public @Nullable RecipeProcessor.RecipeDetails recipeDetails() {
            return null;
        }

        @Override
        public List<ItemStack> inspectionPendingItems() {
            return List.of();
        }

        @Override
        public List<FluidAmount> inspectionPendingFluids() {
            return List.of();
        }

        @Override
        public int inspectionPendingItemCount() {
            return 0;
        }
    }

    private static final class DirectInspectionMachine extends MachineBlockEntity implements MachineInspection {
        private final BasicMachineSpec spec;
        private final Status status;
        private final Items items;

        DirectInspectionMachine(BasicMachineSpec spec, Status status, Items items) {
            super(hostType, BlockPos.ZERO, hostState, StateFormat.FLAT_LOCAL);
            this.spec = spec;
            this.status = status;
            this.items = items;
        }

        @Override
        public BasicMachineSpec spec() {
            return spec;
        }

        @Override
        public FluidAmount getFluidInTank(int tank) {
            return FluidAmount.EMPTY;
        }

        @Override
        public long fluidDisplayCapacity(int tank) {
            return 0L;
        }

        @Override
        public Status inspectionStatus() {
            return status;
        }

        @Override
        public Items inspectionItems() {
            return items;
        }

        @Override
        public double averageEnergyInput() {
            return 0.0D;
        }

        @Override
        public boolean isEnergyOverloaded() {
            return false;
        }

        @Override
        public boolean isEnergyInsufficient() {
            return false;
        }

        @Override
        public long minimumEnergy() {
            return 0L;
        }

        @Override
        public int parallelCount() {
            return 0;
        }

        @Override
        public @Nullable RecipeProcessor.RecipeDetails recipeDetails() {
            return null;
        }

        @Override
        public List<ItemStack> inspectionPendingItems() {
            return List.of();
        }

        @Override
        public List<FluidAmount> inspectionPendingFluids() {
            return List.of();
        }

        @Override
        public int inspectionPendingItemCount() {
            return 0;
        }
    }
}
