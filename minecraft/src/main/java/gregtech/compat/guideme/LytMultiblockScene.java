package gregtech.compat.guideme;

import gregtech.api.machine.BlockFace;
import gregtech.client.PreviewLayers;
import gregtech.compat.guideme.MultiblockSceneControls.ActionButton;
import gregtech.compat.guideme.MultiblockSceneControls.LayerSlider;
import gregtech.compat.guideme.MultiblockSceneControls.StatusLabel;
import gregtech.content.blockentity.machine.MultiblockPortBlockEntity;
import gregtech.content.multiblock.ControllerStructureLayouts;
import gregtech.content.multiblock.LargeMachineLayouts;
import gregtech.content.multiblock.LargeMachineParts;
import gregtech.content.multiblock.MultiblockSceneFilter;
import gregtech.content.multiblock.MultiblockSceneFilter.LayerMode;
import gregtech.content.multiblock.MultiblockSceneFilter.MaterialSummary;
import gregtech.content.multiblock.MultiblockSceneFilter.OptionalGroup;
import gregtech.content.multiblock.OriginalMultiblockDesigns;
import gregtech.content.multiblock.PlainStructureBlocks;
import gregtech.content.multiblock.SharedLargeMachineLayouts;
import gregtech.content.registry.MultiblockRegistration;
import gregtech.engine.multiblock.MultiblockLayout.Role;
import gregtech.engine.multiblock.tracking.Aggregate;
import gregtech.engine.multiblock.tracking.CompiledPattern;
import guideme.color.SymbolicColor;
import guideme.document.block.AlignItems;
import guideme.document.block.LytDocument;
import guideme.document.block.LytHBox;
import guideme.document.block.LytItemGrid;
import guideme.document.block.LytParagraph;
import guideme.document.block.LytVBox;
import guideme.document.interaction.TextTooltip;
import guideme.extensions.ExtensionCollection;
import guideme.scene.CameraSettings;
import guideme.scene.GuidebookScene;
import guideme.scene.ImplicitAnnotationStrategy;
import guideme.scene.LytGuidebookScene;
import guideme.scene.annotation.InWorldBoxAnnotation;
import guideme.scene.annotation.SceneAnnotation;
import guideme.scene.level.GuidebookLevel;
import guideme.ui.GuideUiHost;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import org.joml.Vector4f;

/**
 * Zero-Mixin GuideME multiblock scene wrapping {@link LytGuidebookScene} inside a {@link LytVBox} with Y-layer
 * slicing, dynamic hover tooltips, and a collapsible material list.
 */
final class LytMultiblockScene extends LytVBox {
    private static final int SET_BLOCK_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final float AUTO_MAX_WIDTH = 340f;
    private static final float AUTO_MAX_HEIGHT = 200f;
    private static final int SCENE_PADDING = 5;

    record RepeatNote(String key, int min, int max) {}

    private record SceneCell(
            BlockPos pos,
            Block block,
            BlockState state,
            boolean controller,
            int design,
            @Nullable LargeMachineLayouts.Cell spec,
            @Nullable RepeatNote repeatNote) {}

    /** Locks projected bounds to the full structure so layer slicing never resizes the viewport. */
    private static final class FixedBoundsScene extends GuidebookScene {
        private @Nullable Vector4f frozenBounds;

        FixedBoundsScene(GuidebookLevel level, CameraSettings cameraSettings) {
            super(level, cameraSettings);
        }

        void freezeBounds(Vector4f bounds) {
            this.frozenBounds = new Vector4f(bounds);
        }

        @Override
        public Vector4f getScreenBounds() {
            return frozenBounds != null ? new Vector4f(frozenBounds) : super.getScreenBounds();
        }
    }

    private final Block controller;
    private final ResourceLocation controllerId;
    private final @Nullable String structureName;
    private final Direction facing;
    private final float explicitZoom;
    private final int requestedHeight;
    private final boolean interactive;
    private final ExtensionCollection baseExtensions;

