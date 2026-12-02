package gregtech.gametest;

import gregtech.content.blockentity.machine.BehaviorMachineBlockEntity;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.AABB;
//? if >=1.21.1 {
/*import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.registries.RegisterEvent;
*///?} else {
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod.EventBusSubscriber;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.RegisterEvent;
//?}

@GameTestHolder("gt6ce")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "gt6ce", bus = EventBusSubscriber.Bus.MOD)
public final class MachineRemovalLifecycleTests {
    private static final ResourceLocation REPLACING_BLOCK =
            ResourceLocation.fromNamespaceAndPath("gt6ce", "test_replacing_removal");

    private MachineRemovalLifecycleTests() {}

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        event.register(Registries.BLOCK, REPLACING_BLOCK, NativeRemovalBlock::new);
    }

    private static final class NativeRemovalBlock extends Block {
        NativeRemovalBlock() {
            super(Properties.of().strength(1));
        }

        @Override
        public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
                boolean willHarvest, FluidState fluid) {
            if (!level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState())) return false;
            if (!willHarvest && !player.isCreative())
                Block.dropResources(state, level, pos, null, player, ItemStack.EMPTY);
            return true;
        }

        @Override
        public List<ItemStack> getDrops(BlockState state, LootParams.Builder loot) {
            return List.of(new ItemStack(Items.QUARTZ));
        }
    }

    @GameTest(template = "test_empty", timeoutTicks = 40)
    public static void originalBlockPublishingAfterReplacementHasOneDrop(GameTestHelper helper) {
        var level = helper.getLevel();
        var origin = helper.absolutePos(new BlockPos(2, 1, 2));
        var machineBlock = BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("gt6ce_api_test", "ports_api_test"));
        level.setBlockAndUpdate(origin, machineBlock.defaultBlockState());
        var machine = (BehaviorMachineBlockEntity) level.getBlockEntity(origin);
        var behavior = (StructureApiTestAddon.PortsBehavior) machine.behavior();
        var target = origin.east();
        var block = BuiltInRegistries.BLOCK.get(REPLACING_BLOCK);
        helper.assertTrue(block instanceof NativeRemovalBlock, "The removal fixture is registered");
        level.setBlockAndUpdate(target, block.defaultBlockState());
        var removed = new AtomicReference<Boolean>();
        behavior.worldAction = world -> removed.set(world.breakBlock(target));
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(removed.get() != null, "Waiting for the machine removal"))
                .thenExecute(() -> {
                    var inventory = machine.inventory();
                    int stored = 0;
                    for (int i = 0; i < inventory.getSlots(); i++) {
                        var stack = inventory.getStackInSlot(i);
                        if (stack.is(Items.QUARTZ)) stored += stack.getCount();
                    }
                    int ground = level.getEntitiesOfClass(ItemEntity.class, new AABB(target).inflate(1),
                            item -> item.getItem().is(Items.QUARTZ)).stream()
                            .mapToInt(item -> item.getItem().getCount()).sum();
                    helper.assertTrue(removed.get() && level.getBlockState(target).is(Blocks.STONE),
                            "The replacement stone remains at the target");
                    helper.assertTrue(stored == 1 && ground == 0,
                            "One removal yields one quartz in the machine, got machine=" + stored + ", ground=" + ground);
                })
                .thenSucceed();
    }
}
