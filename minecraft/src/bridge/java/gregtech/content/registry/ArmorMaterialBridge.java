package gregtech.content.registry;

import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.crafting.Ingredient;
//? if >=1.21.1 {
/*import gregtech.engine.mod.GregTechIdentity;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
*///?} else {
import net.minecraftforge.eventbus.api.IEventBus;
//?}

/**
 * Cross-version bridge for armor material registration: NeoForge 1.21.1 registers {@link ArmorMaterial}
 * entries in {@code Registries.ARMOR_MATERIAL}, while Forge 1.20.1 binds inline {@link ArmorMaterial}
 * implementations directly to items.
 */
public final class ArmorMaterialBridge {
    private ArmorMaterialBridge() {}

//? if >=1.21.1 {
    /*private static final DeferredRegister<ArmorMaterial> MATERIALS =
            DeferredRegister.create(Registries.ARMOR_MATERIAL, GregTechIdentity.REGISTRY_NAMESPACE);
    private static final DeferredRegistry<ArmorMaterial> REGISTRY =
            DeferredRegistry.wrap(Registries.ARMOR_MATERIAL, MATERIALS);
*///?}

    public static final class Handle {
        private final int durability;
//? if >=1.21.1 {
        /*private final DeferredHolder<ArmorMaterial, ArmorMaterial> holder;

        private Handle(int durability, DeferredHolder<ArmorMaterial, ArmorMaterial> holder) {
            this.durability = durability;
            this.holder = holder;
        }

        public DeferredHolder<ArmorMaterial, ArmorMaterial> holder() {
            return holder;
        }
*///?} else {
        private final ArmorMaterial material;

        private Handle(int durability, ArmorMaterial material) {
            this.durability = durability;
            this.material = material;
        }

        public ArmorMaterial material() {
            return material;
        }
//?}

        public int durability() {
            return durability;
        }
    }

    public static Handle register(
            String id,
            int durability,
            int helmetDefense,
            int chestDefense,
            int legsDefense,
            int bootsDefense,
            int enchantmentValue,
            Supplier<SoundEvent> equipSound,
            Supplier<Ingredient> repairIngredient,
            ResourceLocation layerTexture,
            float toughness,
            float knockbackResistance) {
//? if >=1.21.1 {
        /*DeferredHolder<ArmorMaterial, ArmorMaterial> holder = MATERIALS.register(
                id,
                () -> new ArmorMaterial(
                        Map.of(
                                ArmorItem.Type.HELMET, helmetDefense,
                                ArmorItem.Type.CHESTPLATE, chestDefense,
                                ArmorItem.Type.LEGGINGS, legsDefense,
                                ArmorItem.Type.BOOTS, bootsDefense),
                        enchantmentValue,
                        BuiltInRegistries.SOUND_EVENT.wrapAsHolder(equipSound.get()),
                        repairIngredient,
                        List.of(new ArmorMaterial.Layer(layerTexture)),
                        toughness,
                        knockbackResistance));
        return new Handle(durability, holder);
*///?} else {
        String name = layerTexture.toString();
        ArmorMaterial material = new ArmorMaterial() {
            @Override
            public int getDurabilityForType(ArmorItem.Type type) {
                return durability;
            }

            @Override
            public int getDefenseForType(ArmorItem.Type type) {
                return switch (type) {
                    case HELMET -> helmetDefense;
                    case CHESTPLATE -> chestDefense;
                    case LEGGINGS -> legsDefense;
                    case BOOTS -> bootsDefense;
                };
            }

            @Override
            public int getEnchantmentValue() {
                return enchantmentValue;
            }

            @Override
            public SoundEvent getEquipSound() {
                return equipSound.get();
            }

            @Override
            public Ingredient getRepairIngredient() {
                return repairIngredient.get();
            }

            @Override
            public String getName() {
                return name;
            }

            @Override
            public float getToughness() {
                return toughness;
            }

            @Override
            public float getKnockbackResistance() {
                return knockbackResistance;
            }
        };
        return new Handle(durability, material);
//?}
    }

    public static void register(DeferredRegistry.Binder binder) {
//? if >=1.21.1 {
        /*binder.register(REGISTRY);
*///?}
    }

    public static void register(IEventBus bus) {
//? if >=1.21.1 {
        /*MATERIALS.register(bus);
*///?}
    }
}