    private long layoutVersion = -1L;
    private @Nullable String activeStructureName;
    private List<SceneCell> cells = List.of();
    private List<LargeMachineLayouts.Cell> patternCells = List.of();
    private Map<BlockPos, SceneCell> cellsByPos = Map.of();
    private List<RepeatNote> repeatNotes = List.of();
    private List<Aggregate> aggregates = List.of();
    private List<Integer> layers = List.of();
    private MultiblockSceneFilter filter = MultiblockSceneFilter.of(List.of());
    private boolean[] currentVisible = new boolean[0];
    private GuidebookLevel level;
    private @Nullable LytVBox materialsHost;
    private @Nullable LytHBox materialsHeader;
    private @Nullable LytVBox materialsBody;
    private @Nullable MaterialSummary lastMaterials;
    private boolean materialsBuilt;
    private boolean lastMaterialsSliced;
    private boolean lastMaterialsCurrent;

    private LayerMode layerMode = LayerMode.CUMULATIVE;
    private int layerIndex;
    private boolean materialsOpen;
    private boolean materialsCurrentOnly;
    private boolean rebuildPending;

    LytMultiblockScene(
            Block controller,
            @Nullable String structureName,
            Direction facing,
            float explicitZoom,
            int requestedHeight,
            boolean interactive,
            ExtensionCollection baseExtensions,
            CompiledPattern initialPattern) {
        this.controller = controller;
        this.controllerId = BuiltInRegistries.BLOCK.getKey(controller);
        this.structureName = structureName;
        this.facing = facing;
        this.explicitZoom = explicitZoom;
        this.requestedHeight = requestedHeight;
        this.interactive = interactive;
        this.baseExtensions = baseExtensions;
        setFullWidth(true);
        setGap(2);
        rebuild(false, initialPattern);
    }

    @Override
    public void tick() {
        super.tick();
        if (!rebuildPending && ControllerStructureLayouts.version() != layoutVersion) {
            rebuildPending = true;
            // Defer outside DocumentScreen.tickNode's iteration over LytDocument.blocks so layout invalidation
            // cannot cause ConcurrentModificationException and the previous laid-out scene stays visible until rebuilt.
            Minecraft.getInstance().execute(() -> {
                rebuildPending = false;
                if (ControllerStructureLayouts.version() != layoutVersion) rebuild(true, null);
            });
        }
    }

