package gregtech.engine.inventory.menu;

import gregtech.bridge.fluid.FluidCompat;
import gregtech.bridge.platform.Mc;
import gregtech.engine.inventory.GTItemHandlerModifiable;
import gregtech.engine.machine.RecipeDisplay;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import org.jetbrains.annotations.Nullable;

/** Live slots for the server menu, distinct from automation ports and inspection snapshots. */
public interface RecipeMenuHost extends MenuProvider, RecipeDisplay {
    GTItemHandlerModifiable inventory();

    @Nullable
    GTItemHandlerModifiable potionInput();

    @Nullable
    default GTItemHandlerModifiable autocraftingProgram() {
        return null;
    }

    void inventoryChanged();

    double getProgressFraction();

    @Override
    default Component getDisplayName() {
        return Component.translatable("block." + spec().namespace() + "." + spec().id());
    }

    /** Direct clicks, spectators and validated part clicks must send the same opening payload. */
    default void openRecipeMenu(ServerPlayer player) {
        Mc.openMenu(player, this, buf -> {
            buf.writeUtf(spec().machineName());
            var map = spec().recipeMap();
            for (int tank = 0; tank < map.fluidInputTanks + map.fluidOutputTanks; tank++) {
                var fluid = getFluidInTank(tank);
                FluidCompat.writeFluid(buf, fluid);
                buf.writeVarLong(fluid.amount());
                buf.writeVarLong(fluidDisplayCapacity(tank));
            }
        });
    }
}
