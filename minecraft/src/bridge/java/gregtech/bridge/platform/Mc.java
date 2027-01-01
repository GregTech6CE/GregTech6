package gregtech.bridge.platform;

import com.mojang.authlib.GameProfile;
import gregtech.engine.mod.GregTechIdentity;
import java.lang.StackWalker.Option;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
//? if >=1.21.1 {
/*import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.ItemInteractionResult;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
*///?} else {
import net.minecraft.core.Position;
import net.minecraft.core.dispenser.AbstractProjectileDispenseBehavior;
import net.minecraft.world.entity.MobType;
import net.minecraft.world.level.BlockGetter;
import net.minecraftforge.common.Tags;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.network.NetworkHooks;
//?}

/**
 * Platform shim. NeoForge has a class with the same name and the same methods.
 * Each method keeps the behavior of the Forge call it replaces, except {@link #logger()} which
 * uses per-class SLF4J loggers on both loaders.
 */
public final class Mc {
    private Mc() {}

    /** Names the logger after the calling class. */
    public static Logger logger() {
        Class<?> caller = StackWalker.getInstance(Option.RETAIN_CLASS_REFERENCE)
                .walk(frames -> frames.skip(1).findFirst().orElseThrow().getDeclaringClass());
        return LoggerFactory.getLogger(caller);
    }

    public static ResourceLocation gregtechId(String path) {
        return ResourceLocation.fromNamespaceAndPath(
                GregTechIdentity.REGISTRY_NAMESPACE, path.toLowerCase(Locale.ROOT));
    }

    public static ResourceLocation id(String namespace, String path) {
        return ResourceLocation.fromNamespaceAndPath(namespace, path);
    }

    public static ResourceLocation parseId(String id) {
        return ResourceLocation.parse(id);
    }

    public static Item item(ResourceLocation id) {
        return BuiltInRegistries.ITEM.get(id);
    }

    public static ResourceLocation itemId(Item item) {
        return BuiltInRegistries.ITEM.getKey(item);
    }

    public static boolean hasBlock(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.containsKey(id);
    }

    public static Block block(ResourceLocation id) {
        return BuiltInRegistries.BLOCK.get(id);
    }

    public static ResourceLocation blockId(Block block) {
        return BuiltInRegistries.BLOCK.getKey(block);
    }

    public static Fluid fluid(ResourceLocation id) {
        return BuiltInRegistries.FLUID.get(id);
    }

    public static ResourceLocation fluidId(Fluid fluid) {
        return BuiltInRegistries.FLUID.getKey(fluid);
    }

    public static boolean hasFluid(ResourceLocation id) {
        return BuiltInRegistries.FLUID.containsKey(id);
    }

    public static Iterable<Fluid> fluids() {
        return BuiltInRegistries.FLUID;
    }

    public static Iterable<Block> blocks() {
        return BuiltInRegistries.BLOCK;
    }

    public static Iterable<Item> items() {
        return BuiltInRegistries.ITEM;
    }

    public static Stream<Item> itemStream() {
        return BuiltInRegistries.ITEM.stream();
    }

    /** Returns whether item tags have been bound to the built-in item registry. */
    public static boolean itemTagsBound() {
        return BuiltInRegistries.ITEM.getTagNames().findAny().isPresent();
    }

    public static TagKey<Block> oresBlockTag() {
        return Tags.Blocks.ORES;
    }

    public static TagKey<Item> chestsItemsTag() {
        return Tags.Items.CHESTS;
    }

    public static TagKey<Item> woodenChestsItemsTag() {
        return Tags.Items.CHESTS_WOODEN;
    }

    public static SoundEvent sound(SoundEvent sound) {
        return sound;
    }

    public static SoundEvent sound(Holder<SoundEvent> sound) {
        return sound.value();
    }

    /**
     * The stack a player picks when they middle-click this block.
     *
     * <p>Forge 1.20.1 exposes the hook through {@code IForgeBlockState} and NeoForge 1.21.1 through
     * {@code IBlockStateExtension}; both dispatch to the block's own {@code getCloneItemStack}, and
     * {@code LevelReader} narrows to the 1.20.1 {@code BlockGetter} parameter, so one call serves
     * both nodes.</p>
     */
    public static ItemStack cloneItemStack(
            BlockState state, @Nullable HitResult target, LevelReader level, BlockPos pos, @Nullable Player player) {
        return state.getCloneItemStack(target, level, pos, player);
    }

    public static ServerPlayer fakePlayer(ServerLevel level, GameProfile profile) {
        return FakePlayerFactory.get(level, profile);
    }

    @FunctionalInterface
    public interface MenuFactory<T extends AbstractContainerMenu> {
        T create(int id, Inventory inventory, FriendlyByteBuf buffer);
    }