    private void rebuild(boolean requestLayout, @Nullable CompiledPattern precompiled) {
        layoutVersion = ControllerStructureLayouts.version();
        var definition = MultiblockRegistration.declarative(controller);
        CompiledPattern pattern =
                precompiled != null ? precompiled : (definition == null ? null : definition.compile(facing));
        if (pattern == null) return;

        String machineName =
                structureName != null ? structureName : (definition == null ? null : definition.overlayMachine());
        List<SceneCell> builtCells = new ArrayList<>();
        List<LargeMachineLayouts.Cell> declaredCells = new ArrayList<>();
        List<MultiblockSceneFilter.Cell> filterCells = new ArrayList<>();
        Map<BlockPos, SceneCell> byPos = new HashMap<>();

        BlockState controllerState = controllerState();
        String controllerMat = controller.asItem() != Items.AIR ? controllerId.toString() : null;
        SceneCell controllerCell = new SceneCell(BlockPos.ZERO, controller, controllerState, true, -1, null, null);
        builtCells.add(controllerCell);
        filterCells.add(new MultiblockSceneFilter.Cell(0, controllerMat));
        byPos.put(BlockPos.ZERO, controllerCell);

        for (int i = 0; i < pattern.fixedCount(); i++) {
            addPatternCell(
                    new BlockPos(pattern.dx(i), pattern.dy(i), pattern.dz(i)),
                    pattern.declaredCell(i),
                    null,
                    machineName,
                    builtCells,
                    declaredCells,
                    filterCells,
                    byPos);
        }

        List<RepeatNote> notes = new ArrayList<>();
        for (int g = 0; g < pattern.groupCount(); g++) {
            RepeatNote note = new RepeatNote(pattern.groupKey(g), pattern.groupMinimum(g), pattern.groupMaximum(g));
            notes.add(note);
            int first = pattern.groupFirstCell(g);
            int copies = Math.max(1, pattern.groupMinimum(g));
            for (int copy = 0; copy < copies; copy++) {
                for (int i = first; i < first + pattern.groupCellCount(g); i++) {
                    addPatternCell(
                            new BlockPos(pattern.repeatDx(i), pattern.repeatDy(i, copy), pattern.repeatDz(i)),
                            pattern.declaredRepeatCell(i),
                            note,
                            machineName,
                            builtCells,
                            declaredCells,
                            filterCells,
                            byPos);
                }
            }
        }

        boolean wasFull = !requestLayout || isFullStructure();
        this.activeStructureName = machineName;
        this.cells = List.copyOf(builtCells);
        this.patternCells = List.copyOf(declaredCells);
        this.cellsByPos = Map.copyOf(byPos);
        this.repeatNotes = List.copyOf(notes);
        this.aggregates = pattern.aggregates();
        this.layers = PreviewLayers.levels(byPos.keySet());
        this.filter = MultiblockSceneFilter.of(filterCells);
        this.layerIndex =
                layers.isEmpty() ? 0 : (wasFull ? layers.size() - 1 : Mth.clamp(layerIndex, 0, layers.size() - 1));

        this.level = new GuidebookLevel();
        for (SceneCell cell : cells) placeCell(cell);
        this.currentVisible = new boolean[cells.size()];
        Arrays.fill(this.currentVisible, true);

        CameraSettings camera = new CameraSettings();
        FixedBoundsScene scene = new FixedBoundsScene(level, camera);
        camera.setZoom(1.0f);
        camera.setRotationCenter(scene.getWorldCenter());
        Vector4f rawBounds = scene.getScreenBounds();
        float zoom = computeZoom(rawBounds);
        camera.setZoom(zoom);
        scene.centerScene();
        Vector4f fitted = scene.getScreenBounds();
        if (requestedHeight > 0) {
            float targetH = Math.max(20f, requestedHeight - SCENE_PADDING * 2f);
            float midY = (fitted.y + fitted.w) * 0.5f;
            fitted = new Vector4f(fitted.x, midY - targetH * 0.5f, fitted.z, midY + targetH * 0.5f);
        }
        scene.freezeBounds(fitted);

        ExtensionCollection.Builder extBuilder =
                ExtensionCollection.builder().add(ImplicitAnnotationStrategy.EXTENSION_POINT, this::annotationFor);
        for (ImplicitAnnotationStrategy existing : baseExtensions.get(ImplicitAnnotationStrategy.EXTENSION_POINT)) {
            extBuilder.add(ImplicitAnnotationStrategy.EXTENSION_POINT, existing);
        }

        LytGuidebookScene lytScene = new LytGuidebookScene(extBuilder.build());
        lytScene.setBackground(SymbolicColor.SCENE_BACKGROUND);
        lytScene.setPadding(SCENE_PADDING);
        lytScene.setFullWidth(true);
        lytScene.setScene(scene);
        lytScene.setInteractive(interactive);

        clearContent();
        append(lytScene);
        if (interactive) {
            append(buildControls());
            materialsHost = new LytVBox();
            materialsHost.setFullWidth(true);
            materialsHost.setGap(2);
            materialsHeader = new LytHBox();
            materialsHeader.setFullWidth(true);
            materialsHeader.setGap(4);
            materialsHeader.setAlignItems(AlignItems.CENTER);
            materialsHeader.setWrap(true);
            materialsBody = new LytVBox();
            materialsBody.setFullWidth(true);
            materialsBody.setGap(2);
            append(materialsHost);
        } else {
            materialsHost = null;
            materialsHeader = null;
            materialsBody = null;
        }

        lastMaterials = null;
        materialsBuilt = false;
        lastMaterialsSliced = false;
        lastMaterialsCurrent = false;
        applyVisibility(false);
        if (requestLayout) relayoutDocument();
    }

