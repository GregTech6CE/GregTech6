package gregtech.client.gui;

import gregtech.bridge.client.ClientFluidVisuals;
import gregtech.content.data.RegisteredFluids;
import gregtech.content.registry.GTFluidType;
import gregtech.content.registry.GTFluids;
import gregtech.engine.fluid.CreativeFluidTankData;
import gregtech.engine.fluid.FluidAmount;
import gregtech.engine.inventory.menu.CreativeFluidTankMenu;
import gregtech.network.PacketSetCreativeTankFluid;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.InventoryMenu;

/** Configuration GUI for {@code gt6ce:creative_fluid_tank} with JEI/EMI ghost fluid drop support. */
public final class CreativeFluidTankScreen extends MachineContainerScreen<CreativeFluidTankMenu>
        implements FluidRecipeScreen {
    private static final int FLUID_SLOT_X = 80;
    private static final int FLUID_SLOT_Y = 26;
    private static final int FLUID_SLOT_SIZE = 16;

    private Button clearButton;

    public CreativeFluidTankScreen(CreativeFluidTankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 166;
        this.inventoryLabelY = 72;
    }

    @Override
    protected void init() {
        super.init();
        clearButton = addRenderableWidget(Button.builder(
                        Component.translatable("gui.gt6ce.creative_fluid_tank.clear"),
                        button -> requestSetFluid(FluidAmount.EMPTY))
                .bounds(leftPos + 108, topPos + 25, 56, 18)
                .build());
    }

    public boolean canEdit() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getAbilities().instabuild;
    }

    /** Screen-space bounds of the 18x18 fluid ghost slot for JEI/EMI drag-and-drop. */
    public Rect2i fluidSlotBounds() {
        return new Rect2i(leftPos + FLUID_SLOT_X - 1, topPos + FLUID_SLOT_Y - 1, 18, 18);
    }

    public boolean isOverFluidSlot(double mouseX, double mouseY) {
        return mouseX >= leftPos + FLUID_SLOT_X - 1
                && mouseX < leftPos + FLUID_SLOT_X + 17
                && mouseY >= topPos + FLUID_SLOT_Y - 1
                && mouseY < topPos + FLUID_SLOT_Y + 17;
    }

    public void requestSetFluid(FluidAmount fluid) {
        if (!canEdit()) return;
        PacketSetCreativeTankFluid.sendToServer(
                new PacketSetCreativeTankFluid(menu.containerId, fluid == null ? FluidAmount.EMPTY : fluid));
    }

    @Override
    public FluidAmount fluidAt(int mouseX, int mouseY) {
        return isOverFluidSlot(mouseX, mouseY) ? menu.lockedFluid() : FluidAmount.EMPTY;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (isOverFluidSlot(mouseX, mouseY) && canEdit()) {
            if (button == 1 && !menu.lockedFluid().isEmpty()) {
                requestSetFluid(FluidAmount.EMPTY);
                return true;
            }
            if (button == 0) {
                FluidAmount sampled = CreativeFluidTankData.sampleFromItem(menu.getCarried());
                if (!sampled.isEmpty()) {
                    requestSetFluid(sampled);
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        GuiTemplates.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        GuiTemplates.sprite("slot/fluid").draw(graphics, leftPos + FLUID_SLOT_X - 1, topPos + FLUID_SLOT_Y - 1);
        var itemSlot = GuiTemplates.sprite("slot/item");
        for (var placed : menu.slots) {
            itemSlot.draw(graphics, leftPos + placed.x - 1, topPos + placed.y - 1);
        }
        renderLockedFluid(graphics);
    }

    private void renderLockedFluid(GuiGraphics graphics) {
        FluidAmount fluid = menu.lockedFluid();
        if (fluid.isEmpty()) return;
        ResourceLocation stillTex = ClientFluidVisuals.stillTexture(fluid);
        if (stillTex == null) return;
        TextureAtlasSprite sprite = Minecraft.getInstance()
                .getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(stillTex);
        int color = ClientFluidVisuals.tintColor(fluid);
        float r = ((color >> 16) & 0xFF) / 255.0F;
        float g = ((color >> 8) & 0xFF) / 255.0F;
        float b = (color & 0xFF) / 255.0F;
        graphics.blit(
                leftPos + FLUID_SLOT_X,
                topPos + FLUID_SLOT_Y,
                0,
                FLUID_SLOT_SIZE,
                FLUID_SLOT_SIZE,
                sprite,
                r,
                g,
                b,
                1.0F);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);
        FluidAmount fluid = menu.lockedFluid();
        Component status = fluid.isEmpty() ? Component.translatable("gui.gt6ce.empty") : describeFluid(fluid);
        String truncated = font.plainSubstrByWidth(status.getString(), imageWidth - 16);
        int statusX = (imageWidth - font.width(truncated)) / 2;
        graphics.drawString(font, truncated, statusX, 49, 0x404040, false);

        Component hint = Component.translatable(
                canEdit() ? "gui.gt6ce.creative_fluid_tank.drag_hint" : "gui.gt6ce.creative_fluid_tank.creative_only");
        String truncatedHint = font.plainSubstrByWidth(hint.getString(), imageWidth - 16);
        int hintX = (imageWidth - font.width(truncatedHint)) / 2;
        graphics.drawString(font, truncatedHint, hintX, 60, 0x606060, false);
    }

    private static Component describeFluid(FluidAmount fluid) {
        var entry = GTFluids.entryForFluid(fluid.fluid());
        return entry == null
                ? fluid.displayName()
                : GTFluidType.describe(entry, RegisteredFluids.sanitizePath(entry.registryName()));
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        boolean editable = canEdit();
        clearButton.active = editable && !menu.lockedFluid().isEmpty();
        super.render(graphics, mouseX, mouseY, partialTick);
        if (isOverFluidSlot(mouseX, mouseY)) {
            FluidAmount fluid = menu.lockedFluid();
            List<Component> tooltip = fluid.isEmpty()
                    ? FluidSlotPresentation.tooltip(fluid, 0L, Long.MAX_VALUE)
                    : FluidSlotPresentation.viewerTooltip(fluid, 0L);
            graphics.renderTooltip(font, tooltip, Optional.empty(), mouseX, mouseY);
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
