package gregtech.content.blockentity.machine;

import gregtech.content.cover.PanelCoverHost;
import gregtech.content.world.GarbageData;
import gregtech.engine.fluid.FluidTankGT;
import gregtech.engine.fluid.GTFluidHandler;
import gregtech.engine.inventory.menu.RecipeMenuHost;
import gregtech.engine.machine.MachineInfo;
import gregtech.engine.machine.MachineInventory;
import gregtech.engine.machine.MachineToolSettings.Mode;
import gregtech.engine.multiblock.MultiblockToolTarget;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;

/** Shared recipe tools; only a basic machine can configure automatic transfers. */
final class RecipeTools {
    static final MachineInfo<Mode> MODE = MachineInfo.<Mode>builder()
            .line(mode -> Component.translatable(
                    mode.emptyOutputsOnly()
                            ? "message.gt6ce.machine.output_empty"
                            : "message.gt6ce.machine.output_space"))
            .line(mode -> Component.translatable(
                    mode.emptyInputsOnly() ? "message.gt6ce.machine.input_empty" : "message.gt6ce.machine.input_all"))
            .build();

    private RecipeTools() {}

    static boolean consumes(RecipePanels machine, ItemStack tool) {
        return PanelCoverHost.blockConsumesTool(machine, tool)
                || GTToolHelper.matchesTool(tool, GTToolType.CROWBAR)
                || GTToolHelper.isScrewdriver(tool)
                || machine instanceof BasicMachineBlockEntity && GTToolHelper.isMonkeyWrench(tool)
                || GTToolHelper.isSoftHammer(tool)
                || GTToolHelper.isMagnifyingGlass(tool)
                || GTToolHelper.matchesTool(tool, GTToolType.PLUNGER);
    }

    static <T extends MachineBlockEntity & RecipeMenuHost> InteractionResult use(
            T machine,
            MachineInventory inventory,
            Mode mode,
            Runnable reset,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        Level level = machine.getLevel();
        BlockPos pos = machine.getBlockPos();
        var held = player.getItemInHand(hand);
        GTToolType tool = null;
        for (var candidate : new GTToolType[] {
            GTToolType.SCREWDRIVER,
            GTToolType.MONKEY_WRENCH,
            GTToolType.SOFT_HAMMER,
            GTToolType.MAGNIFYING_GLASS,
            GTToolType.PLUNGER
        }) {
            if (GTToolHelper.matchesTool(held, candidate)) {
                tool = candidate;
                break;
            }
        }
        if (tool == null || level == null) return InteractionResult.PASS;
        if (tool == GTToolType.MONKEY_WRENCH && !(machine instanceof BasicMachineBlockEntity))
            return InteractionResult.PASS;
        if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos))
            return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        var messages = new ArrayList<Component>();
        long cost = 0;
        switch (tool) {
            case SCREWDRIVER -> {
                mode.cycle();
                MODE.emit(mode, messages::add);
                cost = 10000;
            }
            case MONKEY_WRENCH ->
                cost = ((BasicMachineBlockEntity) machine).configureTransfers(hit.getDirection(), messages);
            case SOFT_HAMMER -> {
                reset.run();
                messages.add(Component.translatable("message.gt6ce.machine.processing_reset"));
                cost = 10000;
            }
            case MAGNIFYING_GLASS -> {
                // Preserve multiblock inspection as well as the basic machine settings report.
                if (machine instanceof MultiblockToolTarget target)
                    target.useMultiblockTool(new UseOnContext(player, hand, hit), messages);
                else if (machine instanceof BasicMachineBlockEntity basic) basic.appendMachineInspection(messages);
                cost = 1;
            }
            case PLUNGER -> {
                long trashed = purgeTank(level, inventory.tanksOutput());
                if (trashed == 0) trashed = purgeTank(level, inventory.tanksInput());
                if (trashed == 0) return InteractionResult.PASS;
                cost = trashed;
            }
            default -> {
                return InteractionResult.PASS;
            }
        }
        for (var message : messages) player.displayClientMessage(message, false);
        if (cost > 0) {
            GTToolHelper.damageForToolClickReturn(
                    held,
                    cost,
                    player,
                    hand == InteractionHand.MAIN_HAND ? EquipmentSlot.MAINHAND : EquipmentSlot.OFFHAND);
            if (tool != GTToolType.MAGNIFYING_GLASS) {
                machine.inventoryChanged();
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.0F);
            }
        }
        return InteractionResult.CONSUME;
    }

    /** Original GT6 plunger: trash up to 1000 mB from the first non-empty output, then input tank. */
    private static long purgeTank(Level level, FluidTankGT[] tanks) {
        for (var tank : tanks) {
            var drained = tank.drain(1000, GTFluidHandler.FluidAction.EXECUTE);
            if (!drained.isEmpty()) {
                GarbageData.get(level).trash(drained);
                return drained.amount();
            }
        }
        return 0;
    }
}