    private void addPatternCell(
            BlockPos pos,
            LargeMachineLayouts.Cell spec,
            @Nullable RepeatNote repeatNote,
            @Nullable String machineName,
            List<SceneCell> builtCells,
            List<LargeMachineLayouts.Cell> declaredCells,
            List<MultiblockSceneFilter.Cell> filterCells,
            Map<BlockPos, SceneCell> byPos) {
        if (spec.role() == Role.AIR || byPos.containsKey(pos)) return;
        Block block = spec.block();
        if (block == Blocks.AIR) return;
        int design = spec.design();
        if (design >= 0
                && machineName != null
                && !SharedLargeMachineLayouts.overlaid().contains(machineName)) {
            design = OriginalMultiblockDesigns.resolve(
                    machineName,
                    spec.part(),
                    design,
                    spec.right(),
                    spec.back(),
                    BlockFace.of(facing.ordinal()),
                    false,
                    false,
                    ignored -> 0);
        }
        BlockPos immutable = pos.immutable();
        SceneCell sceneCell =
                new SceneCell(immutable, block, block.defaultBlockState(), false, design, spec, repeatNote);
        builtCells.add(sceneCell);
        declaredCells.add(spec);
        filterCells.add(filterCellFor(immutable.getY(), spec, block));
        byPos.put(immutable, sceneCell);
    }

    private static MultiblockSceneFilter.Cell filterCellFor(int y, LargeMachineLayouts.Cell spec, Block primaryBlock) {
        return MultiblockSceneTooltip.toFilterCell(
                y,
                spec,
                part -> {
                    Block block =
                            spec.plain() == null && part == spec.part() ? primaryBlock : LargeMachineParts.block(part);
                    return block != null && block.asItem() != Items.AIR
                            ? BuiltInRegistries.BLOCK.getKey(block).toString()
                            : null;
                },
                part -> {
                    Block block =
                            spec.plain() == null && part == spec.part() ? primaryBlock : LargeMachineParts.block(part);
                    return block != null ? BuiltInRegistries.BLOCK.getKey(block).toString() : null;
                },
                plain -> {
                    Block materialBlock = PlainStructureBlocks.placeable(plain);
                    return materialBlock != null && materialBlock.asItem() != Items.AIR
                            ? BuiltInRegistries.BLOCK.getKey(materialBlock).toString()
                            : null;
                });
    }