    @FunctionalInterface
    public interface DispenserProjectileFactory {
        Projectile create(Level level, double x, double y, double z, ItemStack stack);
    }

//? if >=1.21.1 {
    /*public static BlockBehaviour.Properties copyBlockProperties(BlockBehaviour source) {
        return BlockBehaviour.Properties.ofFullCopy(source);
    }

    public static String tagDirectory(String pluralKind) {
        return switch (pluralKind) {
            case "items" -> "item";
            case "blocks" -> "block";
            case "fluids" -> "fluid";
            default -> pluralKind;
        };
    }

    // 1.21.1 stores tags under singular directories; callers keep the 1.20.1 plural spelling.
    public static String normalizeTagPath(String path) {
        return path.replace(":tags/items/", ":tags/item/")
                .replace(":tags/blocks/", ":tags/block/")
                .replace(":tags/fluids/", ":tags/fluid/");
    }

    public static String lootTableRoot() {
        return "loot_table";
    }

    public static String recipeRoot() {
        return "recipe";
    }

    public static String recipeResultKey() {
        return "id";
    }

    public static String recipeConditionsKey() {
        return "neoforge:conditions";
    }

    public static String falseConditionType() {
        return "neoforge:false";
    }

    public static TagKey<Item> sandstoneItemsTag() {
        return Tags.Items.SANDSTONE_BLOCKS;
    }

    public static boolean isCommonItemTag(ItemStack stack, String path) {
        return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("forge", path)))
                || stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("c", path)));
    }

    public static boolean sameItemData(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    public static void setCustomName(ItemStack stack, Component name) {
        stack.set(DataComponents.CUSTOM_NAME, name);
    }

    public static void copyCustomName(ItemStack from, ItemStack to) {
        var name = from.get(DataComponents.CUSTOM_NAME);
        if (name != null) to.set(DataComponents.CUSTOM_NAME, name);
    }

    public static InteractionResult useBlock(
            BlockState state,
            ItemStack stack,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        ItemInteractionResult itemResult = state.useItemOn(stack, level, player, hand, hit);
        return itemResult == ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION
                ? state.useWithoutItem(level, player, hit)
                : itemResult.result();
    }

    public static boolean isArthropod(LivingEntity entity) {
        return entity.getType().is(EntityTypeTags.ARTHROPOD);
    }

    public static boolean isUndead(LivingEntity entity) {
        return entity.getType().is(EntityTypeTags.UNDEAD);
    }

    public static void openMenu(
            ServerPlayer player, MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extraData) {
        player.openMenu(provider, extraData);
    }

    public static <T extends AbstractContainerMenu> MenuType<T> createMenuType(MenuFactory<T> factory) {
        return IMenuTypeExtension.create(factory::create);
    }

    public static void registerProjectileDispenser(Item item, DispenserProjectileFactory legacyFactory) {
        DispenserBlock.registerProjectileBehavior(item);
    }

    public static FoodProperties foodProperties(int nutrition, float saturation, boolean alwaysEdible) {
        FoodProperties.Builder builder =
                new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation);
        if (alwaysEdible) builder.alwaysEdible();
        return builder.build();
    }

    public static int foodNutrition(FoodProperties properties) {
        return properties.nutrition();
    }

    public static float foodSaturationModifier(FoodProperties properties) {
        return properties.nutrition() > 0 ? properties.saturation() / (2f * properties.nutrition()) : 0f;
    }

    public static Block pottedBlock(FlowerPotBlock pot) {
        return pot.getPotted();
    }

    public static Block shortGrassBlock() {
        return Blocks.SHORT_GRASS;
    }

    public static boolean isCrafterBlock(BlockState state) {
        return state.is(Blocks.CRAFTER);
    }

    public static boolean canShearsHarvest(ItemStack stack) {
        return stack.canPerformAction(net.neoforged.neoforge.common.ItemAbilities.SHEARS_HARVEST);
    }

    public static void igniteForSeconds(Entity target, int seconds) {
        target.igniteForSeconds(seconds);
    }

    public static double horseJumpStrength(AbstractHorse horse) {
        return horse.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
    }

    public static TagKey<Item> colorlessGlassItemsTag() {
        return Tags.Items.GLASS_BLOCKS_COLORLESS;
    }

    public static boolean isGlassBlock(BlockState state) {
        return state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES);
    }

    public static int blockExpDrop(
            BlockState state,
            ServerLevel level,
            BlockPos pos,
            @Nullable net.minecraft.world.level.block.entity.BlockEntity blockEntity,
            Player player,
            ItemStack tool) {
        return state.getExpDrop(level, pos, blockEntity, player, tool);
    }

    public static TagKey<Item> leatherItemsTag() {
        return Tags.Items.LEATHERS;
    }

    public static void invalidateCapabilities(@Nullable Level level, BlockPos pos) {
        if (level != null) level.invalidateCapabilities(pos);
    }
*///?} else {
    public static BlockBehaviour.Properties copyBlockProperties(BlockBehaviour source) {
        return BlockBehaviour.Properties.copy(source);
    }

