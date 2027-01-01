package gregtech.client;

import gregtech.engine.energy.FaceConfig;
import gregtech.engine.mod.GregTechIdentity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Shared tooltip formatting utilities for GT6 machines. */
public final class TooltipHelper {
    /** Source GT6 phrases become translatable while keeping their numeric limits. */
    public static net.minecraft.network.chat.MutableComponent parallel(int limit) {
        return limit > 1 ? Component.translatable("tooltip.gt6ce.ui.parallel", limit) : Component.empty();
    }

    public static net.minecraft.network.chat.MutableComponent range(long min, long max) {
        return min <= 1
                ? Component.translatable("tooltip.gt6ce.ui.up_to", max)
                : Component.translatable("tooltip.gt6ce.ui.range", min, max);
    }

    /** Formats a colored tooltip label followed by a localized colon separator. */
    public static MutableComponent label(String key, ChatFormatting color) {
        return Component.translatable("tooltip.gt6ce.ui.label_colon", gregtech.engine.fluid.FluidUnits.text(key))
                .withStyle(color);
    }

    /** Formats a colored tooltip section header followed by a localized colon. */
    public static MutableComponent sectionHeader(String key, ChatFormatting color) {
        return Component.translatable("tooltip.gt6ce.ui.section_header", gregtech.engine.fluid.FluidUnits.text(key))
                .withStyle(color);
    }

    private TooltipHelper() {}

    /** Keep localized labels colored and their substituted values white, as machine stat rows do. */
    public static MutableComponent stat(String key, ChatFormatting color, Object... values) {
        Object[] arguments = new Object[values.length];
        for (int i = 0; i < values.length; i++) {
            Object value = values[i];
            arguments[i] = value instanceof Component component
                    ? component.copy().withStyle(ChatFormatting.WHITE)
                    : Component.literal(
                                    value instanceof Long || value instanceof Integer
                                            ? formatLong(((Number) value).longValue())
                                            : String.valueOf(value))
                            .withStyle(ChatFormatting.WHITE);
        }
        return gregtech.engine.fluid.FluidUnits.text(key, arguments).withStyle(color);
    }

    public static void appendPortableBattery(
            long stored, long capacity, long min, long max, String unit, List<Component> lines) {
        lines.add(stat("tooltip.gt6ce.portable_battery.energy", ChatFormatting.GREEN, stored, capacity, unit));
        lines.add(stat("tooltip.gt6ce.portable_battery.packet", ChatFormatting.AQUA, min, max, unit));
    }

    private static final String MOD = GregTechIdentity.REGISTRY_NAMESPACE;

    // ── Direction names ────────────────────────────────────────────────────

    public static String dirName(int dir) {
        return dirComponent(dir).getString();
    }

    static MutableComponent dirComponent(int dir) {
        return switch (dir) {
            case FaceConfig.BOTTOM -> Component.translatable("gt.lang.face.bottom");
            case FaceConfig.TOP -> Component.translatable("gt.lang.face.top");
            case FaceConfig.LEFT -> Component.translatable("gt.lang.face.left");
            case FaceConfig.RIGHT -> Component.translatable("gt.lang.face.right");
            case FaceConfig.FRONT -> Component.translatable("gt.lang.face.front");
            case FaceConfig.BACK -> Component.translatable("gt.lang.face.back");
            default -> Component.translatable("tooltip.gt6ce.ui.direction.unknown");
        };
    }

    /** Converts a direction bitmask to a human-readable string.
     *  All 6 directions = "Any Side", otherwise comma-separated. */
    public static String dirMaskToString(int mask) {
        if (mask == 0b111111) return Component.translatable("gt.lang.face.any").getString();
        List<String> names = new ArrayList<>(6);
        for (int d : new int[] {
            FaceConfig.BOTTOM, FaceConfig.TOP, FaceConfig.LEFT, FaceConfig.RIGHT, FaceConfig.FRONT, FaceConfig.BACK
        }) {
            if (FaceConfig.has(mask, d)) names.add(dirName(d));
        }
        return names.isEmpty() ? Component.translatable("gt.lang.face.none").getString() : String.join(", ", names);
    }

    /** Returns "(auto)" if the auto-direction matches, empty string otherwise. */
    public static String autoLabel(int autoDir, int dir) {
        return FaceConfig.autoValid(autoDir) && autoDir == dir
                ? Component.translatable("tooltip.gt6ce.ui.auto").getString().strip()
                : "";
    }

    // ── Energy formatting ──────────────────────────────────────────────────

    /** "32 HU/t (16 to 64, Bottom)" */
    public static Component energyInLine(long nominal, long min, long max, String unit, String dirLabel) {
        return Component.empty()
                .append(label("gt.lang.energy.input", ChatFormatting.GREEN))
                .append(Component.translatable(
                                "tooltip.gt6ce.ui.value_unit_per_tick_range_face",
                                formatLong(nominal),
                                Component.literal(unit).withStyle(ChatFormatting.GREEN),
                                Component.translatable("tooltip.gt6ce.ui.range", formatLong(min), formatLong(max)),
                                dirLabel)
                        .withStyle(ChatFormatting.WHITE));
    }

