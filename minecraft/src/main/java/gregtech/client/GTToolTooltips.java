package gregtech.client;

import gregtech.api.material.GTMaterial;
import gregtech.engine.material.MaterialPresentation;
import gregtech.engine.mod.GregTechIdentity;
import gregtech.engine.tool.GTToolHelper;
import gregtech.engine.tool.GTToolType;
import gregtech.util.GTCodeFormat;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** GT6-style meta-tool tooltip lines ({@code MultiItemTool#addAdditionalToolTips}). */
public final class GTToolTooltips {
    private GTToolTooltips() {}

    public static void append(ItemStack stack, List<Component> tooltip, TooltipFlag flag) {
        if (!GTToolHelper.isTool(stack)) {
            return;
        }
        GTToolType type = GTToolHelper.getType(stack);
        GTToolType statsType =
                stack.getItem() instanceof gregtech.content.item.PocketToolItem pocket ? pocket.toolType() : type;
        GTMaterial head = GTToolHelper.getHead(stack);
        if (!head.isValid()) {
            return;
        }

        long max = GTToolHelper.getMaxDurability(stack);
        long damage = stack.getDamageValue();
        long remaining = Math.max(0, max - damage);

        tooltip.add(Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_durability",
                        Component.literal(GTCodeFormat.makeString(remaining)).withStyle(ChatFormatting.GREEN),
                        Component.literal(GTCodeFormat.makeString(max)).withStyle(ChatFormatting.GREEN))
                .withStyle(ChatFormatting.WHITE));

        int level = statsType.baseQuality() + head.getToolQuality();
        tooltip.add(Component.empty()
                .append(MaterialPresentation.name(head))
                .append(Component.translatable("tooltip.gt6ce.ui.level", level).withStyle(ChatFormatting.YELLOW)));

        float combat = statsType.baseDamage() + head.getToolQuality();
        float hearts = (combat + 1.0F) / 2.0F;
        tooltip.add(Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_melee_damage",
                        Component.literal(String.format(Locale.ROOT, "+%.1f", combat))
                                .withStyle(ChatFormatting.BLUE),
                        Component.translatable(
                                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_melee_damage.hearts",
                                        String.format(Locale.ROOT, "%.1f", hearts))
                                .withStyle(ChatFormatting.RED))
                .withStyle(ChatFormatting.WHITE));

        float attackSpeed = statsType.attackSpeed();
        tooltip.add(Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_attack_speed",
                        Component.literal(String.format(Locale.ROOT, "%.1f", attackSpeed))
                                .withStyle(ChatFormatting.GREEN))
                .withStyle(ChatFormatting.WHITE));

        float miningSpeed = Math.max(Float.MIN_NORMAL, statsType.speedMultiplier() * head.getToolSpeed());
        tooltip.add(Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_mining_speed",
                        Component.literal(String.format(Locale.ROOT, "%.1f", miningSpeed))
                                .withStyle(ChatFormatting.LIGHT_PURPLE))
                .withStyle(ChatFormatting.WHITE));

        long craftingUses = GTCodeFormat.divUp(remaining, GTToolHelper.craftDamage(stack));
        tooltip.add(Component.translatable(
                        "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_crafting_uses",
                        Component.literal(GTCodeFormat.makeString(craftingUses)).withStyle(ChatFormatting.GREEN))
                .withStyle(ChatFormatting.WHITE));

        if (type.canPenetrate()) {
            tooltip.add(
                    Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_penetrate_armor")
                            .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (type.canCollect()) {
            tooltip.add(Component.translatable("tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_autocollect")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        // Behaviour lines that ride the tool itself: the plunger's tank drain and the
        // flint-and-tinder's ignition chance (Behavior_Plunger_Fluid / Behavior_FlintAndTinder).
        if (type == GTToolType.PLUNGER) {
            tooltip.add(Component.translatable("gt.behaviour.plunger.fluid").withStyle(ChatFormatting.DARK_GRAY));
        } else if (type == GTToolType.FLINT_AND_TINDER) {
            GTMaterial material = GTToolHelper.getStatMaterial(stack);
            int chance = gregtech.content.item.behavior.BehaviorFlintAndTinder.ignitionChance(
                    material.getToolDurability(),
                    material.has(gregtech.api.material.MaterialProperty.FLAMMABLE),
                    gregtech.content.item.behavior.BehaviorFlintAndTinder.DEFAULT_FLINT_CHANCE);
            tooltip.add(Component.translatable("gt.behaviour.flintandtinder")
                    .append(chance + "%")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (type.tooltipKey() != null) {
            var hint = Component.translatable(
                    "tooltip." + GregTechIdentity.REGISTRY_NAMESPACE + ".tool_hint." + type.tooltipKey());
            // The original Chinese patch intentionally leaves some tool descriptions empty.
            if (!hint.getString().isEmpty()) tooltip.add(hint.withStyle(ChatFormatting.DARK_GRAY));
        }
    }
}