    public static String tagDirectory(String pluralKind) {
        return pluralKind;
    }

    /** 1.21.1 stores tags under singular directories; callers keep the 1.20.1 plural spelling. */
    public static String normalizeTagPath(String path) {
        return path;
    }

    public static String lootTableRoot() {
        return "loot_tables";
    }

    public static String recipeRoot() {
        return "recipes";
    }

    public static String recipeResultKey() {
        return "item";
    }

    public static String recipeConditionsKey() {
        return "conditions";
    }

    public static String falseConditionType() {
        return "forge:false";
    }

    public static TagKey<Item> sandstoneItemsTag() {
        return Tags.Items.SANDSTONE;
    }

    public static boolean isCommonItemTag(ItemStack stack, String path) {
        return stack.is(TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath("forge", path)));
    }

    public static boolean sameItemData(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameTags(a, b);
    }

    public static void setCustomName(ItemStack stack, Component name) {
        stack.setHoverName(name);
    }

    public static void copyCustomName(ItemStack from, ItemStack to) {
        if (from.hasCustomHoverName()) to.setHoverName(from.getHoverName());
    }

    public static InteractionResult useBlock(
            BlockState state,
            ItemStack stack,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hit) {
        return state.use(level, player, hand, hit);
    }

    public static boolean isArthropod(LivingEntity entity) {
        return entity.getMobType() == MobType.ARTHROPOD;
    }

    public static boolean isUndead(LivingEntity entity) {
        return entity.getMobType() == MobType.UNDEAD;
    }

    public static void openMenu(ServerPlayer player, MenuProvider provider, Consumer<FriendlyByteBuf> extraData) {
        NetworkHooks.openScreen(player, provider, extraData);
    }

    public static <T extends AbstractContainerMenu> MenuType<T> createMenuType(MenuFactory<T> factory) {
        return IForgeMenuType.create(factory::create);
    }

    public static void registerProjectileDispenser(Item item, DispenserProjectileFactory legacyFactory) {
        DispenserBlock.registerBehavior(item, new AbstractProjectileDispenseBehavior() {
            @Override
            protected Projectile getProjectile(Level level, Position pos, ItemStack stack) {
                return legacyFactory.create(level, pos.x(), pos.y(), pos.z(), stack);
            }
        });
    }

    public static FoodProperties foodProperties(int nutrition, float saturation, boolean alwaysEdible) {
        FoodProperties.Builder builder = new FoodProperties.Builder().nutrition(nutrition).saturationMod(saturation);
        if (alwaysEdible) builder.alwaysEat();
        return builder.build();
    }

    public static int foodNutrition(FoodProperties properties) {
        return properties.getNutrition();
    }

    public static float foodSaturationModifier(FoodProperties properties) {
        return properties.getSaturationModifier();
    }

    public static Block pottedBlock(FlowerPotBlock pot) {
        return pot.getContent();
    }

    public static Block shortGrassBlock() {
        return Blocks.GRASS;
    }

    public static boolean isCrafterBlock(BlockState state) {
        return false;
    }

    public static boolean canShearsHarvest(ItemStack stack) {
        return stack.canPerformAction(net.minecraftforge.common.ToolActions.SHEARS_HARVEST);
    }

    public static void igniteForSeconds(Entity target, int seconds) {
        target.setSecondsOnFire(seconds);
    }

    public static double horseJumpStrength(AbstractHorse horse) {
        return horse.getCustomJump();
    }

    public static TagKey<Item> colorlessGlassItemsTag() {
        return Tags.Items.GLASS_COLORLESS;
    }

    public static boolean isGlassBlock(BlockState state) {
        return state.is(Tags.Blocks.GLASS) || state.is(Tags.Blocks.GLASS_PANES);
    }

    public static int blockExpDrop(
            BlockState state,
            ServerLevel level,
            BlockPos pos,
            @Nullable net.minecraft.world.level.block.entity.BlockEntity blockEntity,
            Player player,
            ItemStack tool) {
        int fortune = net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                net.minecraft.world.item.enchantment.Enchantments.BLOCK_FORTUNE, tool);
        int silkTouch = net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(
                net.minecraft.world.item.enchantment.Enchantments.SILK_TOUCH, tool);
        return state.getExpDrop(level, level.random, pos, fortune, silkTouch);
    }

    public static TagKey<Item> leatherItemsTag() {
        return Tags.Items.LEATHER;
    }

    public static void invalidateCapabilities(@Nullable Level level, BlockPos pos) {
        invalidateBlockEntityCapabilities(level, pos);
    }

    static void invalidateBlockEntityCapabilities(@Nullable BlockGetter level, BlockPos pos) {
        if (level != null && level.getBlockEntity(pos) instanceof gregtech.bridge.blockentity.GTBlockEntity gt) {
            gt.invalidateBlockCapabilities();
        }
    }
//?}
}
