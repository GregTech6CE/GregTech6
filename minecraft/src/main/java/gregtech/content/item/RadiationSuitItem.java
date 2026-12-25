package gregtech.content.item;

import gregtech.bridge.item.GTArmorItem;
import gregtech.bridge.item.TooltipItem;
import gregtech.bridge.platform.Mc;
import gregtech.content.hazard.HazmatSuitCatalog;
import gregtech.content.registry.GTRadiationProtection;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The six GT6 hazard suits: four pieces each, 128 durability and one armor point per piece. */
public final class RadiationSuitItem extends GTArmorItem implements TooltipItem {
    private final String family;

    public RadiationSuitItem(Type type) {
        this(type, "radiation");
    }

    public RadiationSuitItem(Type type, String family) {
        super(GTRadiationProtection.MATERIAL, type, new Properties());
        HazmatSuitCatalog.texture(family);
        this.family = family;
    }

    @Override
    protected ResourceLocation onGetArmorTexture(
            ItemStack stack, Entity entity, EquipmentSlot slot, boolean innerModel) {
        return Mc.gregtechId(texturePath(slot));
    }

    @Override
    public void appendTooltip(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable(HazmatSuitCatalog.tooltip(family)));
    }

    private String texturePath(EquipmentSlot slot) {
        int index = switch (slot) {
            case HEAD -> 0;
            case CHEST -> 1;
            case LEGS -> 2;
            default -> 3;
        };
        return "textures/armor/" + HazmatSuitCatalog.texture(family) + "/" + index + ".png";
    }
}
