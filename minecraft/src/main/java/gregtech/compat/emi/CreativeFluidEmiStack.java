package gregtech.compat.emi;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import gregtech.bridge.stack.RegistryContext;
import gregtech.client.gui.FluidSlotPresentation;
import gregtech.engine.fluid.CreativeFluidTankData;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

/**
 * Pure public-API EMI fluid wrapper (zero Mixin): preserves native fluid identity, rendering,
 * recipe lookup, and GT6 native fluid detail tooltips, while cheat-mode clicks return a
 * pre-filled {@code gt6ce:creative_fluid_tank}.
 */
final class CreativeFluidEmiStack extends EmiBridge.WrappedFluidEmiStack {
    private final EmiStack fluid;

    CreativeFluidEmiStack(EmiStack fluid) {
        this.fluid = fluid;
        amount = fluid.getAmount();
        chance = fluid.getChance();
    }

    @Override
    public EmiStack copy() {
        var copy = new CreativeFluidEmiStack(fluid.copy());
        copy.amount = amount;
        copy.chance = chance;
        copy.comparison = comparison;
        copy.setRemainder(getRemainder().copy());
        return copy;
    }

    @Override
    public boolean isEmpty() {
        return fluid.isEmpty();
    }

    @Override
    protected EmiStack wrappedFluid() {
        return fluid;
    }

    @Override
    public Object getKey() {
        return fluid.getKey();
    }

    @Override
    public ResourceLocation getId() {
        return fluid.getId();
    }

    @Override
    public Component getName() {
        return fluid.getName();
    }

    @Override
    public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
        fluid.render(graphics, x, y, delta, flags);
    }

    @Override
    public ItemStack getItemStack() {
        if (!EmiApi.isCheatMode() || fluid.isEmpty() || !(fluid.getKey() instanceof Fluid key) || key == Fluids.EMPTY) {
            return ItemStack.EMPTY;
        }
        var stack = EmiBridge.toFluidAmount(key, CreativeFluidTankData.CANONICAL_AMOUNT, fluid);
        return CreativeFluidTankData.createStack(stack, RegistryContext.current());
    }

    @Override
    public List<Component> getTooltipText() {
        if (fluid.isEmpty() || !(fluid.getKey() instanceof Fluid type) || type == Fluids.EMPTY) {
            return fluid.getTooltipText();
        }
        var stack = EmiBridge.toFluidAmount(type, 1, fluid);
        return FluidSlotPresentation.viewerTooltip(stack, amount);
    }

    @Override
    public List<ClientTooltipComponent> getTooltip() {
        var lines = new ArrayList<ClientTooltipComponent>();
        for (Component line : getTooltipText()) {
            lines.add(ClientTooltipComponent.create(line.getVisualOrderText()));
        }
        if (EmiApi.isCheatMode()) {
            lines.add(ClientTooltipComponent.create(Component.translatable("gt6ce.creative_fluid_tank.emi_cheat_hint")
                    .withStyle(ChatFormatting.AQUA)
                    .getVisualOrderText()));
        }
        return lines;
    }

    /** Bookmarks persist only the wrapped native fluid stack, never the creative tank item. */
    static final class Serializer implements EmiIngredientSerializer<CreativeFluidEmiStack> {
        @Override
        public String getType() {
            return "gt6ce:creative_fluid";
        }

        @Override
        public JsonElement serialize(CreativeFluidEmiStack stack) {
            var json = new JsonObject();
            json.addProperty("type", getType());
            var value = stack.fluid.copy().setAmount(stack.getAmount()).setChance(stack.getChance());
            value.setRemainder(stack.getRemainder());
            json.add("fluid", EmiIngredientSerializer.getSerialized(value));
            return json;
        }

        @Override
        public EmiStack deserialize(JsonElement element) {
            if (!element.isJsonObject()) return EmiStack.EMPTY;
            var json = element.getAsJsonObject();
            if (!json.has("fluid")) return EmiStack.EMPTY;
            var deserialized = EmiIngredientSerializer.getDeserialized(json.get("fluid"));
            if (!(deserialized instanceof EmiStack value) || value.isEmpty() || !(value.getKey() instanceof Fluid)) {
                return EmiStack.EMPTY;
            }
            var result = new CreativeFluidEmiStack(value);
            result.setRemainder(value.getRemainder());
            return result;
        }
    }
}