    private BlockState controllerState() {
        BlockState state = controller.defaultBlockState();
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)
                && facing.getAxis().isHorizontal()) {
            return state.setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
        }
        if (state.hasProperty(BlockStateProperties.FACING)) {
            return state.setValue(BlockStateProperties.FACING, facing);
        }
        return state;
    }

    private float computeZoom(Vector4f rawBounds) {
        if (explicitZoom > 0f) return Mth.clamp(explicitZoom, 0.1f, 8.0f);
        float rawW = Math.abs(rawBounds.z - rawBounds.x);
        float rawH = Math.abs(rawBounds.w - rawBounds.y);
        float maxH = requestedHeight > 0 ? Math.max(40f, requestedHeight - SCENE_PADDING * 2f) : AUTO_MAX_HEIGHT;
        float fitW = rawW > 1f ? AUTO_MAX_WIDTH / rawW : 2.0f;
        float fitH = rawH > 1f ? maxH / rawH : 2.0f;
        return Mth.clamp(Math.min(fitW, fitH), 0.25f, 2.0f);
    }

    private void placeCell(SceneCell cell) {
        level.setBlock(cell.pos(), cell.state(), SET_BLOCK_FLAGS);
        if (cell.design() >= 0 && level.getBlockEntity(cell.pos()) instanceof MultiblockPortBlockEntity port) {
            port.applyStructureDesign(cell.design());
        }
    }

    private LytHBox buildControls() {
        LytHBox bar = new LytHBox();
        bar.setFullWidth(true);
        bar.setGap(3);
        bar.setAlignItems(AlignItems.CENTER);
        bar.setWrap(true);

        if (layers.size() > 1) {
            int maxIndex = layers.size() - 1;
            bar.append(new ActionButton(() -> "-", () -> layerIndex > 0, () -> false, this::stepLayerDown, 14));
            bar.append(new LayerSlider(
                    layers.size(), 64, () -> layerIndex, () -> layerMode == LayerMode.CUMULATIVE, this::selectLayer));
            bar.append(new ActionButton(() -> "+", () -> layerIndex < maxIndex, () -> false, this::stepLayerUp, 14));
            String sampleLayer = layers.size() + "/" + layers.size();
            String allText = tr("guideme.gt6ce.scene.all");
            bar.append(new StatusLabel(this::layerLabel, MultiblockSceneControls.textWidth(sampleLayer) + 2));
            bar.append(new ActionButton(
                    () -> tr("guideme.gt6ce.scene.all"),
                    () -> !isFullStructure(),
                    () -> false,
                    this::resetAllLayers,
                    MultiblockSceneControls.textWidth(allText) + 8));
            String singleText = tr("guideme.gt6ce.scene.mode.single");
            String cumText = tr("guideme.gt6ce.scene.mode.cumulative");
            bar.append(new ActionButton(
                    () -> layerMode == LayerMode.CUMULATIVE
                            ? tr("guideme.gt6ce.scene.mode.cumulative")
                            : tr("guideme.gt6ce.scene.mode.single"),
                    () -> true,
                    () -> layerMode == LayerMode.SINGLE,
                    this::toggleLayerMode,
                    MultiblockSceneControls.maxWidth(singleText, cumText) + 8));
        }

        String matText = tr("guideme.gt6ce.scene.materials");
        bar.append(new ActionButton(
                () -> tr("guideme.gt6ce.scene.materials"),
                () -> true,
                () -> materialsOpen,
                this::toggleMaterials,
                MultiblockSceneControls.textWidth(matText) + 8));
        return bar;
    }

    private boolean isFullStructure() {
        return layers.isEmpty() || (layerMode == LayerMode.CUMULATIVE && layerIndex == layers.size() - 1);
    }

    private void stepLayerDown() {
        if (layerIndex > 0) {
            layerIndex--;
            applyVisibility(true);
        }
    }

    private void stepLayerUp() {
        if (layerIndex < layers.size() - 1) {
            layerIndex++;
            applyVisibility(true);
        }
    }

    private void selectLayer(int index) {
        int next = Mth.clamp(index, 0, Math.max(0, layers.size() - 1));
        if (next != layerIndex) {
            layerIndex = next;
            applyVisibility(true);
        }
    }

    private void resetAllLayers() {
        int maxIndex = Math.max(0, layers.size() - 1);
        if (layerMode != LayerMode.CUMULATIVE || layerIndex != maxIndex) {
            layerMode = LayerMode.CUMULATIVE;
            layerIndex = maxIndex;
            applyVisibility(true);
        }
    }

    private void toggleLayerMode() {
        layerMode = layerMode == LayerMode.CUMULATIVE ? LayerMode.SINGLE : LayerMode.CUMULATIVE;
        applyVisibility(true);
    }

    private void toggleMaterials() {
        materialsOpen = !materialsOpen;
        rebuildMaterials(true);
    }

    private void toggleMaterialsScope() {
        if (isFullStructure()) return;
        materialsCurrentOnly = !materialsCurrentOnly;
        rebuildMaterials(true);
    }

    private boolean showingCurrentMaterials() {
        return !isFullStructure() && materialsCurrentOnly;
    }

    private String layerLabel() {
        return layers.isEmpty() ? "" : (layerIndex + 1) + "/" + layers.size();
    }

    private void applyVisibility(boolean relayoutIfMaterialsChanged) {
        if (level == null) return;
        int activeY = layers.isEmpty() ? 0 : layers.get(layerIndex);
        boolean[] next = filter.visibility(layerMode, activeY);
        for (int i = 0; i < cells.size(); i++) {
            if (next[i] == currentVisible[i]) continue;
            SceneCell cell = cells.get(i);
            if (next[i]) placeCell(cell);
            else level.setBlock(cell.pos(), Blocks.AIR.defaultBlockState(), SET_BLOCK_FLAGS);
            currentVisible[i] = next[i];
        }
        if (materialsOpen) rebuildMaterials(relayoutIfMaterialsChanged);
    }

    private void rebuildMaterials(boolean allowRelayout) {
        if (materialsHost == null || materialsHeader == null || materialsBody == null) return;
        if (!materialsOpen) {
            if (materialsBuilt) {
                materialsHeader.clearContent();
                materialsBody.clearContent();
                materialsHost.clearContent();
                lastMaterials = null;
                materialsBuilt = false;
                lastMaterialsCurrent = false;
                if (allowRelayout) relayoutDocument();
            }
            return;
        }
        boolean sliced = !isFullStructure();
        boolean showingCurrent = sliced && materialsCurrentOnly;
        boolean layoutChanged = false;

        if (!materialsBuilt) {
            materialsHost.append(materialsHeader);
            materialsHost.append(materialsBody);
        }

        if (!materialsBuilt || sliced != lastMaterialsSliced) {
            materialsHeader.clearContent();
            String totalHeading = tr("guideme.gt6ce.scene.materials.total");
            String currentHeading = tr("guideme.gt6ce.scene.materials.current");
            materialsHeader.append(new StatusLabel(
                    () -> showingCurrentMaterials() ? currentHeading : totalHeading,
                    MultiblockSceneControls.maxWidth(totalHeading, currentHeading) + 2));
            if (sliced) {
                String totalScope = tr("guideme.gt6ce.scene.materials.scope.total");
                String currentScope = tr("guideme.gt6ce.scene.materials.scope.current");
                materialsHeader.append(new ActionButton(
                        () -> showingCurrentMaterials() ? totalScope : currentScope,
                        () -> true,
                        () -> false,
                        this::toggleMaterialsScope,
                        MultiblockSceneControls.maxWidth(totalScope, currentScope) + 8));
            }
            lastMaterialsSliced = sliced;
            layoutChanged = true;
        }

        MaterialSummary summary =
                showingCurrent ? filter.visibleMaterialSummary(currentVisible) : filter.allMaterialSummary();
        if (!materialsBuilt || !Objects.equals(summary, lastMaterials) || showingCurrent != lastMaterialsCurrent) {
            lastMaterials = summary;
            lastMaterialsCurrent = showingCurrent;
            materialsBody.clearContent();

            Map<String, Integer> fixed = summary.fixedMaterials();
            List<OptionalGroup> optionalGroups = summary.optionalGroups();
            if (!fixed.isEmpty()) {
                LytItemGrid grid = new LytItemGrid();
                grid.setPadding(2);
                boolean hasFixedItems = false;
                for (Map.Entry<String, Integer> entry : fixed.entrySet()) {
                    Item item = resolveBlockItem(entry.getKey());
                    if (item != null) {
                        grid.addItem(new ItemStack(item, entry.getValue()));
                        hasFixedItems = true;
                    }
                }
                if (hasFixedItems) {
                    if (!optionalGroups.isEmpty()) {
                        LytParagraph fixedLabel = new LytParagraph();
                        fixedLabel.appendComponent(Component.translatable("guideme.gt6ce.scene.materials.fixed"));
                        materialsBody.append(fixedLabel);
                    }
                    materialsBody.append(grid);
                }
            }

            for (OptionalGroup group : optionalGroups) {
                LytParagraph groupLabel = new LytParagraph();
                groupLabel.appendComponent(MultiblockSceneTooltip.formatOptionalGroup(group));
                materialsBody.append(groupLabel);

                LytItemGrid optionalGrid = new LytItemGrid();
                optionalGrid.setPadding(2);
                boolean hasOptionalItems = false;
                for (String choice : group.choices()) {
                    Item item = resolveBlockItem(choice);
                    if (item != null) {
                        optionalGrid.addItem(new ItemStack(item, 1));
                        hasOptionalItems = true;
                    }
                }
                if (hasOptionalItems) materialsBody.append(optionalGrid);
            }

            if (!repeatNotes.isEmpty() || !aggregates.isEmpty()) {
                LytParagraph notes = new LytParagraph();
                boolean first = true;
                for (RepeatNote note : repeatNotes) {
                    if (!first) notes.appendBreak();
                    notes.appendComponent(MultiblockSceneTooltip.formatRepeat(note));
                    first = false;
                }
                for (Component line : MultiblockSceneTooltip.buildMaterialsConstraints(
                        controllerId, activeStructureName, patternCells, aggregates)) {
                    if (!first) notes.appendBreak();
                    notes.appendComponent(line);
                    first = false;
                }
                materialsBody.append(notes);
            }
            layoutChanged = true;
        }

        materialsBuilt = true;
        if (layoutChanged && allowRelayout) relayoutDocument();
    }

    private static @Nullable Item resolveBlockItem(@Nullable String key) {
        if (key == null || key.startsWith("#") || key.startsWith("anyfluid#") || key.indexOf(':') < 0) return null;
        ResourceLocation id = ResourceLocation.tryParse(key);
        if (id == null) return null;
        Block block = BuiltInRegistries.BLOCK.getOptional(id).orElse(null);
        if (block == null) return null;
        Item item = block.asItem();
        return item != Items.AIR ? item : null;
    }

    private @Nullable SceneAnnotation annotationFor(GuidebookLevel ignored, BlockState state, BlockHitResult hit) {
        SceneCell cell = cellsByPos.get(hit.getBlockPos());
        if (cell == null) return null;
        var box = InWorldBoxAnnotation.forBlock(hit.getBlockPos(), SymbolicColor.IN_WORLD_BLOCK_HIGHLIGHT);
        Minecraft mc = Minecraft.getInstance();
        int screenWidth = mc.screen != null ? mc.screen.width : mc.getWindow().getGuiScaledWidth();
        List<Component> lines = MultiblockSceneTooltip.buildCellTooltip(
                cell.block(),
                cell.pos(),
                cell.controller(),
                cell.spec(),
                cell.repeatNote(),
                controllerId,
                activeStructureName,
                patternCells,
                aggregates);
        box.setTooltip(new TextTooltip(MultiblockSceneTooltip.wrapTooltipLines(
                lines, mc.font.getSplitter(), MultiblockSceneTooltip.maxTooltipWidth(screenWidth))));
        return box;
    }

    private void relayoutDocument() {
        LytDocument document = getDocument();
        if (document != null) {
            // LytDocument#invalidateLayout is private and updateLayout early-returns when availableWidth is unchanged.
            // Appending and removing a temporary empty block uses only public API to clear the cached layout.
            LytVBox sentinel = new LytVBox();
            document.append(sentinel);
            document.removeChild(sentinel);
            document.setHoveredElement(null);
        }
        Minecraft mc = Minecraft.getInstance();
        var screen = mc.screen;
        if (screen instanceof GuideUiHost) {
            // GuideME keeps scrollbar.setContentHeight private inside DocumentScreen; synchronous resize marks
            // documentLayoutInvalid before the next render (preventing a 1-frame (0, 0) draw) without recompiling the
            // active page or resetting scrollAmount (same call GuideMEClient#setFullWidthLayout uses).
            var window = mc.getWindow();
            screen.resize(mc, window.getGuiScaledWidth(), window.getGuiScaledHeight());
        }
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }
}
