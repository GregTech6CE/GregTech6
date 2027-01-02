package gregtech.client.gui;

import gregtech.api.energy.GTVoltageTiers;
import gregtech.bridge.client.SliderWidgetCompat;
import gregtech.client.EnergyText;
import gregtech.engine.energy.CreativeEnergyMath;
import gregtech.engine.energy.CreativeEnergySpec;
import gregtech.engine.inventory.menu.CreativeEnergyMenu;
import gregtech.network.PacketUpdateCreativeEnergy;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import org.lwjgl.glfw.GLFW;

/**
 * GT6-styled configuration screen for the 9 Creative Energy Producers:
 * centerline-aligned right column ({@code x=110..200}) for inputs, total readout, and Confirm
 * button; unified GT6 {@code #373737/#FFFFFF/#8B8B8B} recessed/raised bevels across inputs,
 * sliders, thumbs, and buttons; crisp 1.0x 1024-based tick labels; and external-cover lock sync.
 */
public final class CreativeEnergyScreen extends MachineContainerScreen<CreativeEnergyMenu> {
    private static final int PANEL_WIDTH = 212;
    private static final int LEFT = 12;
    private static final int RIGHT = 200;
    private static final int SLIDER_W = RIGHT - LEFT; // 188px
    private static final int SLIDER_H = 14;
    private static final int THUMB_W = 6;

    // Exact integer segment pitches so dividers, ruler ticks, labels, and thumb centers coincide.
    private static final int RATE_STEP_PX = 26; // 7 segments * 26 = 182px (pad 3px each side)
    private static final int RATE_PAD_PX = 3;
    private static final int PACKET_STEP_PX = 12; // 15 segments * 12 = 180px (pad 4px each side)
    private static final int PACKET_PAD_PX = 4;

    // Centerline-aligned right column: [12..102] left half, [110..200] right half (centerline x=106).
    private static final int FOOTER_BTN_W = 90;
    private static final int FOOTER_BTN_H = 16;
    private static final int RIGHT_COL_X = RIGHT - FOOTER_BTN_W; // 110
    private static final int BOX_X = RIGHT_COL_X; // 110..200 (90px, aligned with Confirm button)
    private static final int BOX_W = FOOTER_BTN_W;
    private static final int BOX_H = 14;

    private static final int ROW1_Y = 10;

    private static final int SYNC_GRACE_TICKS = 20;
    private static final int[] PACKET_MAJOR_TICKS = {0, 3, 7, 11, 15};

    // GT6 slot/item bevel palette shared across inputs, slider wells, thumbs, and buttons.
    private static final int BEVEL_DARK = 0xFF373737;
    private static final int BEVEL_LIGHT = 0xFFFFFFFF;
    private static final int BEVEL_CORNER = 0xFF8B8B8B;

    private final CreativeEnergySpec spec;
    private final long[] presets;
    private final int rateSliderLocalY;
    private final int row2Y;
    private final int dualTotalY;
    private final int footerY;

    private EditBox rateBox;
    private EditBox packetsBox;
    private Button toggleButton;
    private Button confirmButton;

    private long syncedRate;
    private int syncedPackets;
    private boolean syncedEnabled;

    private long draftRate;
    private int draftPackets;
    private boolean suppressResponder;

    /** Grace windows preventing stale 1-2 tick ContainerData echoes from snapping UI controls back. */
    private int awaitingParamsSyncTicks;

    private int awaitingEnabledSyncTicks;

    /** 0 = none, 1 = rate slider, 2 = packets slider. */
    private int draggingSlider;

    public CreativeEnergyScreen(CreativeEnergyMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.spec = menu.spec();
        this.presets = spec.presets();
        this.imageWidth = PANEL_WIDTH;
        this.rateSliderLocalY = spec == CreativeEnergySpec.EU ? ROW1_Y + 28 : ROW1_Y + 17;
        this.row2Y = rateSliderLocalY + 31;
        this.dualTotalY = row2Y + 48;
        this.footerY = spec.dualParam() ? dualTotalY + 14 : rateSliderLocalY + 33;
        this.imageHeight = footerY + FOOTER_BTN_H + 10;
    }