    /** "Energy OUT: 32 HU/t" */
    public static MutableComponent energyOutLine(long amount, String unit) {
        return Component.empty()
                .append(label("gt.lang.energy.output", ChatFormatting.RED))
                .append(Component.translatable("tooltip.gt6ce.ui.value_unit_per_tick", formatLong(amount), unit)
                        .withStyle(ChatFormatting.WHITE));
    }

    public static Component energyInNone() {
        return label("gt.lang.energy.input", ChatFormatting.RED)
                .append(Component.translatable("tooltip." + MOD + ".machine.none")
                        .withStyle(ChatFormatting.WHITE));
    }

    // ── I/O direction lines ────────────────────────────────────────────────

    /** "Items IN: Left (auto), Right" or "Items IN: Any Side" when all six faces are enabled. */
    public static Component ioLine(String typeKey, int mask, int autoMask, ChatFormatting color) {
        int selected = mask & 0b111111;
        if (selected == 0) return null;
        MutableComponent title = switch (typeKey) {
            case "items_in" -> label("gt.lang.item.input", color);
            case "items_out" -> label("gt.lang.item.output", color);
            case "fluids_in" -> label("gt.lang.fluid.input", color);
            case "fluids_out" -> label("gt.lang.fluid.output", color);
            default ->
                Component.translatable("tooltip." + MOD + ".machine.io." + typeKey)
                        .withStyle(color);
        };
        if (selected == 0b111111) {
            MutableComponent value = FaceConfig.autoValid(autoMask)
                    ? dirComponent(autoMask).append(Component.translatable("tooltip.gt6ce.ui.auto_any"))
                    : Component.translatable("gt.lang.face.any");
            return Component.empty().append(title).append(value.withStyle(ChatFormatting.WHITE));
        }
        List<MutableComponent> parts = new ArrayList<>();
        for (int d : new int[] {
            FaceConfig.BOTTOM, FaceConfig.TOP, FaceConfig.LEFT, FaceConfig.RIGHT, FaceConfig.FRONT, FaceConfig.BACK
        }) {
            if (FaceConfig.has(selected, d)) {
                MutableComponent part = dirComponent(d);
                if (FaceConfig.autoValid(autoMask) && autoMask == d) {
                    part.append(Component.translatable("tooltip.gt6ce.ui.auto"));
                }
                parts.add(part);
            }
        }
        MutableComponent list = null;
        for (int i = 0; i < parts.size(); i++) {
            if (i == 0) list = parts.get(i);
            else list = list.append(", ").append(parts.get(i));
        }
        return Component.empty()
                .append(title)
                .append(list != null ? list.withStyle(ChatFormatting.WHITE) : Component.literal(""));
    }

    // ── Tool instructions ──────────────────────────────────────────────────

    public static void appendToolInstructions(List<Component> tooltip) {
        ChatFormatting g = ChatFormatting.GRAY;
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.tool.screwdriver")
                .withStyle(g));
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.tool.monkey_wrench_in")
                .withStyle(g));
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.tool.monkey_wrench_out")
                .withStyle(g));
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.tool.soft_hammer")
                .withStyle(g));
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.tool.magnifying_glass")
                .withStyle(g));
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.tool.wrench_facing")
                .withStyle(g));
    }

    // ── Blast resistance ────────────────────────────────────────────────

    public static void appendBlastResistance(float resistance, List<Component> tooltip) {
        if (!gregtech.engine.block.OriginalBlockTooltipRules.showMultitileBlast(resistance)) return;
        var rating = gregtech.engine.block.OriginalBlockTooltipRules.blastRating(resistance);
        ChatFormatting color = switch (rating) {
            case TERRIBLE, GHAST -> ChatFormatting.RED;
            case CREEPER -> ChatFormatting.YELLOW;
            case TNT, DYNAMITE -> ChatFormatting.GREEN;
            case IC2_NUKE_UNPROTECTED -> ChatFormatting.AQUA;
        };
        tooltip.add(Component.translatable("gt.lang.blastresistance")
                .withStyle(ChatFormatting.WHITE)
                .append(Component.literal(gregtech.engine.block.OriginalBlockTooltipRules.blastNumber(resistance))
                        .withStyle(ChatFormatting.GOLD))
                .append(Component.literal(" "))
                .append(Component.translatable(rating.key()).withStyle(color)));
    }

    // ── Harvest tool ───────────────────────────────────────────────────

    public static void appendHarvestWrench(List<Component> tooltip) {
        tooltip.add(Component.translatable("tooltip." + MOD + ".machine.harvest_wrench")
                .withStyle(ChatFormatting.WHITE));
    }

    // ── Number formatting ───────────────────────────────────────────────

    public static String formatLong(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    public static String formatFloat(float value) {
        return String.format(Locale.US, "%.1f", value);
    }
}