    @Override
    protected void init() {
        super.init();
        syncedRate = menu.rate();
        syncedPackets = menu.packets();
        syncedEnabled = menu.isEnabled();
        draftRate = syncedRate;
        draftPackets = syncedPackets;
        awaitingParamsSyncTicks = 0;
        awaitingEnabledSyncTicks = 0;

        int rateInnerW = Math.max(24, BOX_W - 12 - font.width(spec.rateUnit()));
        rateBox = createNumericBox(
                leftPos + BOX_X + 4, topPos + ROW1_Y + 3, rateInnerW, 10, Long.toString(draftRate), this::onRateTyped);
        addRenderableWidget(rateBox);

        if (spec.dualParam()) {
            int pktInnerW = Math.max(24, BOX_W - 12 - font.width(spec.packetUnit()));
            packetsBox = createNumericBox(
                    leftPos + BOX_X + 4,
                    topPos + row2Y + 3,
                    pktInnerW,
                    10,
                    Integer.toString(draftPackets),
                    this::onPacketsTyped);
            addRenderableWidget(packetsBox);
        } else {
            packetsBox = null;
        }

        toggleButton = addRenderableWidget(Button.builder(toggleText(), btn -> {
                    setFocused(null);
                    if (menu.isExternallyControlled()) return;
                    boolean nextEnabled = !syncedEnabled;
                    syncedEnabled = nextEnabled;
                    awaitingEnabledSyncTicks = SYNC_GRACE_TICKS;
                    PacketUpdateCreativeEnergy.sendToServer(
                            PacketUpdateCreativeEnergy.setEnabled(menu.containerId, nextEnabled));
                    updateControlStates();
                })
                .bounds(leftPos + LEFT, topPos + footerY, FOOTER_BTN_W, FOOTER_BTN_H)
                .build());

        confirmButton =
                addRenderableWidget(Button.builder(Component.translatable("gui.gt6ce.creative_energy.confirm"), btn -> {
                            setFocused(null);
                            confirmDraft();
                        })
                        .bounds(leftPos + RIGHT_COL_X, topPos + footerY, FOOTER_BTN_W, FOOTER_BTN_H)
                        .build());

        updateControlStates();
    }

    private EditBox createNumericBox(
            int x, int y, int width, int height, String initial, java.util.function.Consumer<String> responder) {
        EditBox box = new EditBox(font, x, y, width, height, Component.empty());
        box.setBordered(false);
        box.setMaxLength(14);
        box.setTextColor(0xFFFFFF);
        box.setTextColorUneditable(0xCCCCCC);
        box.setValue(initial);
        box.setResponder(responder);
        return box;
    }

    public boolean canEdit() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getAbilities().instabuild;
    }

    private OptionalLong parseRateInput() {
        if (rateBox == null) return OptionalLong.of(draftRate);
        return CreativeEnergyMath.parseAmount(rateBox.getValue(), spec.minRate(), spec.maxRate());
    }

    private OptionalLong parsePacketsInput() {
        if (!spec.dualParam() || packetsBox == null) return OptionalLong.of(draftPackets);
        return CreativeEnergyMath.parseAmount(packetsBox.getValue(), 1L, spec.maxPackets());
    }

    private boolean hasValidInput() {
        return parseRateInput().isPresent() && parsePacketsInput().isPresent();
    }

    private boolean canConfirm() {
        if (!canEdit()) return false;
        OptionalLong parsedRate = parseRateInput();
        OptionalLong parsedPackets = parsePacketsInput();
        if (parsedRate.isEmpty() || parsedPackets.isEmpty()) return false;
        return parsedRate.getAsLong() != syncedRate
                || (spec.dualParam() && (int) parsedPackets.getAsLong() != syncedPackets);
    }

    private boolean hasPendingChanges() {
        if (draftRate != syncedRate || draftPackets != syncedPackets) return true;
        if (rateBox != null && !rateBox.getValue().trim().equals(Long.toString(syncedRate))) return true;
        return packetsBox != null && !packetsBox.getValue().trim().equals(Integer.toString(syncedPackets));
    }

    private Component toggleText() {
        return Component.translatable(
                syncedEnabled ? "gui.gt6ce.creative_energy.toggle.on" : "gui.gt6ce.creative_energy.toggle.off");
    }

    private void updateControlStates() {
        boolean editable = canEdit();
        boolean extLocked = menu.isExternallyControlled();
        if (rateBox != null) {
            rateBox.setEditable(editable);
            rateBox.setTextColor(parseRateInput().isPresent() ? 0xFFFFFF : 0xFF6B6B);
        }
        if (packetsBox != null) {
            packetsBox.setEditable(editable);
            packetsBox.setTextColor(parsePacketsInput().isPresent() ? 0xFFFFFF : 0xFF6B6B);
        }
        if (toggleButton != null) {
            toggleButton.active = !extLocked;
            toggleButton.setMessage(toggleText());
        }
        if (confirmButton != null) {
            confirmButton.visible = true;
            confirmButton.active = canConfirm();
        }
    }

    private void onRateTyped(String text) {
        if (suppressResponder) return;
        OptionalLong parsed = CreativeEnergyMath.parseAmount(text, spec.minRate(), spec.maxRate());
        if (parsed.isPresent()) {
            draftRate = parsed.getAsLong();
        }
        updateControlStates();
    }

    private void onPacketsTyped(String text) {
        if (suppressResponder) return;
        OptionalLong parsed = CreativeEnergyMath.parseAmount(text, 1L, spec.maxPackets());
        if (parsed.isPresent()) {
            draftPackets = (int) parsed.getAsLong();
        }
        updateControlStates();
    }

    private void setBoxValueSilently(EditBox box, String value) {
        if (box == null) return;
        suppressResponder = true;
        try {
            box.setValue(value);
        } finally {
            suppressResponder = false;
        }
    }

    private void confirmDraft() {
        if (!canEdit()) return;
        OptionalLong parsedRate = parseRateInput();
        OptionalLong parsedPackets = parsePacketsInput();
        if (parsedRate.isEmpty() || parsedPackets.isEmpty()) return;
        long clampedRate = CreativeEnergyMath.clampRate(spec, parsedRate.getAsLong());
        int clampedPackets = CreativeEnergyMath.clampPackets(spec, (int) parsedPackets.getAsLong());
        if (clampedRate == syncedRate && (!spec.dualParam() || clampedPackets == syncedPackets)) {
            return;
        }
        draftRate = clampedRate;
        draftPackets = clampedPackets;
        syncedRate = clampedRate;
        syncedPackets = clampedPackets;
        awaitingParamsSyncTicks = SYNC_GRACE_TICKS;

        setBoxValueSilently(rateBox, Long.toString(clampedRate));
        if (packetsBox != null) {
            setBoxValueSilently(packetsBox, Integer.toString(clampedPackets));
        }
        unfocusBoxes();

        PacketUpdateCreativeEnergy.sendToServer(
                PacketUpdateCreativeEnergy.updateParams(menu.containerId, clampedRate, clampedPackets));
        updateControlStates();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        long serverRate = menu.rate();
        int serverPackets = menu.packets();
        boolean serverEnabled = menu.isEnabled();

        if (menu.isExternallyControlled()) {
            awaitingEnabledSyncTicks = 0;
            syncedEnabled = serverEnabled;
        } else if (awaitingEnabledSyncTicks > 0) {
            if (serverEnabled == syncedEnabled) {
                awaitingEnabledSyncTicks = 0;
            } else {
                awaitingEnabledSyncTicks--;
            }
        } else if (serverEnabled != syncedEnabled) {
            syncedEnabled = serverEnabled;
        }

        if (awaitingParamsSyncTicks > 0) {
            if (serverRate == syncedRate && serverPackets == syncedPackets) {
                awaitingParamsSyncTicks = 0;
            } else {
                awaitingParamsSyncTicks--;
            }
        } else {
            boolean dirty = hasPendingChanges() || draggingSlider != 0;
            if (serverRate != syncedRate || serverPackets != syncedPackets) {
                syncedRate = serverRate;
                syncedPackets = serverPackets;
                if (!dirty) {
                    draftRate = serverRate;
                    draftPackets = serverPackets;
                    setBoxValueSilently(rateBox, Long.toString(draftRate));
                    if (packetsBox != null) {
                        setBoxValueSilently(packetsBox, Integer.toString(draftPackets));
                    }
                }
            }
        }
        updateControlStates();
    }

    // ── Slider geometry & pointer interaction ────────────────────────────────

    private int rateSliderY() {
        return topPos + rateSliderLocalY;
    }

    private int packetsSliderY() {
        return topPos + row2Y + 17;
    }

    private boolean isOverBox(int localY, double mouseX, double mouseY) {
        return mouseX >= leftPos + BOX_X
                && mouseX < leftPos + BOX_X + BOX_W
                && mouseY >= topPos + localY
                && mouseY < topPos + localY + BOX_H;
    }

    private boolean isOverSlider(int screenY, double mouseX, double mouseY) {
        return mouseX >= leftPos + LEFT && mouseX < leftPos + RIGHT && mouseY >= screenY && mouseY < screenY + SLIDER_H;
    }

    private boolean isOverToggleButton(double mouseX, double mouseY) {
        return mouseX >= leftPos + LEFT
                && mouseX < leftPos + LEFT + FOOTER_BTN_W
                && mouseY >= topPos + footerY
                && mouseY < topPos + footerY + FOOTER_BTN_H;
    }

    private boolean isOverConfirmButton(double mouseX, double mouseY) {
        return mouseX >= leftPos + RIGHT_COL_X
                && mouseX < leftPos + RIGHT
                && mouseY >= topPos + footerY
                && mouseY < topPos + footerY + FOOTER_BTN_H;
    }

    private double sliderRatioForMouseX(double mouseX, int padPx, int spanPx) {
        double start = leftPos + LEFT + padPx;
        return Math.max(0.0D, Math.min(1.0D, (mouseX - start) / spanPx));
    }

    private void updateSliderFromMouse(int sliderId, double mouseX) {
        if (!canEdit()) return;
        if (sliderId == 1) {
            int span = (presets.length - 1) * RATE_STEP_PX;
            double ratio = sliderRatioForMouseX(mouseX, RATE_PAD_PX, span);
            long nextRate = CreativeEnergyMath.ratioToRate(presets, ratio, !Screen.hasShiftDown());
            if (nextRate != draftRate
                    || (rateBox != null && !Long.toString(nextRate).equals(rateBox.getValue()))) {
                draftRate = nextRate;
                setBoxValueSilently(rateBox, Long.toString(draftRate));
                updateControlStates();
            }
        } else if (sliderId == 2 && spec.dualParam()) {
            int span = (spec.maxPackets() - 1) * PACKET_STEP_PX;
            double ratio = sliderRatioForMouseX(mouseX, PACKET_PAD_PX, span);
            int nextPackets = CreativeEnergyMath.ratioToPackets(ratio, spec.maxPackets());
            if (nextPackets != draftPackets
                    || (packetsBox != null && !Integer.toString(nextPackets).equals(packetsBox.getValue()))) {
                draftPackets = nextPackets;
                setBoxValueSilently(packetsBox, Integer.toString(draftPackets));
                updateControlStates();
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            if (canEdit() && isOverSlider(rateSliderY(), mouseX, mouseY)) {
                unfocusBoxes();
                draggingSlider = 1;
                updateSliderFromMouse(1, mouseX);
                return true;
            }
            if (canEdit() && spec.dualParam() && isOverSlider(packetsSliderY(), mouseX, mouseY)) {
                unfocusBoxes();
                draggingSlider = 2;
                updateSliderFromMouse(2, mouseX);
                return true;
            }
            if (canEdit() && rateBox != null && isOverBox(ROW1_Y, mouseX, mouseY)) {
                if (packetsBox != null) packetsBox.setFocused(false);
                setFocused(rateBox);
                rateBox.setFocused(true);
                rateBox.mouseClicked(mouseX, mouseY, button);
                return true;
            }
            if (canEdit() && packetsBox != null && isOverBox(row2Y, mouseX, mouseY)) {
                if (rateBox != null) rateBox.setFocused(false);
                setFocused(packetsBox);
                packetsBox.setFocused(true);
                packetsBox.mouseClicked(mouseX, mouseY, button);
                return true;
            }
            unfocusBoxes();
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    private void unfocusBoxes() {
        if (rateBox != null && rateBox.isFocused()) {
            rateBox.setFocused(false);
        }
        if (packetsBox != null && packetsBox.isFocused()) {
            packetsBox.setFocused(false);
        }
        setFocused(null);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dragX, double dragY) {
        if (button == 0 && draggingSlider != 0) {
            updateSliderFromMouse(draggingSlider, mouseX);
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && draggingSlider != 0) {
            draggingSlider = 0;
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    protected boolean onMouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!canEdit() || scrollY == 0.0D) return false;
        int dir = scrollY > 0.0D ? 1 : -1;
        if (isOverSlider(rateSliderY(), mouseX, mouseY) || isOverBox(ROW1_Y, mouseX, mouseY)) {
            unfocusBoxes();
            draftRate = Screen.hasShiftDown()
                    ? CreativeEnergyMath.clampRate(spec, draftRate + dir)
                    : CreativeEnergyMath.stepPreset(presets, draftRate, dir);
            setBoxValueSilently(rateBox, Long.toString(draftRate));
            updateControlStates();
            return true;
        }
        if (spec.dualParam() && (isOverSlider(packetsSliderY(), mouseX, mouseY) || isOverBox(row2Y, mouseX, mouseY))) {
            unfocusBoxes();
            draftPackets = CreativeEnergyMath.clampPackets(spec, draftPackets + dir);
            setBoxValueSilently(packetsBox, Integer.toString(draftPackets));
            updateControlStates();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
            if (canConfirm()) {
                confirmDraft();
                return true;
            }
            if (!hasValidInput()) {
                return true;
            }
            if ((rateBox != null && rateBox.isFocused()) || (packetsBox != null && packetsBox.isFocused())) {
                unfocusBoxes();
                return true;
            }
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            if ((rateBox != null && rateBox.isFocused()) || (packetsBox != null && packetsBox.isFocused())) {
                unfocusBoxes();
                return true;
            }
        }
        if (rateBox != null && rateBox.isFocused()) {
            return rateBox.keyPressed(keyCode, scanCode, modifiers) || keyCode != GLFW.GLFW_KEY_ESCAPE;
        }
        if (packetsBox != null && packetsBox.isFocused()) {
            return packetsBox.keyPressed(keyCode, scanCode, modifiers) || keyCode != GLFW.GLFW_KEY_ESCAPE;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // ── Rendering (unified GT6 recessed/raised bevel shadow language) ────────

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        GuiTemplates.panel(graphics, leftPos, topPos, imageWidth, imageHeight);
        var itemSlot = GuiTemplates.sprite("slot/item");
        boolean editable = canEdit();

        // Row 1: centerline-aligned numeric well + GT6-beveled segmented rate slider
        itemSlot.panel(graphics, leftPos + BOX_X, topPos + ROW1_Y, BOX_W, BOX_H);
        double rateRatio = CreativeEnergyMath.rateToRatio(presets, draftRate);
        int rateY = rateSliderY();
        drawSegmentedSlider(
                graphics,
                leftPos + LEFT,
                rateY,
                rateRatio,
                presets.length,
                RATE_PAD_PX,
                RATE_STEP_PX,
                null,
                draggingSlider == 1 || (editable && isOverSlider(rateY, mouseX, mouseY)));

        if (spec.dualParam()) {
            itemSlot.panel(graphics, leftPos + BOX_X, topPos + row2Y, BOX_W, BOX_H);
            double packetsRatio = CreativeEnergyMath.packetsToRatio(draftPackets, spec.maxPackets());
            int packetsY = packetsSliderY();
            drawSegmentedSlider(
                    graphics,
                    leftPos + LEFT,
                    packetsY,
                    packetsRatio,
                    spec.maxPackets(),
                    PACKET_PAD_PX,
                    PACKET_STEP_PX,
                    PACKET_MAJOR_TICKS,
                    draggingSlider == 2 || (editable && isOverSlider(packetsY, mouseX, mouseY)));
        }
    }

    private void drawSegmentedSlider(
            GuiGraphics graphics,
            int x,
            int y,
            double ratio,
            int tickCount,
            int padPx,
            int stepPx,
            int[] majorTicks,
            boolean highlighted) {
        // Recessed gauge well using the exact same #373737/#FFFFFF/#8B8B8B bevel as slot/item
        drawRecessedBevel(graphics, x, y + 2, SLIDER_W, 10, 0xFF555555);

        int segments = Math.max(1, tickCount - 1);
        int span = segments * stepPx;
        int cx0 = x + padPx;
        int thumbCx = cx0 + (int) Math.round(span * ratio);
        int thumbX = thumbCx - THUMB_W / 2;
        int innerLeft = x + 2;
        int innerRight = x + SLIDER_W - 2;
        int unlitColor = 0xFF484848;

        for (int i = 0; i < segments; i++) {
            int segX0 = i == 0 ? innerLeft : cx0 + i * stepPx + 1;
            int segX1 = i == segments - 1 ? innerRight : cx0 + (i + 1) * stepPx;
            if (segX1 <= segX0) continue;

            int litRgb = segmentAccentRgb(i, segments);
            int litColor = 0xFF000000 | litRgb;
            int litHi = 0xFF000000 | shadeRgb(litRgb, +28);
            int litLo = 0xFF000000 | shadeRgb(litRgb, -28);

            if (segX1 <= thumbCx) {
                fillBeveledSegment(graphics, segX0, y + 4, segX1, y + 10, litColor, litHi, litLo);
            } else if (segX0 >= thumbCx) {
                graphics.fill(segX0, y + 4, segX1, y + 10, unlitColor);
            } else {
                fillBeveledSegment(graphics, segX0, y + 4, thumbCx, y + 10, litColor, litHi, litLo);
                graphics.fill(thumbCx, y + 4, segX1, y + 10, unlitColor);
            }
        }

        // Ruler ticks directly aligned with segment dividers and snapped thumb centers
        for (int i = 0; i < tickCount; i++) {
            int tx = cx0 + i * stepPx;
            boolean major = majorTicks == null || contains(majorTicks, i);
            if (major) {
                graphics.fill(tx, y + 13, tx + 1, y + 16, 0xFF555555);
            } else {
                graphics.fill(tx, y + 13, tx + 1, y + 15, 0xFF808080);
            }
        }

        // Authentic vanilla Minecraft stone slider thumb (retaining dark border and stone gray tone)
        SliderWidgetCompat.drawSliderHandle(graphics, thumbX, y, THUMB_W, SLIDER_H, highlighted);
    }

    private static void drawRecessedBevel(GuiGraphics graphics, int x, int y, int w, int h, int fill) {
        graphics.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
        graphics.fill(x, y, x + w - 1, y + 1, BEVEL_DARK);
        graphics.fill(x, y + 1, x + 1, y + h - 1, BEVEL_DARK);
        graphics.fill(x + 1, y + h - 1, x + w, y + h, BEVEL_LIGHT);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, BEVEL_LIGHT);
        graphics.fill(x + w - 1, y, x + w, y + 1, BEVEL_CORNER);
        graphics.fill(x, y + h - 1, x + 1, y + h, BEVEL_CORNER);
    }

    private int segmentAccentRgb(int segIndex, int segments) {
        if (!syncedEnabled) return 0x6E6E6E;
        if (spec == CreativeEnergySpec.MU) {
            double t = segments <= 1 ? 0.5D : (segIndex + 0.5D) / segments;
            return bipolarMagnetRgb(t);
        }
        return spec.accentColor();
    }

    private static int bipolarMagnetRgb(double t) {
        if (t < 0.5D) {
            double u = t * 2.0D;
            int r = (int) Math.round(32 + (138 - 32) * u);
            int g = (int) Math.round(72 + (46 - 72) * u);
            int b = (int) Math.round(228 + (168 - 228) * u);
            return (r << 16) | (g << 8) | b;
        }
        double u = (t - 0.5D) * 2.0D;
        int r = (int) Math.round(138 + (228 - 138) * u);
        int g = (int) Math.round(46 + (34 - 46) * u);
        int b = (int) Math.round(168 + (34 - 168) * u);
        return (r << 16) | (g << 8) | b;
    }

    private static void fillBeveledSegment(
            GuiGraphics graphics, int x0, int y0, int x1, int y1, int body, int hi, int lo) {
        graphics.fill(x0, y0, x1, y1, body);
        graphics.fill(x0, y0, x1, y0 + 1, hi);
        graphics.fill(x0, y1 - 1, x1, y1, lo);
    }

    private static int shadeRgb(int rgb, int delta) {
        int r = Math.max(0, Math.min(255, ((rgb >> 16) & 0xFF) + delta));
        int g = Math.max(0, Math.min(255, ((rgb >> 8) & 0xFF) + delta));
        int b = Math.max(0, Math.min(255, (rgb & 0xFF) + delta));
        return (r << 16) | (g << 8) | b;
    }

    private static boolean contains(int[] values, int target) {
        for (int v : values) {
            if (v == target) return true;
        }
        return false;
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        super.renderLabels(graphics, mouseX, mouseY);

        // Parameter 1: label on left, energy-colored trailing unit right-aligned inside the centerline input well
        Component rateLabel = Component.translatable(spec.rateLabelKey());
        graphics.drawString(font, rateLabel, LEFT, ROW1_Y + 3, 0x404040, false);
        Component rateUnit = EnergyText.format(Component.literal(spec.rateUnit()));
        graphics.drawString(font, rateUnit, RIGHT - 4 - font.width(rateUnit), ROW1_Y + 3, 0xD0D0D0, true);
        if (spec == CreativeEnergySpec.EU) {
            drawCrispVoltageTierLabels(graphics, rateSliderLocalY - 10, presets);
        }
        drawCrispRateScaleLabels(graphics, rateSliderLocalY + 18, presets);

        // Parameter 2 + centerline-aligned total output row for multiplicative machines (EU / RU)
        if (spec.dualParam()) {
            Component pktLabel = Component.translatable(spec.packetLabelKey());
            graphics.drawString(font, pktLabel, LEFT, row2Y + 3, 0x404040, false);
            String pktUnit = spec.packetUnit();
            graphics.drawString(font, pktUnit, RIGHT - 4 - font.width(pktUnit), row2Y + 3, 0xD0D0D0, true);
            drawCrispPacketScaleLabels(graphics, row2Y + 17 + 18);

            Component totalLabel = Component.translatable("gui.gt6ce.creative_energy.total_label");
            graphics.drawString(font, totalLabel, LEFT, dualTotalY, 0x404040, false);
            long totalValue = CreativeEnergyMath.safeTotal(draftRate, draftPackets);
            graphics.drawString(
                    font,
                    CreativeEnergyMath.formatWithCommas(totalValue),
                    RIGHT_COL_X + 4,
                    dualTotalY,
                    0x404040,
                    false);
            Component totalUnit = EnergyText.unit(spec.energyType().name());
            graphics.drawString(font, totalUnit, RIGHT - 4 - font.width(totalUnit), dualTotalY, 0x555555, true);
        }
    }

    /** Renders 1.0x GT voltage tier names (ULV..ZPM) directly above the EU voltage slider ticks. */
    private void drawCrispVoltageTierLabels(GuiGraphics graphics, int localY, long[] stops) {
        int cx0 = LEFT + RATE_PAD_PX;
        int matched = CreativeEnergyMath.exactPresetIndex(stops, draftRate);
        for (int i = 0; i < stops.length; i++) {
            String tier = GTVoltageTiers.nameOf(stops[i]);
            int textW = font.width(tier);
            int cx = cx0 + i * RATE_STEP_PX;
            int drawX = Math.max(4, Math.min(PANEL_WIDTH - 4 - textW, cx - textW / 2));
            int color = (i == matched && syncedEnabled) ? 0x1E64B4 : 0x555555;
            graphics.drawString(font, tier, drawX, localY, color, false);
        }
    }

    /** Renders 1.0x unscaled Minecraft pixel font labels centered on each exact integer tick. */
    private void drawCrispRateScaleLabels(GuiGraphics graphics, int localY, long[] stops) {
        int cx0 = LEFT + RATE_PAD_PX;
        for (int i = 0; i < stops.length; i++) {
            String text = CreativeEnergyMath.formatTickLabel(stops[i]);
            int textW = font.width(text);
            int cx = cx0 + i * RATE_STEP_PX;
            int drawX = Math.max(4, Math.min(PANEL_WIDTH - 4 - textW, cx - textW / 2));
            graphics.drawString(font, text, drawX, localY, 0x555555, false);
        }
    }

    private void drawCrispPacketScaleLabels(GuiGraphics graphics, int localY) {
        int cx0 = LEFT + PACKET_PAD_PX;
        for (int idx : PACKET_MAJOR_TICKS) {
            String text = Integer.toString(idx + 1);
            int textW = font.width(text);
            int cx = cx0 + idx * PACKET_STEP_PX;
            int drawX = Math.max(4, Math.min(PANEL_WIDTH - 4 - textW, cx - textW / 2));
            graphics.drawString(font, text, drawX, localY, 0x555555, false);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderControlTooltips(graphics, mouseX, mouseY);
        renderTooltip(graphics, mouseX, mouseY);
    }

    private void renderControlTooltips(GuiGraphics graphics, int mouseX, int mouseY) {
        // Never show slider/control tooltips while actively dragging so ticks stay unobstructed.
        if (draggingSlider != 0) return;
        if (menu.isExternallyControlled() && isOverToggleButton(mouseX, mouseY)) {
            graphics.renderTooltip(
                    font,
                    List.of(Component.translatable("gui.gt6ce.creative_energy.external_cover_lock")
                            .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        if (!canEdit() && isOverConfirmButton(mouseX, mouseY)) {
            graphics.renderTooltip(
                    font,
                    List.of(Component.translatable("gui.gt6ce.creative_energy.creative_only")
                            .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
            return;
        }
        if (canEdit() && isOverSlider(rateSliderY(), mouseX, mouseY)) {
            graphics.renderTooltip(
                    font,
                    List.of(Component.translatable("gui.gt6ce.creative_energy.slider_hint")
                            .withStyle(ChatFormatting.GRAY)),
                    Optional.empty(),
                    mouseX,
                    mouseY);
        }
    }
}
